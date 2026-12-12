using System.Collections.Concurrent;
using System.Runtime.InteropServices;
using System.Text;
using Microsoft.UI;
using Microsoft.UI.Dispatching;
using Microsoft.UI.Input;
using Microsoft.UI.Text;
using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using Microsoft.UI.Xaml.Input;
using Microsoft.UI.Xaml.Media;
using OpenCode.Core.Api;
using OpenCode.Core.Models;
using OpenCode.Core.Security;
using OpenCode.Core.Storage;
using Windows.ApplicationModel.DataTransfer;
using Windows.Storage.Pickers;
using Windows.UI;
using Windows.UI.Core;
using WinRT.Interop;

namespace OpenCode.Windows;

public sealed partial class MainWindow : Window
{
    private const int DWMWA_USE_IMMERSIVE_DARK_MODE = 20;

    [LibraryImport("dwmapi.dll")]
    private static partial int DwmSetWindowAttribute(nint hwnd, int attr, ref int attrValue, int attrSize);

    private static readonly Color TerracottaColor = Color.FromArgb(255, 217, 119, 87);
    private static readonly Color WarmCanvasColor = Color.FromArgb(255, 31, 30, 28);
    private static readonly Color WarmCardColor = Color.FromArgb(255, 42, 41, 38);
    private static readonly Color WarmBorderColor = Color.FromArgb(255, 58, 56, 52);
    private static readonly Color WarmTextPrimaryColor = Color.FromArgb(255, 238, 236, 226);
    private static readonly Color WarmTextSecondaryColor = Color.FromArgb(255, 166, 164, 156);
    private static readonly Color EmeraldColor = Color.FromArgb(255, 34, 197, 94);
    private static readonly Color AmberColor = Color.FromArgb(255, 245, 158, 11);
    private static readonly Color CoralColor = Color.FromArgb(255, 239, 68, 68);

    private readonly App _app;
    private readonly DispatcherQueue _dispatcher;
    private readonly List<SessionInfo> _sessions = [];
    private readonly List<AgentInfo> _agents = [];
    private readonly List<ModelInfo> _models = [];
    private readonly List<PromptAttachment> _attachments = [];
    private readonly SemaphoreSlim _dialogLock = new(1, 1);
    private readonly SemaphoreSlim _loadMessagesGate = new(1, 1);
    private readonly ConcurrentQueue<string> _pendingLogLines = new();
    private readonly DispatcherQueueTimer _logFlushTimer;

    private string? _activeSessionId;
    private string _selectedAgentId = "build";
    private ModelInfo? _selectedModel;
    private string? _selectedVariant;
    private string _lastRenderedSignature = string.Empty;
    private bool _sidebarVisible = true;
    private bool _suppressDraftWrite;
    private bool _suppressComboEvents;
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
        UpdateHeroGreeting();

