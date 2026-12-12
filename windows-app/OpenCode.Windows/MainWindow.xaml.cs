using System.Collections.ObjectModel;
using System.Text;
using Microsoft.UI.Dispatching;
using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using OpenCode.Core.Api;
using OpenCode.Core.Models;
using OpenCode.Core.Security;
using OpenCode.Core.Storage;

namespace OpenCode.Windows;

public sealed partial class MainWindow : Window
{
    private readonly App _app;
    private readonly DispatcherQueue _dispatcher;
    private readonly ObservableCollection<string> _renderedMessages = [];
    private readonly List<SessionInfo> _sessions = [];
    private readonly SemaphoreSlim _dialogLock = new(1, 1);

    private string? _activeSessionId;
    private bool _suppressDraftWrite;
    private CancellationTokenSource? _sseCts;

    public MainWindow(App app)
    {
        _app = app;
        _dispatcher = DispatcherQueue.GetForCurrentThread();
        InitializeComponent();

        MessagesList.ItemsSource = _renderedMessages;
        Closed += MainWindow_Closed;
    }

    public void InitializeServices()
    {
        var cfg = _app.SettingsStore.Current;
        ServerUrlBox.Text = cfg.ServerUrl;
        ServerPasswordBox.Password = cfg.ServerPassword;
        WorkingDirBox.Text = cfg.WorkingDirectory;

        BridgeStatusText.Text = $"Bridge: 127.0.0.1:{_app.BridgeServer.Port}";

        _app.KillSwitch.StateChanged += OnKillSwitchStateChanged;
        _app.EngineService.LogReceived += OnEngineLogReceived;

        BuildPermissionsUi();
        RestoreDraftForActiveSession();
        _ = ConnectAndSyncAsync();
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
        _dispatcher.TryEnqueue(() =>
        {
            if (EngineLogsBox.Text.Length > 24_000)
            {
                EngineLogsBox.Text = EngineLogsBox.Text[^12_000..];
            }
            EngineLogsBox.Text += line + Environment.NewLine;
        });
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
                _app.PermissionManager.SetPolicy(capturedCap, policy);
            };

            Grid.SetColumn(textStack, 0);
            Grid.SetColumn(combo, 1);
            row.Children.Add(textStack);
            row.Children.Add(combo);
            card.Child = row;
            PermissionsContainer.Children.Add(card);
        }
    }

    private async Task ConnectAndSyncAsync()
    {
        try
        {
            var info = await _app.ApiClient.GetServerInfoAsync();
            _dispatcher.TryEnqueue(() =>
            {
                ConnectionStatusText.Text = $"Connected (v{info.Version})";
            });

            var sessions = await _app.ApiClient.ListSessionsAsync();
            var mcps = await _app.ApiClient.ListMcpServersAsync();
            var skills = await _app.ApiClient.ListSkillsAsync();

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
            _dispatcher.TryEnqueue(() =>
            {
                ConnectionStatusText.Text = $"Offline: {ex.Message}";
            });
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
                await foreach (var _ in _app.ApiClient.StreamEventsAsync(token).ConfigureAwait(false))
                {
                    if (_activeSessionId is not null)
                    {
                        await LoadMessagesAsync(_activeSessionId, token).ConfigureAwait(false);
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
        try
        {
            var msgs = await _app.ApiClient.GetSessionMessagesAsync(sessionId, ct: ct).ConfigureAwait(false);
            _dispatcher.TryEnqueue(() =>
            {
                if (_activeSessionId != sessionId) return;
                _renderedMessages.Clear();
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
                    _renderedMessages.Add(sb.ToString());
                }
            });
        }
        catch
        {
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
        _app.SettingsStore.SetDraft(_activeSessionId, PromptInput.Text);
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
                _app.SettingsStore.SetDraft(_activeSessionId, string.Empty);
                await ShowBtwDialogAsync(_activeSessionId, sideQ);
                return;
            }
        }

        try
        {
            if (_activeSessionId is null)
            {
                var created = await _app.ApiClient.CreateSessionAsync(directory: _app.SettingsStore.Current.WorkingDirectory);
                _app.SettingsStore.MigrateDraft(AppSettingsStore.NewChatDraftKey, created.Id);
                _activeSessionId = created.Id;
                ActiveSessionHeader.Text = string.IsNullOrWhiteSpace(created.Title) ? created.Id : created.Title;
            }

            string targetSession = _activeSessionId;
            PromptInput.Text = string.Empty;
            _app.SettingsStore.SetDraft(targetSession, string.Empty);
            _renderedMessages.Add($"You: {text}");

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

    private void RefreshServer_Click(object sender, RoutedEventArgs e) => _ = ConnectAndSyncAsync();

    private void SessionsList_SelectionChanged(object sender, SelectionChangedEventArgs e)
    {
        int idx = SessionsList.SelectedIndex;
        if (idx < 0 || idx >= _sessions.Count) return;
        var s = _sessions[idx];
        _activeSessionId = s.Id;
        ActiveSessionHeader.Text = string.IsNullOrWhiteSpace(s.Title) ? s.Id : s.Title;
        RestoreDraftForActiveSession();
        SwitchPage("chat");
        _ = LoadMessagesAsync(s.Id);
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
        bool ok = _app.EngineService.Start(
            port: 4097,
            workingDirectory: _app.SettingsStore.Current.WorkingDirectory,
            bridgeUrl: _app.BridgeServer.BaseUrl,
            bridgeToken: _app.BridgeServer.Token);
        EngineLogsBox.Text += ok
            ? "[engine] Local OpenCode server started on 127.0.0.1:4097" + Environment.NewLine
            : "[engine] Could not start local 'opencode' binary (ensure opencode is on PATH)." + Environment.NewLine;
    }

    private void StopEngine_Click(object sender, RoutedEventArgs e)
    {
        _app.EngineService.Stop();
        EngineLogsBox.Text += "[engine] Local OpenCode server stopped." + Environment.NewLine;
    }

    private void SaveSettings_Click(object sender, RoutedEventArgs e)
    {
        string url = OpenCodeApiClient.NormalizeUrl(ServerUrlBox.Text);
        string pass = ServerPasswordBox.Password;
        string wd = WorkingDirBox.Text.Trim();

        _app.SettingsStore.Update(s => s with
        {
            ServerUrl = url,
            ServerPassword = pass,
            WorkingDirectory = wd,
        });

        _app.ApiClient.BaseUrl = url;
        _app.ApiClient.Password = pass;
        SettingsStatusText.Text = $"Saved. Connecting to {url}...";
        _ = ConnectAndSyncAsync();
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
        _app.KillSwitch.StateChanged -= OnKillSwitchStateChanged;
        _app.EngineService.LogReceived -= OnEngineLogReceived;
        _sseCts?.Cancel();
        _sseCts?.Dispose();
        _sseCts = null;
        _dialogLock.Dispose();
    }
}
