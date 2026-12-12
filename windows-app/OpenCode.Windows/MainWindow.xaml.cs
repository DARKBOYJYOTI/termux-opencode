using System.Collections.Concurrent;
using System.Collections.ObjectModel;
using System.Runtime.InteropServices;
using System.Text;
using Microsoft.UI;
using Microsoft.UI.Dispatching;
using Microsoft.UI.Input;
using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using Microsoft.UI.Xaml.Input;
using Microsoft.UI.Xaml.Media;
using OpenCode.Core.Api;
using OpenCode.Core.Models;
using OpenCode.Core.Security;
using OpenCode.Core.Storage;
using Windows.UI;
using Windows.UI.Core;
using WinRT.Interop;

namespace OpenCode.Windows;

public sealed partial class MainWindow : Window
{
    private const int DWMWA_USE_IMMERSIVE_DARK_MODE = 20;

    [LibraryImport("dwmapi.dll")]
    private static partial int DwmSetWindowAttribute(nint hwnd, int attr, ref int attrValue, int attrSize);

    private readonly App _app;
    private readonly DispatcherQueue _dispatcher;
    private readonly ObservableCollection<string> _renderedMessages = [];
    private readonly List<SessionInfo> _sessions = [];
    private readonly SemaphoreSlim _dialogLock = new(1, 1);
    private readonly SemaphoreSlim _loadMessagesGate = new(1, 1);
    private readonly ConcurrentQueue<string> _pendingLogLines = new();
    private readonly DispatcherQueueTimer _logFlushTimer;

    private string? _activeSessionId;
    private bool _suppressDraftWrite;
    private int _sseRefreshScheduled;
    private CancellationTokenSource? _sseCts;
    private CancellationTokenSource? _connectCts;
    private CancellationTokenSource? _draftDebounceCts;

    public MainWindow(App app)
    {
        _app = app;
        _dispatcher = DispatcherQueue.GetForCurrentThread();
        InitializeComponent();

        ConfigureDarkTitleBarAndIcon();

        _logFlushTimer = _dispatcher.CreateTimer();
        _logFlushTimer.Interval = TimeSpan.FromMilliseconds(300);
        _logFlushTimer.Tick += (_, _) => FlushPendingLogs();
        _logFlushTimer.Start();

        MessagesList.ItemsSource = _renderedMessages;
        Closed += MainWindow_Closed;
    }

    private void ConfigureDarkTitleBarAndIcon()
    {
        try
        {
            nint hwnd = WindowNative.GetWindowHandle(this);
            int useDark = 1;
            _ = DwmSetWindowAttribute(hwnd, DWMWA_USE_IMMERSIVE_DARK_MODE, ref useDark, sizeof(int));

            string iconPath = Path.Combine(AppContext.BaseDirectory, "Assets", "opencode.ico");
            if (File.Exists(iconPath))
            {
                AppWindow.SetIcon(iconPath);
            }

            ExtendsContentIntoTitleBar = true;
            SetTitleBar(AppTitleBar);

            var tb = AppWindow.TitleBar;
            tb.ButtonBackgroundColor = Colors.Transparent;
            tb.ButtonInactiveBackgroundColor = Colors.Transparent;
            tb.ButtonForegroundColor = Colors.White;
            tb.ButtonHoverForegroundColor = Colors.White;
            tb.ButtonHoverBackgroundColor = Color.FromArgb(28, 255, 255, 255);
            tb.ButtonPressedForegroundColor = Colors.White;
            tb.ButtonPressedBackgroundColor = Color.FromArgb(48, 255, 255, 255);
            tb.ButtonInactiveForegroundColor = Color.FromArgb(160, 255, 255, 255);
        }
        catch
        {
            // Fallback gracefully on older Windows builds
        }
    }

    private void SetConnectionBadge(string statusText, Color dotColor)
    {
        _dispatcher.TryEnqueue(() =>
        {
            ConnectionStatusText.Text = statusText;
            TitleBarStatusText.Text = statusText;
            TitleBarStatusDot.Fill = new SolidColorBrush(dotColor);
        });
    }