        _logFlushTimer = _dispatcher.CreateTimer();
        _logFlushTimer.Interval = TimeSpan.FromMilliseconds(300);
        _logFlushTimer.Tick += (_, _) => FlushPendingLogs();
        _logFlushTimer.Start();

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
            tb.ButtonForegroundColor = WarmTextPrimaryColor;
            tb.ButtonHoverForegroundColor = Colors.White;
            tb.ButtonHoverBackgroundColor = Color.FromArgb(28, 255, 255, 255);
            tb.ButtonPressedForegroundColor = Colors.White;
            tb.ButtonPressedBackgroundColor = Color.FromArgb(48, 255, 255, 255);
            tb.ButtonInactiveForegroundColor = WarmTextSecondaryColor;
        }
        catch
        {
        }
    }

    private void UpdateHeroGreeting()
    {
        int hour = DateTime.Now.Hour;
        string greeting = hour switch
        {
            < 5 => "Late night coding?",
            < 12 => "Morning, what are we building?",
            < 17 => "Afternoon, how are things?",
            < 22 => "Evening, how are things?",
            _ => "Evening, ready to ship?",
        };
        HeroGreetingText.Text = greeting;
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
        RenderAgentPills();
        RestoreDraftForActiveSession();
        _ = Task.Run(() => EnsureConnectedAsync(allowAutoStart: true));
    }

    private void OnKillSwitchStateChanged(bool engaged)
    {
        _dispatcher.TryEnqueue(() => KillSwitchBanner.IsOpen = engaged);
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

    // ── Connection & Full Sync ────────────────────────────────────────────────

    private async Task EnsureConnectedAsync(bool allowAutoStart)
    {
        _connectCts?.Cancel();
        _connectCts?.Dispose();
        _connectCts = new CancellationTokenSource();
        var ct = _connectCts.Token;

        var cfg = _app.SettingsStore.Current;
        SetConnectionBadge("Connecting...", AmberColor);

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
        }

        if (info is null && allowAutoStart && cfg.AutoStartLocalEngine && OpenCodeApiClient.IsLocalUrl(cfg.ServerUrl))
        {
            int port = OpenCodeApiClient.ExtractPort(cfg.ServerUrl, OpenCodeApiClient.DefaultPort);
            SetConnectionBadge($"Starting OpenCode :{port}...", AmberColor);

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
                SetConnectionBadge($"Offline: {ex.Message}", CoralColor);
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
            SetConnectionBadge($"v{info.Version} · :{port}", EmeraldColor);

            string? wd = _app.SettingsStore.Current.WorkingDirectory;
            var sessionsTask = _app.ApiClient.ListSessionsAsync(ct: ct);
            var agentsTask = _app.ApiClient.ListAgentsAsync(wd, ct);
            var modelsTask = _app.ApiClient.ListModelsAsync(wd, ct);
            var defaultModelTask = _app.ApiClient.GetDefaultModelAsync(wd, ct);
            var mcpsTask = _app.ApiClient.ListMcpServersAsync(wd, ct);
            var skillsTask = _app.ApiClient.ListSkillsAsync(wd, ct);

            await Task.WhenAll(sessionsTask, agentsTask, modelsTask, defaultModelTask, mcpsTask, skillsTask).ConfigureAwait(false);

            var sessions = sessionsTask.Result;
            var agents = agentsTask.Result;
            var models = modelsTask.Result.Where(m => m.Enabled).ToList();
            if (models.Count == 0) models = modelsTask.Result;
            var defModel = defaultModelTask.Result;
            var mcps = mcpsTask.Result;
            var skills = skillsTask.Result;

            _dispatcher.TryEnqueue(() =>
            {
                _sessions.Clear();
                _sessions.AddRange(sessions);
                RenderSidebarSessions(SessionSearchBox.Text);

                _agents.Clear();
                var primaryAgents = agents.Where(a => !a.Hidden && !a.Mode.Equals("subagent", StringComparison.OrdinalIgnoreCase)).ToList();
                if (primaryAgents.Count == 0)
                {
                    primaryAgents.Add(new AgentInfo("build", "Build"));
                    primaryAgents.Add(new AgentInfo("plan", "Plan"));
                }
                _agents.AddRange(primaryAgents);
                if (!_agents.Any(a => a.Id.Equals(_selectedAgentId, StringComparison.OrdinalIgnoreCase)))
                {
                    _selectedAgentId = _agents[0].Id;
                }
                RenderAgentPills();

                _models.Clear();
                _models.AddRange(models);
                PopulateModelPicker(defModel);

                RenderMcpAndSkills(mcps, skills);
            });

            StartSseLoop();
        }
        catch (Exception ex)
        {
            SetConnectionBadge($"Sync Error: {ex.Message}", CoralColor);
        }
    }

    // ── Sidebar Sessions, Agent Pills & Model/Variant Pickers ─────────────────

    private void RenderSidebarSessions(string? filter = null)
    {
        SidebarSessionsList.Children.Clear();
        string q = (filter ?? string.Empty).Trim();

        foreach (var s in _sessions)
        {
            string title = string.IsNullOrWhiteSpace(s.Title) ? s.Id : s.Title;
            if (!string.IsNullOrEmpty(q) && !title.Contains(q, StringComparison.OrdinalIgnoreCase))
            {
                continue;
            }

            bool isActive = string.Equals(s.Id, _activeSessionId, StringComparison.Ordinal);
            var btn = new Button
            {
                HorizontalAlignment = HorizontalAlignment.Stretch,
                HorizontalContentAlignment = HorizontalAlignment.Left,
                Background = new SolidColorBrush(isActive ? WarmCardColor : Colors.Transparent),
                BorderBrush = new SolidColorBrush(isActive ? WarmBorderColor : Colors.Transparent),
                BorderThickness = new Thickness(1),
                CornerRadius = new CornerRadius(8),
                Padding = new Thickness(10, 7, 10, 7),
                Content = new TextBlock
                {
                    Text = title,
                    FontSize = 12.5,
                    Foreground = new SolidColorBrush(isActive ? WarmTextPrimaryColor : WarmTextSecondaryColor),
                    TextTrimming = TextTrimming.CharacterEllipsis,
                },
            };

            var captured = s;
            btn.Click += (_, _) => OpenSession(captured);
            SidebarSessionsList.Children.Add(btn);
        }
    }

    private void RenderAgentPills()
    {
        AgentPillsPanel.Children.Clear();
        var list = _agents.Count > 0
            ? _agents
            : [new AgentInfo("build", "Build"), new AgentInfo("plan", "Plan")];

        foreach (var agent in list.Take(4))
        {
            bool active = agent.Id.Equals(_selectedAgentId, StringComparison.OrdinalIgnoreCase);
            var btn = new Button
            {
                Content = agent.Name,
                FontSize = 12,
                FontWeight = active ? FontWeights.SemiBold : FontWeights.Normal,
                Background = new SolidColorBrush(active ? Color.FromArgb(255, 52, 34, 27) : Colors.Transparent),
                BorderBrush = new SolidColorBrush(active ? TerracottaColor : Colors.Transparent),
                BorderThickness = new Thickness(1),
                Foreground = new SolidColorBrush(active ? Color.FromArgb(255, 253, 230, 220) : WarmTextSecondaryColor),
                CornerRadius = new CornerRadius(7),
                Padding = new Thickness(10, 4, 10, 4),
            };
            var captured = agent;
            btn.Click += (_, _) => SelectAgent(captured);
            AgentPillsPanel.Children.Add(btn);
        }
    }

    private void SelectAgent(AgentInfo agent)
    {
        _selectedAgentId = agent.Id;
        RenderAgentPills();

        if (_activeSessionId is not null)
        {
            string sid = _activeSessionId;
            _ = Task.Run(async () =>
            {
                try { await _app.ApiClient.SwitchAgentAsync(sid, agent.Id).ConfigureAwait(false); } catch { }
            });
        }
    }

    private void PopulateModelPicker(ModelInfo? preferred = null)
    {
        _suppressComboEvents = true;
        try
        {
            ModelCombo.Items.Clear();
            int selectedIdx = -1;

            for (int i = 0; i < _models.Count; i++)
            {
                var m = _models[i];
                ModelCombo.Items.Add(new ComboBoxItem
                {
                    Content = $"{m.DisplayLabel} ({m.ProviderId})",
                    Tag = m,
                });

                if (preferred is not null &&
                    m.EffectiveModelId.Equals(preferred.EffectiveModelId, StringComparison.OrdinalIgnoreCase) &&
                    m.ProviderId.Equals(preferred.ProviderId, StringComparison.OrdinalIgnoreCase))
                {
                    selectedIdx = i;
                }
                else if (_selectedModel is not null &&
                    m.EffectiveModelId.Equals(_selectedModel.EffectiveModelId, StringComparison.OrdinalIgnoreCase))
                {
                    selectedIdx = i;
                }
            }

            if (selectedIdx < 0 && _models.Count > 0) selectedIdx = 0;
            if (selectedIdx >= 0)
            {
                ModelCombo.SelectedIndex = selectedIdx;
                _selectedModel = _models[selectedIdx];
                PopulateVariantPicker(_selectedModel, _selectedVariant);
                SessionModelBadgeText.Text = _selectedModel.DisplayLabel;
            }
        }
        finally
        {
            _suppressComboEvents = false;
        }
    }

    private void PopulateVariantPicker(ModelInfo? model, string? preferredVariant = null)
    {
        _suppressComboEvents = true;
        try
        {
            VariantCombo.Items.Clear();
            var variants = model?.Variants;
            if (variants is null || variants.Count == 0)
            {
                VariantCombo.Visibility = Visibility.Collapsed;
                _selectedVariant = null;
                return;
            }

            int idx = 0;
            for (int i = 0; i < variants.Count; i++)
            {
                VariantCombo.Items.Add(variants[i]);
                if (!string.IsNullOrWhiteSpace(preferredVariant) &&
                    variants[i].Equals(preferredVariant, StringComparison.OrdinalIgnoreCase))
                {
                    idx = i;
                }
            }
            VariantCombo.SelectedIndex = idx;
            _selectedVariant = variants[idx];
            VariantCombo.Visibility = Visibility.Visible;
        }
        finally
        {
            _suppressComboEvents = false;
        }
    }

    private void ModelCombo_SelectionChanged(object sender, SelectionChangedEventArgs e)
    {
        if (_suppressComboEvents) return;
        if (ModelCombo.SelectedItem is ComboBoxItem item && item.Tag is ModelInfo model)
        {
            _selectedModel = model;
            PopulateVariantPicker(model, _selectedVariant);
            SessionModelBadgeText.Text = model.DisplayLabel;
            ApplyActiveModelToSession();
        }
    }

    private void VariantCombo_SelectionChanged(object sender, SelectionChangedEventArgs e)
    {
        if (_suppressComboEvents) return;
        if (VariantCombo.SelectedItem is string v)
        {
            _selectedVariant = v;
            ApplyActiveModelToSession();
        }
    }

    private void ApplyActiveModelToSession()
    {
        if (_activeSessionId is null || _selectedModel is null) return;
        string sid = _activeSessionId;
        var modelRef = new ModelRef(_selectedModel.EffectiveModelId, _selectedModel.ProviderId, _selectedVariant);
        _ = Task.Run(async () =>
        {
            try { await _app.ApiClient.SwitchModelAsync(sid, modelRef).ConfigureAwait(false); } catch { }
        });
    }

    // ── Chat Messages & SSE ───────────────────────────────────────────────────

    private void OpenSession(SessionInfo session)
    {
        _activeSessionId = session.Id;
        _lastRenderedSignature = string.Empty;
        ActiveSessionHeader.Text = string.IsNullOrWhiteSpace(session.Title) ? session.Id : session.Title;
        ActiveSessionBar.Visibility = Visibility.Visible;
        HeroEmptyState.Visibility = Visibility.Collapsed;
        MessagesScroll.Visibility = Visibility.Visible;
        MessagesPanel.Children.Clear();

        if (!string.IsNullOrWhiteSpace(session.Agent))
        {
            _selectedAgentId = session.Agent;
            RenderAgentPills();
        }

        if (session.Model is not null)
        {
            var matched = _models.FirstOrDefault(m =>
                m.EffectiveModelId.Equals(session.Model.Id, StringComparison.OrdinalIgnoreCase));
            if (matched is not null)
            {
                _selectedVariant = session.Model.Variant;
                PopulateModelPicker(matched);
            }
            SessionModelBadgeText.Text = session.Model.Id;
        }

        SwitchPage("chat");
        RenderSidebarSessions(SessionSearchBox.Text);
        RestoreDraftForActiveSession();
        _ = Task.Run(() => LoadMessagesAsync(session.Id));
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

                    if (!evt.Contains(activeSid, StringComparison.Ordinal) &&
                        !evt.Contains("message", StringComparison.OrdinalIgnoreCase))
                    {
                        continue;
                    }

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
            var sigSb = new StringBuilder(msgs.Count * 24);
            foreach (var m in msgs)
            {
                sigSb.Append(m.Id).Append('|').Append(m.Text.Length).Append('|').Append(m.Reasoning.Length).Append(';');
            }
            string sig = sigSb.ToString();

            _dispatcher.TryEnqueue(() =>
            {
                if (_activeSessionId != sessionId) return;
                if (string.Equals(sig, _lastRenderedSignature, StringComparison.Ordinal)) return;
                _lastRenderedSignature = sig;

                RenderChatMessages(msgs);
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

    private void RenderChatMessages(List<ChatMessage> msgs)
    {
        MessagesPanel.Children.Clear();
        bool hasAny = msgs.Count > 0;
        HeroEmptyState.Visibility = hasAny || _activeSessionId is not null ? Visibility.Collapsed : Visibility.Visible;
        MessagesScroll.Visibility = hasAny || _activeSessionId is not null ? Visibility.Visible : Visibility.Collapsed;

        foreach (var m in msgs)
        {
            bool isUser = m.Role.Equals("user", StringComparison.OrdinalIgnoreCase);
            if (isUser)
            {
                var bubble = new Border
                {
                    HorizontalAlignment = HorizontalAlignment.Right,
                    MaxWidth = 620,
                    Padding = new Thickness(14, 10, 14, 10),
                    CornerRadius = new CornerRadius(14),
                    Background = new SolidColorBrush(WarmCardColor),
                    BorderBrush = new SolidColorBrush(WarmBorderColor),
                    BorderThickness = new Thickness(1),
                    Child = new TextBlock
                    {
                        Text = m.Text,
                        Foreground = new SolidColorBrush(WarmTextPrimaryColor),
                        FontSize = 14,
                        TextWrapping = TextWrapping.Wrap,
                        IsTextSelectionEnabled = true,
                    },
                };
                MessagesPanel.Children.Add(bubble);
            }
            else
            {
                var container = new StackPanel { Spacing = 6, Margin = new Thickness(0, 4, 0, 6) };

                // Header row: Terracotta dot + OpenCode + model label + Copy button
                var hdr = new Grid();
                hdr.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });
                hdr.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });

                var meta = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 8, VerticalAlignment = VerticalAlignment.Center };
                meta.Children.Add(new Border
                {
                    Width = 18,
                    Height = 18,
                    CornerRadius = new CornerRadius(5),
                    Background = new SolidColorBrush(Color.FromArgb(255, 52, 34, 27)),
                    BorderBrush = new SolidColorBrush(TerracottaColor),
                    BorderThickness = new Thickness(1),
                    Child = new TextBlock
                    {
                        Text = ">_",
                        FontFamily = new FontFamily("Consolas"),
                        FontSize = 9,
                        FontWeight = FontWeights.Bold,
                        Foreground = new SolidColorBrush(TerracottaColor),
                        HorizontalAlignment = HorizontalAlignment.Center,
                        VerticalAlignment = VerticalAlignment.Center,
                    },
                });
                meta.Children.Add(new TextBlock
                {
                    Text = "OpenCode",
                    FontSize = 12,
                    FontWeight = FontWeights.SemiBold,
                    Foreground = new SolidColorBrush(WarmTextPrimaryColor),
                    VerticalAlignment = VerticalAlignment.Center,
                });
                if (!string.IsNullOrWhiteSpace(m.ModelLabel))
                {
                    meta.Children.Add(new TextBlock
                    {
                        Text = m.ModelLabel,
                        FontSize = 11,
                        Foreground = new SolidColorBrush(WarmTextSecondaryColor),
                        VerticalAlignment = VerticalAlignment.Center,
                    });
                }

                var copyBtn = new Button
                {
                    Content = "Copy",
                    FontSize = 11,
                    Background = new SolidColorBrush(Colors.Transparent),
                    BorderBrush = new SolidColorBrush(WarmBorderColor),
                    Foreground = new SolidColorBrush(WarmTextSecondaryColor),
                    CornerRadius = new CornerRadius(6),
                    Padding = new Thickness(8, 2, 8, 2),
                };
                string capturedText = m.Text;
                copyBtn.Click += (_, _) =>
                {
                    var dp = new DataPackage();
                    dp.SetText(capturedText);
                    Clipboard.SetContent(dp);
                };

                Grid.SetColumn(meta, 0);
                Grid.SetColumn(copyBtn, 1);
                hdr.Children.Add(meta);
                hdr.Children.Add(copyBtn);
                container.Children.Add(hdr);

                // Collapsible Thinking / Reasoning block
                if (!string.IsNullOrWhiteSpace(m.Reasoning))
                {
                    var expander = new Expander
                    {
                        Header = "Thinking",
                        HorizontalAlignment = HorizontalAlignment.Stretch,
                        HorizontalContentAlignment = HorizontalAlignment.Stretch,
                        Background = new SolidColorBrush(Color.FromArgb(255, 27, 26, 24)),
                        BorderBrush = new SolidColorBrush(WarmBorderColor),
                        CornerRadius = new CornerRadius(10),
                        Content = new TextBlock
                        {
                            Text = m.Reasoning,
                            Foreground = new SolidColorBrush(WarmTextSecondaryColor),
                            FontSize = 12.5,
                            TextWrapping = TextWrapping.Wrap,
                            IsTextSelectionEnabled = true,
                        },
                    };
                    container.Children.Add(expander);
                }

                if (!string.IsNullOrWhiteSpace(m.Text))
                {
                    container.Children.Add(new TextBlock
                    {
                        Text = m.Text,
                        Foreground = new SolidColorBrush(WarmTextPrimaryColor),
                        FontSize = 14,
                        LineHeight = 22,
                        TextWrapping = TextWrapping.Wrap,
                        IsTextSelectionEnabled = true,
                        Margin = new Thickness(26, 0, 0, 0),
                    });
                }

                MessagesPanel.Children.Add(container);
            }
        }

        MessagesScroll.UpdateLayout();
        MessagesScroll.ChangeView(null, MessagesScroll.ScrollableHeight, null, disableAnimation: false);
    }

    // ── Attachments, Drafts & Sending ─────────────────────────────────────────

    private async void AttachFile_Click(object sender, RoutedEventArgs e)
    {
        try
        {
            var picker = new FileOpenPicker();
            picker.FileTypeFilter.Add("*");
            InitializeWithWindow.Initialize(picker, WindowNative.GetWindowHandle(this));
            var file = await picker.PickSingleFileAsync();
            if (file is null) return;

            string uri = new Uri(file.Path).AbsoluteUri;
            _attachments.Add(new PromptAttachment(uri, file.Name));
            RenderAttachmentChips();
        }
        catch
        {
        }
    }

    private void RenderAttachmentChips()
    {
        AttachmentsPanel.Children.Clear();
        AttachmentsPanel.Visibility = _attachments.Count > 0 ? Visibility.Visible : Visibility.Collapsed;

        foreach (var att in _attachments.ToList())
        {
            var chip = new Button
            {
                Content = $"{att.Name}  ×",
                FontSize = 11,
                Background = new SolidColorBrush(Color.FromArgb(255, 31, 30, 28)),
                BorderBrush = new SolidColorBrush(WarmBorderColor),
                Foreground = new SolidColorBrush(WarmTextPrimaryColor),
                CornerRadius = new CornerRadius(12),
                Padding = new Thickness(10, 3, 10, 3),
            };
            var captured = att;
            chip.Click += (_, _) =>
            {
                _attachments.Remove(captured);
                RenderAttachmentChips();
            };
            AttachmentsPanel.Children.Add(chip);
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

    private void QuickPrompt_Click(object sender, RoutedEventArgs e)
    {
        if (sender is Button btn && btn.Content is string prompt)
        {
            PromptInput.Text = prompt;
            SendPrompt_Click(sender, e);
        }
    }

    private async void SendPrompt_Click(object sender, RoutedEventArgs e)
    {
        string text = PromptInput.Text.Trim();
        if (string.IsNullOrEmpty(text)) return;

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

        var filesToSend = _attachments.ToList();
        _attachments.Clear();
        RenderAttachmentChips();

        PromptInput.Text = string.Empty;
        HeroEmptyState.Visibility = Visibility.Collapsed;
        MessagesScroll.Visibility = Visibility.Visible;
        StopBtn.Visibility = Visibility.Visible;

        // Optimistic user bubble
        MessagesPanel.Children.Add(new Border
        {
            HorizontalAlignment = HorizontalAlignment.Right,
            MaxWidth = 620,
            Padding = new Thickness(14, 10, 14, 10),
            CornerRadius = new CornerRadius(14),
            Background = new SolidColorBrush(WarmCardColor),
            BorderBrush = new SolidColorBrush(WarmBorderColor),
            BorderThickness = new Thickness(1),
            Child = new TextBlock
            {
                Text = text,
                Foreground = new SolidColorBrush(WarmTextPrimaryColor),
                FontSize = 14,
                TextWrapping = TextWrapping.Wrap,
                IsTextSelectionEnabled = true,
            },
        });
        MessagesScroll.UpdateLayout();
        MessagesScroll.ChangeView(null, MessagesScroll.ScrollableHeight, null, disableAnimation: false);

        try
        {
            string targetSession;
            if (_activeSessionId is null)
            {
                ModelRef? modelRef = _selectedModel is not null
                    ? new ModelRef(_selectedModel.EffectiveModelId, _selectedModel.ProviderId, _selectedVariant)
                    : null;

                var created = await _app.ApiClient.CreateSessionAsync(
                    directory: _app.SettingsStore.Current.WorkingDirectory,
                    agent: _selectedAgentId,
                    model: modelRef);

                _ = Task.Run(() => _app.SettingsStore.MigrateDraft(AppSettingsStore.NewChatDraftKey, created.Id));
                _activeSessionId = created.Id;
                targetSession = created.Id;
                ActiveSessionHeader.Text = string.IsNullOrWhiteSpace(created.Title) ? "New Chat" : created.Title;
                ActiveSessionBar.Visibility = Visibility.Visible;
                _sessions.Insert(0, created);
                RenderSidebarSessions(SessionSearchBox.Text);
            }
            else
            {
                targetSession = _activeSessionId;
            }

            _ = Task.Run(() => _app.SettingsStore.SetDraft(targetSession, string.Empty));
            await _app.ApiClient.SendPromptAsync(targetSession, text, filesToSend);
            _lastRenderedSignature = string.Empty;
            await LoadMessagesAsync(targetSession);
        }
        catch (Exception ex)
        {
            MessagesPanel.Children.Add(new TextBlock
            {
                Text = $"[Error] {ex.Message}",
                Foreground = new SolidColorBrush(CoralColor),
                TextWrapping = TextWrapping.Wrap,
            });
        }
        finally
        {
            StopBtn.Visibility = Visibility.Collapsed;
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
        StopBtn.Visibility = Visibility.Collapsed;
    }

    // ── Session Management (New, Rename, Fork, Compact, Delete) ───────────────

    private void NewChat_Click(object sender, RoutedEventArgs e)
    {
        _activeSessionId = null;
        _lastRenderedSignature = string.Empty;
        ActiveSessionBar.Visibility = Visibility.Collapsed;
        MessagesPanel.Children.Clear();
        MessagesScroll.Visibility = Visibility.Collapsed;
        HeroEmptyState.Visibility = Visibility.Visible;
        UpdateHeroGreeting();
        RestoreDraftForActiveSession();
        RenderSidebarSessions(SessionSearchBox.Text);
        SwitchPage("chat");
    }

    private async void RenameSession_Click(object sender, RoutedEventArgs e)
    {
        if (_activeSessionId is null || Content?.XamlRoot is null) return;
        var box = new TextBox { Text = ActiveSessionHeader.Text, PlaceholderText = "Session title" };
        var dlg = new ContentDialog
        {
            XamlRoot = Content.XamlRoot,
            Title = "Rename Chat",
            Content = box,
            PrimaryButtonText = "Save",
            CloseButtonText = "Cancel",
            DefaultButton = ContentDialogButton.Primary,
        };
        if (await dlg.ShowAsync() == ContentDialogResult.Primary && !string.IsNullOrWhiteSpace(box.Text))
        {
            string sid = _activeSessionId;
            string nextTitle = box.Text.Trim();
            ActiveSessionHeader.Text = nextTitle;
            _ = Task.Run(async () =>
            {
                try
                {
                    await _app.ApiClient.RenameSessionAsync(sid, nextTitle).ConfigureAwait(false);
                    var sessions = await _app.ApiClient.ListSessionsAsync().ConfigureAwait(false);
                    _dispatcher.TryEnqueue(() =>
                    {
                        _sessions.Clear();
                        _sessions.AddRange(sessions);
                        RenderSidebarSessions(SessionSearchBox.Text);
                    });
                }
                catch { }
            });
        }
    }

    private async void ForkSession_Click(object sender, RoutedEventArgs e)
    {
        if (_activeSessionId is null) return;
        try
        {
            var forked = await _app.ApiClient.ForkSessionAsync(_activeSessionId);
            _sessions.Insert(0, forked);
            OpenSession(forked);
        }
        catch { }
    }

    private async void CompactSession_Click(object sender, RoutedEventArgs e)
    {
        if (_activeSessionId is null) return;
        try
        {
            await _app.ApiClient.CompactSessionAsync(_activeSessionId);
            _lastRenderedSignature = string.Empty;
            await LoadMessagesAsync(_activeSessionId);
        }
        catch { }
    }

    private async void DeleteSession_Click(object sender, RoutedEventArgs e)
    {
        if (_activeSessionId is null || Content?.XamlRoot is null) return;
        var dlg = new ContentDialog
        {
            XamlRoot = Content.XamlRoot,
            Title = "Delete Chat?",
            Content = "This permanently removes the session from OpenCode.",
            PrimaryButtonText = "Delete",
            CloseButtonText = "Cancel",
            DefaultButton = ContentDialogButton.Close,
        };
        if (await dlg.ShowAsync() == ContentDialogResult.Primary)
        {
            string sid = _activeSessionId;
            try
            {
                await _app.ApiClient.DeleteSessionAsync(sid);
                _sessions.RemoveAll(s => s.Id == sid);
                NewChat_Click(sender, e);
            }
            catch { }
        }
    }

    // ── MCP, Skills & Permissions Views ───────────────────────────────────────

    private void RenderMcpAndSkills(List<McpServerInfo> mcps, List<SkillInfo> skills)
    {
        McpListPanel.Children.Clear();
        if (mcps.Count == 0)
        {
            McpListPanel.Children.Add(new TextBlock { Text = "No MCP servers configured.", Foreground = new SolidColorBrush(WarmTextSecondaryColor) });
        }
        else
        {
            foreach (var m in mcps)
            {
                bool connected = string.Equals(m.Status?.Status, "connected", StringComparison.OrdinalIgnoreCase);
                var row = new Grid { ColumnSpacing = 12 };
                row.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });
                row.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });

                var infoStack = new StackPanel { Spacing = 2 };
                infoStack.Children.Add(new TextBlock { Text = m.Title ?? m.Name, FontWeight = FontWeights.SemiBold, Foreground = new SolidColorBrush(WarmTextPrimaryColor) });
                infoStack.Children.Add(new TextBlock
                {
                    Text = string.IsNullOrWhiteSpace(m.Status?.Error) ? $"Status: {m.Status?.Status ?? "unknown"}" : $"Error: {m.Status.Error}",
                    FontSize = 12,
                    Foreground = new SolidColorBrush(connected ? EmeraldColor : WarmTextSecondaryColor),
                    TextWrapping = TextWrapping.Wrap,
                });

                var actionBtn = new Button
                {
                    Content = connected ? "Disconnect" : "Connect",
                    Background = new SolidColorBrush(WarmCanvasColor),
                    BorderBrush = new SolidColorBrush(WarmBorderColor),
                    Foreground = new SolidColorBrush(WarmTextPrimaryColor),
                    CornerRadius = new CornerRadius(7),
                };
                string name = m.Name;
                actionBtn.Click += (_, _) => _ = Task.Run(async () =>
                {
                    try
                    {
                        if (connected) await _app.ApiClient.DisconnectMcpAsync(name).ConfigureAwait(false);
                        else await _app.ApiClient.ConnectMcpAsync(name).ConfigureAwait(false);
                        await EnsureConnectedAsync(allowAutoStart: false).ConfigureAwait(false);
                    }
                    catch { }
                });

                Grid.SetColumn(infoStack, 0);
                Grid.SetColumn(actionBtn, 1);
                row.Children.Add(infoStack);
                row.Children.Add(actionBtn);

                McpListPanel.Children.Add(new Border
                {
                    Padding = new Thickness(14, 10, 14, 10),
                    CornerRadius = new CornerRadius(10),
                    Background = new SolidColorBrush(WarmCardColor),
                    BorderBrush = new SolidColorBrush(WarmBorderColor),
                    BorderThickness = new Thickness(1),
                    Child = row,
                });
            }
        }

        SkillsListPanel.Children.Clear();
        if (skills.Count == 0)
        {
            SkillsListPanel.Children.Add(new TextBlock { Text = "No skills configured.", Foreground = new SolidColorBrush(WarmTextSecondaryColor) });
        }
        else
        {
            foreach (var sk in skills)
            {
                var stack = new StackPanel { Spacing = 2 };
                stack.Children.Add(new TextBlock { Text = sk.Name, FontWeight = FontWeights.SemiBold, Foreground = new SolidColorBrush(WarmTextPrimaryColor) });
                if (!string.IsNullOrWhiteSpace(sk.Description))
                {
                    stack.Children.Add(new TextBlock { Text = sk.Description, FontSize = 12, Foreground = new SolidColorBrush(WarmTextSecondaryColor), TextWrapping = TextWrapping.Wrap });
                }
                SkillsListPanel.Children.Add(new Border
                {
                    Padding = new Thickness(14, 10, 14, 10),
                    CornerRadius = new CornerRadius(10),
                    Background = new SolidColorBrush(WarmCardColor),
                    BorderBrush = new SolidColorBrush(WarmBorderColor),
                    BorderThickness = new Thickness(1),
                    Child = stack,
                });
            }
        }
    }

    private void BuildPermissionsUi()
    {
        PermissionsContainer.Children.Clear();
        foreach (var desc in CapabilityCatalog.All)
        {
            var card = new Border
            {
                Padding = new Thickness(14, 10, 14, 10),
                CornerRadius = new CornerRadius(10),
                Background = new SolidColorBrush(WarmCardColor),
                BorderBrush = new SolidColorBrush(WarmBorderColor),
                BorderThickness = new Thickness(1),
            };

            var row = new Grid { ColumnSpacing = 12 };
            row.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });
            row.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });

            var textStack = new StackPanel { Spacing = 2 };
            textStack.Children.Add(new TextBlock
            {
                Text = $"[{desc.Risk}] {desc.Title}",
                FontWeight = FontWeights.SemiBold,
                Foreground = new SolidColorBrush(WarmTextPrimaryColor),
            });
            textStack.Children.Add(new TextBlock
            {
                Text = $"{desc.Description} ({desc.EndpointHint})",
                Foreground = new SolidColorBrush(WarmTextSecondaryColor),
                TextWrapping = TextWrapping.Wrap,
                FontSize = 12,
            });

            var combo = new ComboBox
            {
                Width = 116,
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

    // ── Navigation, Engine & Settings ─────────────────────────────────────────

    private void ToggleSidebar_Click(object sender, RoutedEventArgs e)
    {
        _sidebarVisible = !_sidebarVisible;
        SidebarColumn.Width = _sidebarVisible ? new GridLength(264) : new GridLength(0);
        SidebarPanel.Visibility = _sidebarVisible ? Visibility.Visible : Visibility.Collapsed;
    }

    private void SessionSearchBox_TextChanged(object sender, TextChangedEventArgs e)
    {
        RenderSidebarSessions(SessionSearchBox.Text);
    }

    private void NavButton_Click(object sender, RoutedEventArgs e)
    {
        if (sender is Button btn && btn.Tag is string tag)
        {
            SwitchPage(tag);
        }
    }

    private void SwitchPage(string tag)
    {
        ChatPage.Visibility = tag == "chat" ? Visibility.Visible : Visibility.Collapsed;
        PermissionsPage.Visibility = tag == "permissions" ? Visibility.Visible : Visibility.Collapsed;
        McpPage.Visibility = tag == "mcp" ? Visibility.Visible : Visibility.Collapsed;
        EnginePage.Visibility = tag == "engine" ? Visibility.Visible : Visibility.Collapsed;
        SettingsPage.Visibility = tag == "settings" ? Visibility.Visible : Visibility.Collapsed;
    }

    private void RefreshServer_Click(object sender, RoutedEventArgs e) =>
        _ = Task.Run(() => EnsureConnectedAsync(allowAutoStart: true));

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
            SetConnectionBadge("Offline (Engine stopped)", CoralColor);
        });
    }

    private void ClearLogs_Click(object sender, RoutedEventArgs e) => EngineLogsBox.Text = string.Empty;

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