    public void InitializeServices()
    {
        var cfg = _app.SettingsStore.Current;
        ServerUrlBox.Text = cfg.ServerUrl;
        ServerPasswordBox.Password = cfg.ServerPassword;
        WorkingDirBox.Text = cfg.WorkingDirectory;
        AutoStartToggle.IsOn = cfg.AutoStartLocalEngine;

        BridgeStatusText.Text = $"Bridge: 127.0.0.1:{_app.BridgeServer.Port}";

        _app.KillSwitch.StateChanged += OnKillSwitchStateChanged;
        _app.EngineService.LogReceived += OnEngineLogReceived;

        BuildPermissionsUi();
        RestoreDraftForActiveSession();
        _ = Task.Run(() => EnsureConnectedAsync(allowAutoStart: true));
    }

    private void OnKillSwitchStateChanged(bool engaged)
    {
        _dispatcher.TryEnqueue(() =>
        {
            KillSwitchBanner.IsOpen = engaged;
        });
    }

    private void OnEngineLogReceived(string line)
    {
        _pendingLogLines.Enqueue(line);
        while (_pendingLogLines.Count > 300 && _pendingLogLines.TryDequeue(out _)) { }
    }

    private void FlushPendingLogs()
    {
        if (_pendingLogLines.IsEmpty) return;

        var sb = new StringBuilder();
        int count = 0;
        while (count < 100 && _pendingLogLines.TryDequeue(out var line))
        {
            sb.AppendLine(line);
            count++;
        }
        if (sb.Length == 0) return;

        string current = EngineLogsBox.Text;
        if (current.Length + sb.Length > 24_000)
        {
            current = current.Length > 12_000 ? current[^12_000..] : current;
        }
        EngineLogsBox.Text = current + sb;
    }

    public async Task<AiPermissionManager.PermissionDecision> ShowPermissionApprovalAsync(
        PermissionPromptRequest request,
        CancellationToken ct)
    {
        await _dialogLock.WaitAsync(ct).ConfigureAwait(false);
        try
        {
            var tcs = new TaskCompletionSource<AiPermissionManager.PermissionDecision>(
                TaskCreationOptions.RunContinuationsAsynchronously);

            using var reg = ct.Register(() => tcs.TrySetResult(AiPermissionManager.PermissionDecision.DenyOnce));

            _dispatcher.TryEnqueue(async () =>
            {
                try
                {
                    if (Content?.XamlRoot is null)
                    {
                        tcs.TrySetResult(AiPermissionManager.PermissionDecision.DenyOnce);
                        return;
                    }

                    var dialog = new ContentDialog
                    {
                        XamlRoot = Content.XamlRoot,
                        Title = $"[{request.Descriptor.Risk}] {request.ActionTitle}",
                        Content = $"{request.Descriptor.Title}\n\nTarget: {request.TargetDetail}\n\n{request.Descriptor.Description}",
                        PrimaryButtonText = "Allow Once",
                        SecondaryButtonText = "Allow Always",
                        CloseButtonText = "Deny",
                        DefaultButton = ContentDialogButton.Close,
                    };

                    var result = await dialog.ShowAsync();
                    var decision = result switch
                    {
                        ContentDialogResult.Primary => AiPermissionManager.PermissionDecision.AllowOnce,
                        ContentDialogResult.Secondary => AiPermissionManager.PermissionDecision.AllowAlways,
                        _ => AiPermissionManager.PermissionDecision.DenyOnce,
                    };
                    tcs.TrySetResult(decision);
                }
                catch
                {
                    tcs.TrySetResult(AiPermissionManager.PermissionDecision.DenyOnce);
                }
            });

            return await tcs.Task.ConfigureAwait(false);
        }
        finally
        {
            _dialogLock.Release();
        }
    }

    private void BuildPermissionsUi()
    {
        PermissionsContainer.Children.Clear();
        foreach (var desc in CapabilityCatalog.All)
        {
            var card = new Border
            {
                Padding = new Thickness(12),
                CornerRadius = new CornerRadius(8),
                BorderThickness = new Thickness(1),
            };

            var row = new Grid { ColumnSpacing = 12 };
            row.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });
            row.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });

            var textStack = new StackPanel { Spacing = 2 };
            textStack.Children.Add(new TextBlock
            {
                Text = $"[{desc.Risk}] {desc.Title}",
                FontWeight = Microsoft.UI.Text.FontWeights.SemiBold,
            });
            textStack.Children.Add(new TextBlock
            {
                Text = $"{desc.Description} ({desc.EndpointHint})",
                Opacity = 0.75,
                TextWrapping = TextWrapping.Wrap,
                FontSize = 12,
            });

            var combo = new ComboBox
            {
                Width = 120,
                ItemsSource = new[] { "Deny", "Ask", "Always" },
                SelectedIndex = _app.PermissionManager.GetPolicy(desc.Capability) switch
                {
                    PermissionPolicy.Deny => 0,
                    PermissionPolicy.Ask => 1,
                    _ => 2,
                },
                VerticalAlignment = VerticalAlignment.Center,
            };

            var capturedCap = desc.Capability;
            combo.SelectionChanged += (_, _) =>
            {
                var policy = combo.SelectedIndex switch
                {
                    0 => PermissionPolicy.Deny,
                    1 => PermissionPolicy.Ask,
                    _ => PermissionPolicy.AllowAlways,
                };
                _ = Task.Run(() => _app.PermissionManager.SetPolicy(capturedCap, policy));
            };

            Grid.SetColumn(textStack, 0);
            Grid.SetColumn(combo, 1);
            row.Children.Add(textStack);
            row.Children.Add(combo);
            card.Child = row;
            PermissionsContainer.Children.Add(card);
        }
    }

    private async Task EnsureConnectedAsync(bool allowAutoStart)
    {
        _connectCts?.Cancel();
        _connectCts?.Dispose();
        _connectCts = new CancellationTokenSource();
        var ct = _connectCts.Token;

        var cfg = _app.SettingsStore.Current;
        SetConnectionBadge("Connecting...", Color.FromArgb(255, 245, 158, 11));

        ServerInfo? info = null;
        try
        {
            using var probeCts = CancellationTokenSource.CreateLinkedTokenSource(ct);
            probeCts.CancelAfter(TimeSpan.FromMilliseconds(2500));
            info = await _app.ApiClient.GetServerInfoAsync(probeCts.Token).ConfigureAwait(false);
        }
        catch (OperationCanceledException) when (ct.IsCancellationRequested)
        {
            return;
        }
        catch
        {
            // Not reachable yet — try local auto-start if enabled
        }

        if (info is null && allowAutoStart && cfg.AutoStartLocalEngine && OpenCodeApiClient.IsLocalUrl(cfg.ServerUrl))
        {
            int port = OpenCodeApiClient.ExtractPort(cfg.ServerUrl, OpenCodeApiClient.DefaultPort);
            SetConnectionBadge($"Starting local OpenCode :{port}...", Color.FromArgb(255, 245, 158, 11));

            bool started = _app.EngineService.Start(
                port: port,
                workingDirectory: cfg.WorkingDirectory,
                bridgeUrl: _app.BridgeServer.BaseUrl,
                bridgeToken: _app.BridgeServer.Token,
                serverPassword: cfg.ServerPassword);

            if (started)
            {
                if (!string.IsNullOrWhiteSpace(_app.EngineService.EffectivePassword))
                {
                    _app.ApiClient.Password = _app.EngineService.EffectivePassword;
                }

                for (int attempt = 0; attempt < 30 && !ct.IsCancellationRequested; attempt++)
                {
                    await Task.Delay(500, ct).ConfigureAwait(false);
                    if (!string.IsNullOrWhiteSpace(_app.EngineService.EffectivePassword))
                    {
                        _app.ApiClient.Password = _app.EngineService.EffectivePassword;
                    }
                    try
                    {
                        using var pollCts = CancellationTokenSource.CreateLinkedTokenSource(ct);
                        pollCts.CancelAfter(TimeSpan.FromSeconds(2));
                        info = await _app.ApiClient.GetServerInfoAsync(pollCts.Token).ConfigureAwait(false);
                        break;
                    }
                    catch (OperationCanceledException) when (ct.IsCancellationRequested)
                    {
                        return;
                    }
                    catch
                    {
                        if (!_app.EngineService.IsRunning) break;
                    }
                }
            }
        }

        if (info is null)
        {
            try
            {
                info = await _app.ApiClient.GetServerInfoAsync(ct).ConfigureAwait(false);
            }
            catch (Exception ex)
            {
                SetConnectionBadge($"Offline: {ex.Message}", Color.FromArgb(255, 239, 68, 68));
                return;
            }
        }

        await SyncConnectedStateAsync(info, ct).ConfigureAwait(false);
    }

    private async Task SyncConnectedStateAsync(ServerInfo info, CancellationToken ct)
    {
        try
        {
            int port = OpenCodeApiClient.ExtractPort(_app.ApiClient.BaseUrl, OpenCodeApiClient.DefaultPort);
            SetConnectionBadge($"Connected v{info.Version} (:{port})", Color.FromArgb(255, 34, 197, 94));

            var sessions = await _app.ApiClient.ListSessionsAsync(ct: ct).ConfigureAwait(false);
            var mcps = await _app.ApiClient.ListMcpServersAsync(ct).ConfigureAwait(false);
            var skills = await _app.ApiClient.ListSkillsAsync(ct).ConfigureAwait(false);

            _dispatcher.TryEnqueue(() =>
            {
                _sessions.Clear();
                _sessions.AddRange(sessions);
                SessionsList.ItemsSource = _sessions.Select(s => string.IsNullOrWhiteSpace(s.Title) ? s.Id : s.Title).ToList();

                McpSummaryText.Text = mcps.Count == 0
                    ? "No MCP servers configured."
                    : string.Join(Environment.NewLine, mcps.Select(m => $"- {m.Name}: {m.Status?.Status ?? "unknown"}"));

                SkillsSummaryText.Text = skills.Count == 0
                    ? "No skills configured."
                    : string.Join(Environment.NewLine, skills.Select(s => $"- {s.Name}: {s.Description}"));
            });

            StartSseLoop();
        }
        catch (Exception ex)
        {
            SetConnectionBadge($"Sync Error: {ex.Message}", Color.FromArgb(255, 239, 68, 68));
        }
    }

    private void StartSseLoop()
    {
        _sseCts?.Cancel();
        _sseCts?.Dispose();
        _sseCts = new CancellationTokenSource();
        var token = _sseCts.Token;

        _ = Task.Run(async () =>
        {
            try
            {
                await foreach (var evt in _app.ApiClient.StreamEventsAsync(token).ConfigureAwait(false))
                {
                    string? activeSid = _activeSessionId;
                    if (activeSid is null) continue;

                    // Only refresh when the event actually references this session or message updates
                    if (!evt.Contains(activeSid, StringComparison.Ordinal) &&
                        !evt.Contains("message", StringComparison.OrdinalIgnoreCase))
                    {
                        continue;
                    }

                    // Coalesce high-frequency streaming deltas to at most 1 refresh per 350ms (zero UI freeze!)
                    if (Interlocked.Exchange(ref _sseRefreshScheduled, 1) == 0)
                    {
                        _ = Task.Run(async () =>
                        {
                            try
                            {
                                await Task.Delay(350, token).ConfigureAwait(false);
                                string? sid = _activeSessionId;
                                if (sid is not null)
                                {
                                    await LoadMessagesAsync(sid, token).ConfigureAwait(false);
                                }
                            }
                            catch (OperationCanceledException)
                            {
                            }
                            finally
                            {
                                Interlocked.Exchange(ref _sseRefreshScheduled, 0);
                            }
                        }, token);
                    }
                }
            }
            catch (OperationCanceledException)
            {
            }
            catch
            {
            }
        }, token);
    }

    private async Task LoadMessagesAsync(string sessionId, CancellationToken ct = default)
    {
        if (!await _loadMessagesGate.WaitAsync(0, ct).ConfigureAwait(false))
        {
            return;
        }

        try
        {
            var msgs = await _app.ApiClient.GetSessionMessagesAsync(sessionId, ct: ct).ConfigureAwait(false);
            var formatted = new List<string>(msgs.Count);
            foreach (var m in msgs)
            {
                var sb = new StringBuilder();
                sb.Append(m.Role.Equals("user", StringComparison.OrdinalIgnoreCase) ? "You: " : "OpenCode: ");
                if (!string.IsNullOrWhiteSpace(m.Reasoning))
                {
                    sb.AppendLine();
                    sb.AppendLine("[Thinking]");
                    sb.AppendLine(m.Reasoning);
                    sb.AppendLine("[/Thinking]");
                }
                sb.Append(m.Text);
                formatted.Add(sb.ToString());
            }

            _dispatcher.TryEnqueue(() =>
            {
                if (_activeSessionId != sessionId) return;

                // Diff-update in-place to avoid destroying ListView containers & freezing UI
                bool changed = formatted.Count != _renderedMessages.Count;
                int minCount = Math.Min(formatted.Count, _renderedMessages.Count);
                for (int i = 0; i < minCount; i++)
                {
                    if (!string.Equals(_renderedMessages[i], formatted[i], StringComparison.Ordinal))
                    {
                        _renderedMessages[i] = formatted[i];
                        changed = true;
                    }
                }
                while (_renderedMessages.Count > formatted.Count)
                {
                    _renderedMessages.RemoveAt(_renderedMessages.Count - 1);
                    changed = true;
                }
                for (int i = minCount; i < formatted.Count; i++)
                {
                    _renderedMessages.Add(formatted[i]);
                    changed = true;
                }

                if (changed && _renderedMessages.Count > 0)
                {
                    MessagesList.ScrollIntoView(_renderedMessages[^1]);
                }
            });
        }
        catch
        {
        }
        finally
        {
            _loadMessagesGate.Release();
        }
    }

    private void RestoreDraftForActiveSession()
    {
        _suppressDraftWrite = true;
        try
        {
            PromptInput.Text = _app.SettingsStore.GetDraft(_activeSessionId);
        }
        finally
        {
            _suppressDraftWrite = false;
        }
    }

    private void PromptInput_TextChanged(object sender, TextChangedEventArgs e)
    {
        if (_suppressDraftWrite) return;
        string? sid = _activeSessionId;
        string text = PromptInput.Text;

        _draftDebounceCts?.Cancel();
        _draftDebounceCts?.Dispose();
        var cts = new CancellationTokenSource();
        _draftDebounceCts = cts;

        _ = Task.Run(async () =>
        {
            try
            {
                await Task.Delay(400, cts.Token).ConfigureAwait(false);
                _app.SettingsStore.SetDraft(sid, text);
            }
            catch (OperationCanceledException)
            {
            }
        });
    }

    private void PromptInput_PreviewKeyDown(object sender, KeyRoutedEventArgs e)
    {
        if (e.Key == global::Windows.System.VirtualKey.Enter)
        {
            var shiftState = InputKeyboardSource.GetKeyStateForCurrentThread(global::Windows.System.VirtualKey.Shift);
            if (!shiftState.HasFlag(CoreVirtualKeyStates.Down))
            {
                e.Handled = true;
                SendPrompt_Click(sender, e);
            }
        }
    }

    private async void SendPrompt_Click(object sender, RoutedEventArgs e)
    {
        string text = PromptInput.Text.Trim();
        if (string.IsNullOrEmpty(text)) return;

        // Handle /btw ephemeral side-question command
        if (text.StartsWith("/btw ", StringComparison.OrdinalIgnoreCase) && _activeSessionId is not null)
        {
            string sideQ = text[5..].Trim();
            if (!string.IsNullOrEmpty(sideQ))
            {
                PromptInput.Text = string.Empty;
                _ = Task.Run(() => _app.SettingsStore.SetDraft(_activeSessionId, string.Empty));
                await ShowBtwDialogAsync(_activeSessionId, sideQ);
                return;
            }
        }

        PromptInput.Text = string.Empty;
        _renderedMessages.Add($"You: {text}");
        MessagesList.ScrollIntoView(_renderedMessages[^1]);

        try
        {
            string targetSession;
            if (_activeSessionId is null)
            {
                var created = await _app.ApiClient.CreateSessionAsync(directory: _app.SettingsStore.Current.WorkingDirectory);
                _ = Task.Run(() => _app.SettingsStore.MigrateDraft(AppSettingsStore.NewChatDraftKey, created.Id));
                _activeSessionId = created.Id;
                targetSession = created.Id;
                ActiveSessionHeader.Text = string.IsNullOrWhiteSpace(created.Title) ? created.Id : created.Title;
            }
            else
            {
                targetSession = _activeSessionId;
            }

            _ = Task.Run(() => _app.SettingsStore.SetDraft(targetSession, string.Empty));
            await _app.ApiClient.SendPromptAsync(targetSession, text);
            await LoadMessagesAsync(targetSession);
        }
        catch (Exception ex)
        {
            _renderedMessages.Add($"[Error] {ex.Message}");
        }
    }

    private async Task ShowBtwDialogAsync(string sessionId, string question)
    {
        if (Content?.XamlRoot is null) return;
        string answer;
        try
        {
            answer = await _app.ApiClient.GenerateSideQuestionAsync(sessionId, question);
        }
        catch (Exception ex)
        {
            answer = $"Error: {ex.Message}";
        }

        var dlg = new ContentDialog
        {
            XamlRoot = Content.XamlRoot,
            Title = "/btw Side Question",
            Content = new ScrollViewer
            {
                MaxHeight = 400,
                Content = new TextBlock
                {
                    Text = $"Q: {question}\n\n{answer}",
                    TextWrapping = TextWrapping.Wrap,
                    IsTextSelectionEnabled = true,
                },
            },
            CloseButtonText = "Close",
        };
        await dlg.ShowAsync();
    }

    private async void AbortSession_Click(object sender, RoutedEventArgs e)
    {
        if (_activeSessionId is null) return;
        try { await _app.ApiClient.InterruptSessionAsync(_activeSessionId); } catch { }
    }

    private void NewChat_Click(object sender, RoutedEventArgs e)
    {
        _activeSessionId = null;
        ActiveSessionHeader.Text = "New Chat";
        _renderedMessages.Clear();
        RestoreDraftForActiveSession();
        SwitchPage("chat");
    }

    private void RefreshServer_Click(object sender, RoutedEventArgs e) =>
        _ = Task.Run(() => EnsureConnectedAsync(allowAutoStart: true));

    private void SessionsList_SelectionChanged(object sender, SelectionChangedEventArgs e)
    {
        int idx = SessionsList.SelectedIndex;
        if (idx < 0 || idx >= _sessions.Count) return;
        var s = _sessions[idx];
        _activeSessionId = s.Id;
        ActiveSessionHeader.Text = string.IsNullOrWhiteSpace(s.Title) ? s.Id : s.Title;
        _renderedMessages.Clear();
        RestoreDraftForActiveSession();
        SwitchPage("chat");
        _ = Task.Run(() => LoadMessagesAsync(s.Id));
    }

    private void NavView_SelectionChanged(NavigationView sender, NavigationViewSelectionChangedEventArgs args)
    {
        if (args.SelectedItemContainer?.Tag is string tag)
        {
            SwitchPage(tag);
        }
    }

    private void SwitchPage(string tag)
    {
        ChatPage.Visibility = tag == "chat" ? Visibility.Visible : Visibility.Collapsed;
        SessionsPage.Visibility = tag == "sessions" ? Visibility.Visible : Visibility.Collapsed;
        PermissionsPage.Visibility = tag == "permissions" ? Visibility.Visible : Visibility.Collapsed;
        McpPage.Visibility = tag == "mcp" ? Visibility.Visible : Visibility.Collapsed;
        EnginePage.Visibility = tag == "engine" ? Visibility.Visible : Visibility.Collapsed;
        SettingsPage.Visibility = tag == "settings" ? Visibility.Visible : Visibility.Collapsed;
    }

    private void StartEngine_Click(object sender, RoutedEventArgs e)
    {
        var cfg = _app.SettingsStore.Current;
        int port = OpenCodeApiClient.ExtractPort(cfg.ServerUrl, OpenCodeApiClient.DefaultPort);
        _ = Task.Run(async () =>
        {
            bool ok = _app.EngineService.Start(
                port: port,
                workingDirectory: cfg.WorkingDirectory,
                bridgeUrl: _app.BridgeServer.BaseUrl,
                bridgeToken: _app.BridgeServer.Token,
                serverPassword: cfg.ServerPassword);

            if (ok)
            {
                if (!string.IsNullOrWhiteSpace(_app.EngineService.EffectivePassword))
                {
                    _app.ApiClient.Password = _app.EngineService.EffectivePassword;
                }
                await EnsureConnectedAsync(allowAutoStart: false).ConfigureAwait(false);
            }
        });
    }

    private void StopEngine_Click(object sender, RoutedEventArgs e)
    {
        _ = Task.Run(() =>
        {
            _app.EngineService.Stop();
            SetConnectionBadge("Offline (Engine stopped)", Color.FromArgb(255, 239, 68, 68));
        });
    }

    private void ClearLogs_Click(object sender, RoutedEventArgs e)
    {
        EngineLogsBox.Text = string.Empty;
    }

    private void SaveSettings_Click(object sender, RoutedEventArgs e)
    {
        string url = OpenCodeApiClient.NormalizeUrl(ServerUrlBox.Text);
        string pass = ServerPasswordBox.Password;
        string wd = WorkingDirBox.Text.Trim();
        bool autoStart = AutoStartToggle.IsOn;

        _app.ApiClient.BaseUrl = url;
        _app.ApiClient.Password = pass;
        SettingsStatusText.Text = $"Saved. Connecting to {url}...";

        _ = Task.Run(async () =>
        {
            _app.SettingsStore.Update(s => s with
            {
                ServerUrl = url,
                ServerPassword = pass,
                WorkingDirectory = wd,
                AutoStartLocalEngine = autoStart,
            });
            await EnsureConnectedAsync(allowAutoStart: autoStart).ConfigureAwait(false);
        });
    }

    private void ResetPermissions_Click(object sender, RoutedEventArgs e)
    {
        _app.PermissionManager.ResetDefaults();
        BuildPermissionsUi();
        SettingsStatusText.Text = "All AI permissions reset to safe defaults.";
    }

    private void TriggerKillSwitch_Click(object sender, RoutedEventArgs e) => _app.KillSwitch.Trigger();

    private void ResetKillSwitch_Click(object sender, RoutedEventArgs e) => _app.KillSwitch.Reset();

    private void MainWindow_Closed(object sender, WindowEventArgs args)
    {
        _logFlushTimer.Stop();
        _app.KillSwitch.StateChanged -= OnKillSwitchStateChanged;
        _app.EngineService.LogReceived -= OnEngineLogReceived;
        _draftDebounceCts?.Cancel();
        _draftDebounceCts?.Dispose();
        _draftDebounceCts = null;
        _connectCts?.Cancel();
        _connectCts?.Dispose();
        _connectCts = null;
        _sseCts?.Cancel();
        _sseCts?.Dispose();
        _sseCts = null;
        _dialogLock.Dispose();
        _loadMessagesGate.Dispose();
    }
}
