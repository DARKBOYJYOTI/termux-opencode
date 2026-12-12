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
using Microsoft.UI.Xaml.Shapes;
using OpenCode.Core.Api;
using OpenCode.Core.Models;
using OpenCode.Core.Security;
using OpenCode.Core.Storage;
using OpenCode.Windows.Controls;
using OpenCode.Windows.Theme;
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

    private sealed record AutocompleteItem(
        string Kind,
        string Title,
        string Subtitle,
        string InsertValue,
        string? Badge = null,
        string? SkillId = null);

    private readonly App _app;
    private readonly DispatcherQueue _dispatcher;
    private readonly List<SessionInfo> _sessions = [];
    private readonly List<AgentInfo> _agents = [];
    private readonly List<ModelInfo> _models = [];
    private readonly List<CommandInfo> _commands = [];
    private readonly List<McpServerInfo> _mcps = [];
    private readonly List<SkillInfo> _skills = [];
    private readonly List<PromptAttachment> _attachments = [];
    private readonly List<string> _linkedSkillIds = [];
    private readonly List<ChatMessage> _lastMessages = [];
    private readonly List<AutocompleteItem> _activeAutocomplete = [];
    private readonly SemaphoreSlim _dialogLock = new(1, 1);
    private readonly SemaphoreSlim _loadMessagesGate = new(1, 1);
    private readonly ConcurrentQueue<string> _pendingLogLines = new();
    private readonly DispatcherQueueTimer _logFlushTimer;

    private AppThemePalette _theme = AppThemePalette.Claude;
    private string? _activeSessionId;
    private string _selectedAgentId = "build";
    private ModelInfo? _selectedModel;
    private string? _selectedVariant;
    private string _lastRenderedSignature = string.Empty;
    private string _autocompleteMode = string.Empty; // "/" or "@"
    private int _autocompleteTokenStart;
    private bool _sidebarVisible = true;
    private bool _userPinnedSidebar;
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

            string iconPath = System.IO.Path.Combine(AppContext.BaseDirectory, "Assets", "opencode.ico");
            if (File.Exists(iconPath))
            {
                AppWindow.SetIcon(iconPath);
            }

            ExtendsContentIntoTitleBar = true;
            SetTitleBar(AppTitleBar);
            ApplyTitleBarCaptionColors(_theme);
        }
        catch
        {
        }
    }

    private void ApplyTitleBarCaptionColors(AppThemePalette theme)
    {
        try
        {
            var tb = AppWindow.TitleBar;
            tb.ButtonBackgroundColor = Colors.Transparent;
            tb.ButtonInactiveBackgroundColor = Colors.Transparent;
            tb.ButtonForegroundColor = theme.TextPrimary;
            tb.ButtonHoverForegroundColor = Colors.White;
            tb.ButtonHoverBackgroundColor = Color.FromArgb(28, 255, 255, 255);
            tb.ButtonPressedForegroundColor = Colors.White;
            tb.ButtonPressedBackgroundColor = Color.FromArgb(48, 255, 255, 255);
            tb.ButtonInactiveForegroundColor = theme.TextSecondary;
        }
        catch
        {
        }
    }

    // ── Live 4-Theme Engine (Claude, Gemini, OpenCode, ChatGPT) ───────────────

    private void ApplyTheme(AppThemePalette theme, bool reRenderMessages = true)
    {
        _theme = theme;
        ApplyTitleBarCaptionColors(theme);

        var canvasBrush = new SolidColorBrush(theme.Canvas);
        var sidebarBrush = new SolidColorBrush(theme.Sidebar);
        var cardBrush = new SolidColorBrush(theme.Card);
        var borderBrush = new SolidColorBrush(theme.Border);
        var dividerBrush = new SolidColorBrush(theme.Divider);
        var accentBrush = new SolidColorBrush(theme.Accent);
        var accentContainerBrush = new SolidColorBrush(theme.AccentContainer);
        var textPrimaryBrush = new SolidColorBrush(theme.TextPrimary);
        var textSecondaryBrush = new SolidColorBrush(theme.TextSecondary);

        RootGrid.Background = canvasBrush;
        MainWorkspaceGrid.Background = canvasBrush;
        AppTitleBar.Background = sidebarBrush;
        AppTitleBar.BorderBrush = dividerBrush;
        SidebarPanel.Background = sidebarBrush;
        SidebarPanel.BorderBrush = dividerBrush;
        SidebarFooterBorder.BorderBrush = dividerBrush;
        ActiveSessionBar.BorderBrush = dividerBrush;

        TitleBarBrandBadge.Background = accentContainerBrush;
        TitleBarBrandBadge.BorderBrush = accentBrush;
        TitleBarBrandGlyph.Foreground = accentBrush;
        TitleBarAppName.Foreground = textPrimaryBrush;
        TitleBarStatusPill.Background = cardBrush;
        TitleBarStatusPill.BorderBrush = borderBrush;
        TitleBarStatusText.Foreground = textPrimaryBrush;

        HeroBrandBadge.Background = accentContainerBrush;
        HeroBrandBadge.BorderBrush = accentBrush;
        HeroBrandGlyph.Foreground = accentBrush;
        HeroGreetingText.Foreground = textPrimaryBrush;

        SessionModelBadge.Background = cardBrush;
        SessionModelBadge.BorderBrush = borderBrush;
        SessionModelBadgeText.Foreground = textSecondaryBrush;
        ActiveSessionHeader.Foreground = textPrimaryBrush;

        ComposerCard.Background = cardBrush;
        ComposerCard.BorderBrush = borderBrush;
        AutocompletePopupBorder.Background = cardBrush;
        AutocompletePopupBorder.BorderBrush = borderBrush;
        AgentPillsShell.Background = canvasBrush;
        AgentPillsShell.BorderBrush = borderBrush;

        PromptInput.Foreground = textPrimaryBrush;
        SessionSearchBox.Background = canvasBrush;
        SessionSearchBox.BorderBrush = borderBrush;
        SessionSearchBox.Foreground = textPrimaryBrush;

        EngineLogsBox.Background = new SolidColorBrush(theme.CodeSurface);
        EngineLogsBox.BorderBrush = borderBrush;
        EngineLogsBox.Foreground = textPrimaryBrush;

        ServerUrlBox.Background = cardBrush;
        ServerUrlBox.BorderBrush = borderBrush;
        ServerUrlBox.Foreground = textPrimaryBrush;
        ServerPasswordBox.Background = cardBrush;
        ServerPasswordBox.BorderBrush = borderBrush;
        ServerPasswordBox.Foreground = textPrimaryBrush;
        WorkingDirBox.Background = cardBrush;
        WorkingDirBox.BorderBrush = borderBrush;
        WorkingDirBox.Foreground = textPrimaryBrush;

        NewChatIcon.Foreground = accentBrush;
        NewChatLabel.Foreground = textPrimaryBrush;
        McpSectionHeader.Foreground = accentBrush;
        SkillsSectionHeader.Foreground = accentBrush;

        // Apply hover-proof colors to all themed buttons
        Button[] surfaceButtons =
        [
            NewChatBtn, ReconnectBtn, QuickPrompt1, QuickPrompt2, QuickPrompt3,
            McpRefreshBtn, StopEngineBtn, ClearLogsBtn, ResetPermsBtn
        ];
        foreach (var b in surfaceButtons)
        {
            AppThemePalette.ApplyButtonColors(
                b,
                theme.Card,
                theme.CardHover,
                theme.Border,
                theme.TextPrimary,
                Colors.White,
                theme.Border,
                theme.Accent);
        }

        Button[] ghostButtons =
        [
            SidebarToggleBtn, NavMcpBtn, NavPermBtn, NavEngineBtn, NavSettingsBtn,
            ReloadSessionsBtn, RenameSessionBtn, ForkSessionBtn, CompactSessionBtn,
            AttachBtn, SlashTriggerBtn, AtTriggerBtn, ModelPickerBtn, VariantPickerBtn
        ];
        foreach (var b in ghostButtons)
        {
            AppThemePalette.ApplyButtonColors(
                b,
                Colors.Transparent,
                theme.CardHover,
                theme.Border,
                theme.TextPrimary,
                Colors.White,
                Colors.Transparent,
                theme.Border);
        }

        Button[] accentButtons = [SendBtn, StartEngineBtn, SaveSettingsBtn];
        foreach (var b in accentButtons)
        {
            AppThemePalette.ApplyButtonColors(
                b,
                theme.Accent,
                theme.AccentHover,
                theme.Accent,
                theme.OnAccent,
                theme.OnAccent,
                Colors.Transparent,
                Colors.Transparent);
        }
        SendBtnIcon.Foreground = new SolidColorBrush(theme.OnAccent);

        RenderThemeSwatches();
        RenderAgentPills();
        RenderSidebarSessions(SessionSearchBox.Text);
        RenderMcpAndSkills(_mcps, _skills);
        BuildPermissionsUi();

        if (reRenderMessages && _lastMessages.Count > 0)
        {
            RenderChatMessages(_lastMessages);
        }
    }

    private void RenderThemeSwatches()
    {
        ThemeSwatchesGrid.Children.Clear();
        for (int i = 0; i < AppThemePalette.All.Length; i++)
        {
            var p = AppThemePalette.All[i];
            bool selected = p.Id.Equals(_theme.Id, StringComparison.OrdinalIgnoreCase);

            var previewRow = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 8, VerticalAlignment = VerticalAlignment.Center };
            previewRow.Children.Add(new Border
            {
                Width = 24,
                Height = 24,
                CornerRadius = new CornerRadius(12),
                Background = new SolidColorBrush(p.Canvas),
                BorderBrush = new SolidColorBrush(p.Accent),
                BorderThickness = new Thickness(2.5),
                Child = new Ellipse
                {
                    Width = 10,
                    Height = 10,
                    Fill = new SolidColorBrush(p.Accent),
                    HorizontalAlignment = HorizontalAlignment.Center,
                    VerticalAlignment = VerticalAlignment.Center,
                },
            });

            var textCol = new StackPanel { Spacing = 1 };
            textCol.Children.Add(new TextBlock
            {
                Text = p.DisplayName,
                FontFamily = AppThemePalette.UiFont,
                FontSize = 13.5,
                FontWeight = FontWeights.SemiBold,
                Foreground = new SolidColorBrush(p.TextPrimary),
            });
            textCol.Children.Add(new TextBlock
            {
                Text = selected ? "Active theme" : "Click to switch",
                FontFamily = AppThemePalette.UiFont,
                FontSize = 11,
                Foreground = new SolidColorBrush(selected ? p.Accent : p.TextSecondary),
            });
            previewRow.Children.Add(textCol);

            var btn = new Button
            {
                HorizontalAlignment = HorizontalAlignment.Stretch,
                HorizontalContentAlignment = HorizontalAlignment.Left,
                CornerRadius = new CornerRadius(12),
                BorderThickness = new Thickness(selected ? 2 : 1),
                Padding = new Thickness(14, 12, 14, 12),
                Content = previewRow,
            };
            AppThemePalette.ApplyButtonColors(
                btn,
                p.Card,
                p.CardHover,
                p.Border,
                p.TextPrimary,
                Colors.White,
                selected ? p.Accent : p.Border,
                p.Accent);

            var captured = p;
            btn.Click += (_, _) =>
            {
                ApplyTheme(captured);
                SettingsStatusText.Text = $"Switched theme to {captured.DisplayName}.";
                _ = Task.Run(() => _app.SettingsStore.Update(s => s with { ColorTheme = captured.Id }));
            };

            Grid.SetRow(btn, i / 2);
            Grid.SetColumn(btn, i % 2);
            ThemeSwatchesGrid.Children.Add(btn);
        }
    }

    private void RootGrid_SizeChanged(object sender, SizeChangedEventArgs e)
    {
        double w = e.NewSize.Width;
        if (w <= 0) return;

        if (!_userPinnedSidebar)
        {
            if (w < 880 && _sidebarVisible)
            {
                SetSidebarVisible(false);
            }
            else if (w >= 960 && !_sidebarVisible)
            {
                SetSidebarVisible(true);
            }
        }

        HeroQuickPromptsPanel.Orientation = w < 720 ? Orientation.Vertical : Orientation.Horizontal;
    }

    private void SetSidebarVisible(bool visible)
    {
        _sidebarVisible = visible;
        SidebarColumn.Width = visible ? new GridLength(264) : new GridLength(0);
        SidebarPanel.Visibility = visible ? Visibility.Visible : Visibility.Collapsed;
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

        ApplyTheme(AppThemePalette.FromId(cfg.ColorTheme), reRenderMessages: false);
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
        SetConnectionBadge("Connecting...", AppThemePalette.Amber);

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
            SetConnectionBadge($"Starting OpenCode :{port}...", AppThemePalette.Amber);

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
                SetConnectionBadge($"Offline: {ex.Message}", AppThemePalette.Coral);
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
            SetConnectionBadge($"v{info.Version} · :{port}", AppThemePalette.Emerald);

            string? wd = _app.SettingsStore.Current.WorkingDirectory;
            var sessionsTask = _app.ApiClient.ListSessionsAsync(ct: ct);
            var agentsTask = _app.ApiClient.ListAgentsAsync(wd, ct);
            var modelsTask = _app.ApiClient.ListModelsAsync(wd, ct);
            var defaultModelTask = _app.ApiClient.GetDefaultModelAsync(wd, ct);
            var commandsTask = SafeFetchAsync(() => _app.ApiClient.ListCommandsAsync(wd, ct));
            var mcpsTask = SafeFetchAsync(() => _app.ApiClient.ListMcpServersAsync(wd, ct));
            var skillsTask = SafeFetchAsync(() => _app.ApiClient.ListSkillsAsync(wd, ct));

            await Task.WhenAll(sessionsTask, agentsTask, modelsTask, defaultModelTask, commandsTask, mcpsTask, skillsTask).ConfigureAwait(false);

            var sessions = sessionsTask.Result;
            var agents = agentsTask.Result;
            var models = modelsTask.Result.Where(m => m.Enabled).ToList();
            if (models.Count == 0) models = modelsTask.Result;
            var defModel = defaultModelTask.Result;
            var commands = commandsTask.Result;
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
                SelectInitialModel(defModel);

                _commands.Clear();
                _commands.AddRange(commands);

                _mcps.Clear();
                _mcps.AddRange(mcps);

                _skills.Clear();
                _skills.AddRange(skills);

                RenderMcpAndSkills(_mcps, _skills);
            });

            StartSseLoop();
        }
        catch (Exception ex)
        {
            SetConnectionBadge($"Sync Error: {ex.Message}", AppThemePalette.Coral);
        }
    }

    private static async Task<List<T>> SafeFetchAsync<T>(Func<Task<List<T>>> call)
    {
        try { return await call().ConfigureAwait(false); }
        catch { return []; }
    }

    // ── Sidebar Sessions, Agent Pills & Model/Variant Flyouts ─────────────────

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
                BorderThickness = new Thickness(1),
                CornerRadius = new CornerRadius(8),
                Padding = new Thickness(10, 7, 10, 7),
                Content = new TextBlock
                {
                    Text = title,
                    FontFamily = AppThemePalette.UiFont,
                    FontSize = 12.5,
                    FontWeight = isActive ? FontWeights.SemiBold : FontWeights.Normal,
                    Foreground = new SolidColorBrush(isActive ? _theme.TextPrimary : _theme.TextSecondary),
                    TextTrimming = TextTrimming.CharacterEllipsis,
                },
            };

            AppThemePalette.ApplyButtonColors(
                btn,
                isActive ? _theme.Card : Colors.Transparent,
                _theme.CardHover,
                _theme.Border,
                isActive ? _theme.TextPrimary : _theme.TextSecondary,
                _theme.TextPrimary,
                isActive ? _theme.Border : Colors.Transparent,
                _theme.Border);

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
            Color agentColor = AppThemePalette.AgentAccentColor(agent.Id);
            Color activeBg = Color.FromArgb(46, agentColor.R, agentColor.G, agentColor.B);
            Color hoverBg = Color.FromArgb(active ? (byte)64 : (byte)28, agentColor.R, agentColor.G, agentColor.B);

            var pillRow = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 5 };
            pillRow.Children.Add(new Ellipse
            {
                Width = 6,
                Height = 6,
                Fill = new SolidColorBrush(active ? agentColor : _theme.TextSecondary),
                VerticalAlignment = VerticalAlignment.Center,
            });
            pillRow.Children.Add(new TextBlock
            {
                Text = agent.Name,
                FontFamily = AppThemePalette.UiFont,
                FontSize = 12,
                FontWeight = active ? FontWeights.SemiBold : FontWeights.Normal,
                Foreground = new SolidColorBrush(active ? _theme.TextPrimary : _theme.TextSecondary),
                VerticalAlignment = VerticalAlignment.Center,
            });

            var btn = new Button
            {
                Content = pillRow,
                BorderThickness = new Thickness(1),
                CornerRadius = new CornerRadius(7),
                Padding = new Thickness(9, 4, 9, 4),
            };
            AppThemePalette.ApplyButtonColors(
                btn,
                active ? activeBg : Colors.Transparent,
                hoverBg,
                activeBg,
                active ? _theme.TextPrimary : _theme.TextSecondary,
                Colors.White,
                active ? agentColor : Colors.Transparent,
                agentColor);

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

    private void SelectInitialModel(ModelInfo? preferred)
    {
        ModelInfo? chosen = null;
        if (preferred is not null)
        {
            chosen = _models.FirstOrDefault(m =>
                m.EffectiveModelId.Equals(preferred.EffectiveModelId, StringComparison.OrdinalIgnoreCase) &&
                m.ProviderId.Equals(preferred.ProviderId, StringComparison.OrdinalIgnoreCase))
                ?? _models.FirstOrDefault(m =>
                    m.EffectiveModelId.Equals(preferred.EffectiveModelId, StringComparison.OrdinalIgnoreCase));
        }

        chosen ??= _selectedModel is not null
            ? _models.FirstOrDefault(m => m.EffectiveModelId.Equals(_selectedModel.EffectiveModelId, StringComparison.OrdinalIgnoreCase))
            : null;

        chosen ??= preferred ?? _models.FirstOrDefault();

        if (chosen is not null)
        {
            SetActiveModel(chosen, _selectedVariant, syncToServer: false);
        }
    }

    private void SetActiveModel(ModelInfo model, string? preferredVariant, bool syncToServer)
    {
        _selectedModel = model;
        ModelPickerLabel.Text = model.DisplayLabel;
        SessionModelBadgeText.Text = model.DisplayLabel;
        ConfigureVariantMenu(model, preferredVariant);

        if (syncToServer)
        {
            ApplyActiveModelToSession();
        }
    }

    private void ConfigureVariantMenu(ModelInfo model, string? preferredVariant)
    {
        var variants = model.Variants;
        if (variants is null || variants.Count == 0)
        {
            VariantPickerBtn.Visibility = Visibility.Collapsed;
            VariantPickerBtn.Flyout = null;
            _selectedVariant = null;
            return;
        }

        string chosen = variants.FirstOrDefault(v =>
            !string.IsNullOrWhiteSpace(preferredVariant) &&
            v.Equals(preferredVariant, StringComparison.OrdinalIgnoreCase)) ?? variants[0];

        _selectedVariant = chosen;
        VariantPickerLabel.Text = char.ToUpperInvariant(chosen[0]) + chosen[1..];
        VariantPickerBtn.Visibility = Visibility.Visible;

        var menu = new MenuFlyout();
        foreach (var v in variants)
        {
            string captured = v;
            var item = new MenuFlyoutItem { Text = char.ToUpperInvariant(v[0]) + v[1..] };
            item.Click += (_, _) =>
            {
                _selectedVariant = captured;
                VariantPickerLabel.Text = char.ToUpperInvariant(captured[0]) + captured[1..];
                ApplyActiveModelToSession();
            };
            menu.Items.Add(item);
        }
        VariantPickerBtn.Flyout = menu;
    }

    private void ModelPickerFlyout_Opening(object sender, object e)
    {
        ModelSearchBox.Text = string.Empty;
        RenderModelFlyoutList(string.Empty);
    }

    private void ModelSearchBox_TextChanged(object sender, TextChangedEventArgs e)
    {
        RenderModelFlyoutList(ModelSearchBox.Text);
    }

    private void RenderModelFlyoutList(string filter)
    {
        ModelFlyoutList.Children.Clear();
        string q = (filter ?? string.Empty).Trim();

        var matches = _models.Where(m =>
            string.IsNullOrEmpty(q) ||
            m.DisplayLabel.Contains(q, StringComparison.OrdinalIgnoreCase) ||
            m.ProviderId.Contains(q, StringComparison.OrdinalIgnoreCase) ||
            m.EffectiveModelId.Contains(q, StringComparison.OrdinalIgnoreCase)).ToList();

        if (matches.Count == 0)
        {
            ModelFlyoutList.Children.Add(new TextBlock
            {
                Text = _models.Count == 0 ? "No models loaded from server." : "No matching models.",
                FontFamily = AppThemePalette.UiFont,
                FontSize = 12,
                Foreground = new SolidColorBrush(_theme.TextSecondary),
                Margin = new Thickness(8, 6, 8, 6),
            });
            return;
        }

        foreach (var m in matches)
        {
            bool isSelected = _selectedModel is not null &&
                m.EffectiveModelId.Equals(_selectedModel.EffectiveModelId, StringComparison.OrdinalIgnoreCase) &&
                m.ProviderId.Equals(_selectedModel.ProviderId, StringComparison.OrdinalIgnoreCase);

            var row = new Grid { ColumnSpacing = 8 };
            row.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });
            row.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });

            var textStack = new StackPanel { Spacing = 1 };
            textStack.Children.Add(new TextBlock
            {
                Text = m.DisplayLabel,
                FontFamily = AppThemePalette.UiFont,
                FontSize = 12.5,
                FontWeight = isSelected ? FontWeights.SemiBold : FontWeights.Normal,
                Foreground = new SolidColorBrush(isSelected ? _theme.Accent : _theme.TextPrimary),
                TextTrimming = TextTrimming.CharacterEllipsis,
            });
            textStack.Children.Add(new TextBlock
            {
                Text = m.ProviderId,
                FontFamily = AppThemePalette.MonoFont,
                FontSize = 10.5,
                Foreground = new SolidColorBrush(_theme.TextSecondary),
            });
            row.Children.Add(textStack);

            if (isSelected)
            {
                var check = new FontIcon
                {
                    Glyph = "\uE73E",
                    FontSize = 12,
                    Foreground = new SolidColorBrush(_theme.Accent),
                    VerticalAlignment = VerticalAlignment.Center,
                };
                Grid.SetColumn(check, 1);
                row.Children.Add(check);
            }

            var btn = new Button
            {
                HorizontalAlignment = HorizontalAlignment.Stretch,
                HorizontalContentAlignment = HorizontalAlignment.Stretch,
                BorderThickness = new Thickness(1),
                CornerRadius = new CornerRadius(8),
                Padding = new Thickness(10, 7, 10, 7),
                Content = row,
            };
            AppThemePalette.ApplyButtonColors(
                btn,
                isSelected ? _theme.AccentContainer : Colors.Transparent,
                _theme.CardHover,
                _theme.Border,
                _theme.TextPrimary,
                Colors.White,
                isSelected ? _theme.Accent : Colors.Transparent,
                _theme.Border);

            var captured = m;
            btn.Click += (_, _) =>
            {
                SetActiveModel(captured, _selectedVariant, syncToServer: true);
                ModelPickerFlyout.Hide();
            };
            ModelFlyoutList.Children.Add(btn);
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

    // ── / Slash Commands & @ MCP/Skill Autocomplete ───────────────────────────

    private void SlashTrigger_Click(object sender, RoutedEventArgs e)
    {
        PromptInput.Text = "/";
        PromptInput.SelectionStart = 1;
        PromptInput.Focus(FocusState.Programmatic);
        UpdateAutocompletePopup();
    }

    private void AtTrigger_Click(object sender, RoutedEventArgs e)
    {
        string current = PromptInput.Text;
        if (!string.IsNullOrEmpty(current) && !char.IsWhiteSpace(current[^1]))
        {
            current += " ";
        }
        PromptInput.Text = current + "@";
        PromptInput.SelectionStart = PromptInput.Text.Length;
        PromptInput.Focus(FocusState.Programmatic);
        UpdateAutocompletePopup();
    }

    private void HideAutocomplete()
    {
        _autocompleteMode = string.Empty;
        _activeAutocomplete.Clear();
        AutocompletePopupBorder.Visibility = Visibility.Collapsed;
    }

    private void UpdateAutocompletePopup()
    {
        string text = PromptInput.Text ?? string.Empty;
        int caret = PromptInput.SelectionStart;
        if (caret < 0 || caret > text.Length) caret = text.Length;

        // 1. Slash command at start of input (no spaces yet)
        if (text.StartsWith('/') && !text[..caret].Contains(' ') && !text[..caret].Contains('\n'))
        {
            string query = text[1..caret];
            _autocompleteMode = "/";
            _autocompleteTokenStart = 0;
            ShowSlashAutocomplete(query);
            return;
        }

        // 2. @ mention token (MCP server or Skill)
        int atIdx = text.LastIndexOf('@', Math.Max(0, caret - 1));
        if (atIdx >= 0 && caret > atIdx)
        {
            bool boundaryOk = atIdx == 0 || char.IsWhiteSpace(text[atIdx - 1]);
            string token = text[(atIdx + 1)..caret];
            if (boundaryOk && !token.Contains(' ') && !token.Contains('\n'))
            {
                _autocompleteMode = "@";
                _autocompleteTokenStart = atIdx;
                ShowAtAutocomplete(token);
                return;
            }
        }

        HideAutocomplete();
    }

    private void ShowSlashAutocomplete(string query)
    {
        var items = new List<AutocompleteItem>();

        foreach (var cmd in _commands)
        {
            string name = cmd.Name.TrimStart('/');
            if (string.IsNullOrEmpty(query) ||
                name.Contains(query, StringComparison.OrdinalIgnoreCase) ||
                (cmd.Description?.Contains(query, StringComparison.OrdinalIgnoreCase) ?? false))
            {
                items.Add(new AutocompleteItem("command", $"/{name}", cmd.Description ?? "Server slash command", $"/{name} ", "CMD"));
            }
        }

        // Built-in local commands
        (string name, string desc)[] builtins =
        [
            ("btw", "Ask an ephemeral side question without cluttering the thread"),
            ("compact", "Compact the current session history"),
            ("new", "Start a fresh chat session"),
        ];
        foreach (var (name, desc) in builtins)
        {
            if (items.Any(x => x.Title.Equals($"/{name}", StringComparison.OrdinalIgnoreCase))) continue;
            if (string.IsNullOrEmpty(query) || name.Contains(query, StringComparison.OrdinalIgnoreCase))
            {
                items.Add(new AutocompleteItem("command", $"/{name}", desc, $"/{name} ", "APP"));
            }
        }

        RenderAutocompleteItems("Slash Commands", items);
    }

    private void ShowAtAutocomplete(string query)
    {
        var items = new List<AutocompleteItem>();

        foreach (var sk in _skills)
        {
            if (string.IsNullOrEmpty(query) ||
                sk.Name.Contains(query, StringComparison.OrdinalIgnoreCase) ||
                sk.Id.Contains(query, StringComparison.OrdinalIgnoreCase) ||
                (sk.Description?.Contains(query, StringComparison.OrdinalIgnoreCase) ?? false))
            {
                items.Add(new AutocompleteItem(
                    "skill",
                    $"@skill:{sk.Name}",
                    sk.Description ?? "Link & activate OpenCode skill",
                    $"@skill:{sk.Name} ",
                    "SKILL",
                    sk.Id));
            }
        }

        foreach (var m in _mcps)
        {
            string label = string.IsNullOrWhiteSpace(m.Title) ? m.Name : m.Title;
            if (string.IsNullOrEmpty(query) ||
                m.Name.Contains(query, StringComparison.OrdinalIgnoreCase) ||
                label.Contains(query, StringComparison.OrdinalIgnoreCase))
            {
                string st = m.Status?.Status ?? "unknown";
                items.Add(new AutocompleteItem(
                    "mcp",
                    $"@mcp:{m.Name}",
                    $"{label} ({st})",
                    $"@mcp:{m.Name} ",
                    st.Equals("connected", StringComparison.OrdinalIgnoreCase) ? "MCP · ON" : "MCP"));
            }
        }

        RenderAutocompleteItems("Link MCP Server or Skill", items);
    }

    private void RenderAutocompleteItems(string header, List<AutocompleteItem> items)
    {
        _activeAutocomplete.Clear();
        AutocompleteItemsPanel.Children.Clear();

        if (items.Count == 0)
        {
            AutocompletePopupBorder.Visibility = Visibility.Collapsed;
            return;
        }

        AutocompleteHeaderText.Text = header;
        foreach (var item in items.Take(10))
        {
            _activeAutocomplete.Add(item);

            var row = new Grid { ColumnSpacing = 10 };
            row.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });
            row.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });

            var left = new StackPanel { Spacing = 1 };
            left.Children.Add(new TextBlock
            {
                Text = item.Title,
                FontFamily = AppThemePalette.MonoFont,
                FontSize = 12.5,
                FontWeight = FontWeights.SemiBold,
                Foreground = new SolidColorBrush(_theme.TextPrimary),
            });
            if (!string.IsNullOrWhiteSpace(item.Subtitle))
            {
                left.Children.Add(new TextBlock
                {
                    Text = item.Subtitle,
                    FontFamily = AppThemePalette.UiFont,
                    FontSize = 11.5,
                    Foreground = new SolidColorBrush(_theme.TextSecondary),
                    TextTrimming = TextTrimming.CharacterEllipsis,
                });
            }
            row.Children.Add(left);

            if (!string.IsNullOrWhiteSpace(item.Badge))
            {
                var badge = new Border
                {
                    Padding = new Thickness(7, 2, 7, 2),
                    CornerRadius = new CornerRadius(6),
                    Background = new SolidColorBrush(_theme.AccentContainer),
                    BorderBrush = new SolidColorBrush(_theme.Accent),
                    BorderThickness = new Thickness(1),
                    VerticalAlignment = VerticalAlignment.Center,
                    Child = new TextBlock
                    {
                        Text = item.Badge,
                        FontFamily = AppThemePalette.MonoFont,
                        FontSize = 10,
                        Foreground = new SolidColorBrush(_theme.Accent),
                    },
                };
                Grid.SetColumn(badge, 1);
                row.Children.Add(badge);
            }

            var btn = new Button
            {
                HorizontalAlignment = HorizontalAlignment.Stretch,
                HorizontalContentAlignment = HorizontalAlignment.Stretch,
                BorderThickness = new Thickness(1),
                CornerRadius = new CornerRadius(8),
                Padding = new Thickness(10, 6, 10, 6),
                Content = row,
            };
            AppThemePalette.ApplyButtonColors(
                btn,
                Colors.Transparent,
                _theme.CardHover,
                _theme.Border,
                _theme.TextPrimary,
                Colors.White,
                Colors.Transparent,
                _theme.Border);

            var captured = item;
            btn.Click += (_, _) => AcceptAutocompleteItem(captured);
            AutocompleteItemsPanel.Children.Add(btn);
        }

        AutocompletePopupBorder.Visibility = Visibility.Visible;
    }

    private void AcceptAutocompleteItem(AutocompleteItem item)
    {
        string text = PromptInput.Text ?? string.Empty;
        int caret = Math.Clamp(PromptInput.SelectionStart, 0, text.Length);
        int start = Math.Clamp(_autocompleteTokenStart, 0, caret);

        string next = text[..start] + item.InsertValue + text[caret..];
        PromptInput.Text = next;
        PromptInput.SelectionStart = start + item.InsertValue.Length;
        PromptInput.Focus(FocusState.Programmatic);

        if (item.Kind == "skill" && !string.IsNullOrWhiteSpace(item.SkillId))
        {
            LinkSkillToCurrentChat(item.SkillId);
        }

        HideAutocomplete();
    }

    private void LinkSkillToCurrentChat(string skillId)
    {
        if (!_linkedSkillIds.Contains(skillId, StringComparer.OrdinalIgnoreCase))
        {
            _linkedSkillIds.Add(skillId);
            RenderAttachmentChips();
        }

        if (_activeSessionId is not null)
        {
            string sid = _activeSessionId;
            _ = Task.Run(async () =>
            {
                try { await _app.ApiClient.ActivateSkillAsync(sid, skillId).ConfigureAwait(false); } catch { }
            });
        }
    }

    // ── Chat Messages & SSE ───────────────────────────────────────────────────

    private void OpenSession(SessionInfo session)
    {
        _activeSessionId = session.Id;
        _lastRenderedSignature = string.Empty;
        _lastMessages.Clear();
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
                SetActiveModel(matched, session.Model.Variant, syncToServer: false);
            }
            else
            {
                SessionModelBadgeText.Text = session.Model.Id;
            }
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

                _lastMessages.Clear();
                _lastMessages.AddRange(msgs);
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
                MessagesPanel.Children.Add(BuildUserBubble(m.Text));
            }
            else
            {
                var container = new StackPanel { Spacing = 8, Margin = new Thickness(0, 4, 0, 6) };

                // Header row: Brand mark + OpenCode + model label + Copy button
                var hdr = new Grid();
                hdr.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });
                hdr.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });

                var meta = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 8, VerticalAlignment = VerticalAlignment.Center };
                meta.Children.Add(new Border
                {
                    Width = 20,
                    Height = 20,
                    CornerRadius = new CornerRadius(5),
                    Background = new SolidColorBrush(_theme.AccentContainer),
                    BorderBrush = new SolidColorBrush(_theme.Accent),
                    BorderThickness = new Thickness(1),
                    Child = new TextBlock
                    {
                        Text = ">_",
                        FontFamily = AppThemePalette.MonoFont,
                        FontSize = 9,
                        FontWeight = FontWeights.Bold,
                        Foreground = new SolidColorBrush(_theme.Accent),
                        HorizontalAlignment = HorizontalAlignment.Center,
                        VerticalAlignment = VerticalAlignment.Center,
                    },
                });
                meta.Children.Add(new TextBlock
                {
                    Text = "OpenCode",
                    FontFamily = AppThemePalette.UiFont,
                    FontSize = 12.5,
                    FontWeight = FontWeights.SemiBold,
                    Foreground = new SolidColorBrush(_theme.TextPrimary),
                    VerticalAlignment = VerticalAlignment.Center,
                });
                if (!string.IsNullOrWhiteSpace(m.ModelLabel))
                {
                    meta.Children.Add(new TextBlock
                    {
                        Text = m.ModelLabel,
                        FontFamily = AppThemePalette.MonoFont,
                        FontSize = 11,
                        Foreground = new SolidColorBrush(_theme.TextSecondary),
                        VerticalAlignment = VerticalAlignment.Center,
                    });
                }

                var copyBtn = new Button
                {
                    Content = "Copy",
                    FontFamily = AppThemePalette.UiFont,
                    FontSize = 11,
                    BorderThickness = new Thickness(1),
                    CornerRadius = new CornerRadius(6),
                    Padding = new Thickness(8, 3, 8, 3),
                };
                AppThemePalette.ApplyButtonColors(
                    copyBtn,
                    Colors.Transparent,
                    _theme.CardHover,
                    _theme.Border,
                    _theme.TextSecondary,
                    _theme.TextPrimary,
                    _theme.Border,
                    _theme.Accent);

                string capturedText = m.Text;
                copyBtn.Click += (_, _) =>
                {
                    var dp = new DataPackage();
                    dp.SetText(capturedText);
                    Clipboard.SetContent(dp);
                    copyBtn.Content = "Copied!";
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
                        Background = new SolidColorBrush(_theme.CodeSurface),
                        BorderBrush = new SolidColorBrush(_theme.Border),
                        CornerRadius = new CornerRadius(10),
                        Margin = new Thickness(28, 0, 0, 0),
                        Content = new TextBlock
                        {
                            Text = m.Reasoning,
                            FontFamily = AppThemePalette.UiFont,
                            Foreground = new SolidColorBrush(_theme.TextSecondary),
                            FontSize = 12.5,
                            TextWrapping = TextWrapping.Wrap,
                            IsTextSelectionEnabled = true,
                        },
                    };
                    container.Children.Add(expander);
                }

                // Native Rich Markdown rendering (clickable links, headings, JetBrains Mono code blocks + Copy)
                if (!string.IsNullOrWhiteSpace(m.Text))
                {
                    var mdWrapper = new Border
                    {
                        Margin = new Thickness(28, 0, 0, 0),
                        Child = MarkdownRenderer.Render(m.Text, _theme),
                    };
                    container.Children.Add(mdWrapper);
                }

                MessagesPanel.Children.Add(container);
            }
        }

        MessagesScroll.UpdateLayout();
        MessagesScroll.ChangeView(null, MessagesScroll.ScrollableHeight, null, disableAnimation: false);
    }

    private Border BuildUserBubble(string text)
    {
        return new Border
        {
            HorizontalAlignment = HorizontalAlignment.Right,
            MaxWidth = 560,
            Padding = new Thickness(14, 10, 14, 10),
            CornerRadius = new CornerRadius(14),
            Background = new SolidColorBrush(_theme.Card),
            BorderBrush = new SolidColorBrush(_theme.Border),
            BorderThickness = new Thickness(1),
            Child = new TextBlock
            {
                Text = text,
                FontFamily = AppThemePalette.UiFont,
                Foreground = new SolidColorBrush(_theme.TextPrimary),
                FontSize = 14,
                LineHeight = 21,
                TextWrapping = TextWrapping.Wrap,
                IsTextSelectionEnabled = true,
            },
        };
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
        AttachmentsPanel.Visibility = (_attachments.Count > 0 || _linkedSkillIds.Count > 0)
            ? Visibility.Visible
            : Visibility.Collapsed;

        foreach (var skId in _linkedSkillIds.ToList())
        {
            var chip = new Button
            {
                Content = $"@skill:{skId}  ×",
                FontFamily = AppThemePalette.MonoFont,
                FontSize = 11,
                BorderThickness = new Thickness(1),
                CornerRadius = new CornerRadius(12),
                Padding = new Thickness(10, 3, 10, 3),
            };
            AppThemePalette.ApplyButtonColors(
                chip,
                _theme.AccentContainer,
                _theme.CardHover,
                _theme.Border,
                _theme.Accent,
                Colors.White,
                _theme.Accent,
                _theme.Accent);

            string captured = skId;
            chip.Click += (_, _) =>
            {
                _linkedSkillIds.Remove(captured);
                RenderAttachmentChips();
            };
            AttachmentsPanel.Children.Add(chip);
        }

        foreach (var att in _attachments.ToList())
        {
            var chip = new Button
            {
                Content = $"{att.Name}  ×",
                FontFamily = AppThemePalette.UiFont,
                FontSize = 11,
                BorderThickness = new Thickness(1),
                CornerRadius = new CornerRadius(12),
                Padding = new Thickness(10, 3, 10, 3),
            };
            AppThemePalette.ApplyButtonColors(
                chip,
                _theme.Canvas,
                _theme.CardHover,
                _theme.Border,
                _theme.TextPrimary,
                Colors.White,
                _theme.Border,
                _theme.Accent);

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
        UpdateAutocompletePopup();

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
        if (AutocompletePopupBorder.Visibility == Visibility.Visible)
        {
            if (e.Key == global::Windows.System.VirtualKey.Escape)
            {
                e.Handled = true;
                HideAutocomplete();
                return;
            }
            if (e.Key == global::Windows.System.VirtualKey.Tab && _activeAutocomplete.Count > 0)
            {
                e.Handled = true;
                AcceptAutocompleteItem(_activeAutocomplete[0]);
                return;
            }
        }

        if (e.Key == global::Windows.System.VirtualKey.Enter)
        {
            var shiftState = InputKeyboardSource.GetKeyStateForCurrentThread(global::Windows.System.VirtualKey.Shift);
            if (!shiftState.HasFlag(CoreVirtualKeyStates.Down))
            {
                e.Handled = true;
                HideAutocomplete();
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
        HideAutocomplete();

        // Built-in client slash commands
        if (text.Equals("/new", StringComparison.OrdinalIgnoreCase))
        {
            PromptInput.Text = string.Empty;
            NewChat_Click(sender, e);
            return;
        }
        if (text.Equals("/compact", StringComparison.OrdinalIgnoreCase) && _activeSessionId is not null)
        {
            PromptInput.Text = string.Empty;
            CompactSession_Click(sender, e);
            return;
        }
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
        var skillsToActivate = _linkedSkillIds.ToList();
        _attachments.Clear();
        _linkedSkillIds.Clear();
        RenderAttachmentChips();

        PromptInput.Text = string.Empty;
        HeroEmptyState.Visibility = Visibility.Collapsed;
        MessagesScroll.Visibility = Visibility.Visible;
        StopBtn.Visibility = Visibility.Visible;

        MessagesPanel.Children.Add(BuildUserBubble(text));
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

            foreach (var skId in skillsToActivate)
            {
                try { await _app.ApiClient.ActivateSkillAsync(targetSession, skId); } catch { }
            }

            _ = Task.Run(() => _app.SettingsStore.SetDraft(targetSession, string.Empty));

            // If user typed a known server slash command (/init, /review, etc.), invoke /command endpoint
            if (text.StartsWith('/'))
            {
                int spaceIdx = text.IndexOf(' ');
                string cmdName = (spaceIdx > 0 ? text[1..spaceIdx] : text[1..]).Trim();
                string cmdArgs = spaceIdx > 0 ? text[(spaceIdx + 1)..].Trim() : string.Empty;
                bool isServerCmd = _commands.Any(c => c.Name.TrimStart('/').Equals(cmdName, StringComparison.OrdinalIgnoreCase));
                if (isServerCmd)
                {
                    await _app.ApiClient.RunCommandAsync(targetSession, cmdName, cmdArgs);
                }
                else
                {
                    await _app.ApiClient.SendPromptAsync(targetSession, text, filesToSend);
                }
            }
            else
            {
                await _app.ApiClient.SendPromptAsync(targetSession, text, filesToSend);
            }

            _lastRenderedSignature = string.Empty;
            await LoadMessagesAsync(targetSession);
        }
        catch (Exception ex)
        {
            MessagesPanel.Children.Add(new TextBlock
            {
                Text = $"[Error] {ex.Message}",
                FontFamily = AppThemePalette.UiFont,
                Foreground = new SolidColorBrush(AppThemePalette.Coral),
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
            Title = $"/btw · {question}",
            Content = new ScrollViewer
            {
                MaxHeight = 420,
                HorizontalScrollMode = ScrollMode.Disabled,
                HorizontalScrollBarVisibility = ScrollBarVisibility.Disabled,
                Content = MarkdownRenderer.Render(answer, _theme),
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
        _lastMessages.Clear();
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
            McpListPanel.Children.Add(new TextBlock
            {
                Text = "No MCP servers configured.",
                FontFamily = AppThemePalette.UiFont,
                Foreground = new SolidColorBrush(_theme.TextSecondary),
            });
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
                infoStack.Children.Add(new TextBlock
                {
                    Text = m.Title ?? m.Name,
                    FontFamily = AppThemePalette.UiFont,
                    FontWeight = FontWeights.SemiBold,
                    Foreground = new SolidColorBrush(_theme.TextPrimary),
                });
                infoStack.Children.Add(new TextBlock
                {
                    Text = string.IsNullOrWhiteSpace(m.Status?.Error) ? $"Status: {m.Status?.Status ?? "unknown"}" : $"Error: {m.Status.Error}",
                    FontFamily = AppThemePalette.UiFont,
                    FontSize = 12,
                    Foreground = new SolidColorBrush(connected ? AppThemePalette.Emerald : _theme.TextSecondary),
                    TextWrapping = TextWrapping.Wrap,
                });

                var actionBtn = new Button
                {
                    Content = connected ? "Disconnect" : "Connect",
                    FontFamily = AppThemePalette.UiFont,
                    BorderThickness = new Thickness(1),
                    CornerRadius = new CornerRadius(7),
                    Padding = new Thickness(10, 5, 10, 5),
                };
                AppThemePalette.ApplyButtonColors(
                    actionBtn,
                    _theme.Canvas,
                    _theme.CardHover,
                    _theme.Border,
                    _theme.TextPrimary,
                    Colors.White,
                    _theme.Border,
                    _theme.Accent);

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
                    Background = new SolidColorBrush(_theme.Card),
                    BorderBrush = new SolidColorBrush(_theme.Border),
                    BorderThickness = new Thickness(1),
                    Child = row,
                });
            }
        }

        SkillsListPanel.Children.Clear();
        if (skills.Count == 0)
        {
            SkillsListPanel.Children.Add(new TextBlock
            {
                Text = "No skills configured.",
                FontFamily = AppThemePalette.UiFont,
                Foreground = new SolidColorBrush(_theme.TextSecondary),
            });
        }
        else
        {
            foreach (var sk in skills)
            {
                var row = new Grid { ColumnSpacing = 12 };
                row.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });
                row.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });

                var stack = new StackPanel { Spacing = 2 };
                stack.Children.Add(new TextBlock
                {
                    Text = sk.Name,
                    FontFamily = AppThemePalette.UiFont,
                    FontWeight = FontWeights.SemiBold,
                    Foreground = new SolidColorBrush(_theme.TextPrimary),
                });
                if (!string.IsNullOrWhiteSpace(sk.Description))
                {
                    stack.Children.Add(new TextBlock
                    {
                        Text = sk.Description,
                        FontFamily = AppThemePalette.UiFont,
                        FontSize = 12,
                        Foreground = new SolidColorBrush(_theme.TextSecondary),
                        TextWrapping = TextWrapping.Wrap,
                    });
                }

                var linkBtn = new Button
                {
                    Content = "Link in Chat",
                    FontFamily = AppThemePalette.UiFont,
                    BorderThickness = new Thickness(1),
                    CornerRadius = new CornerRadius(7),
                    Padding = new Thickness(10, 5, 10, 5),
                };
                AppThemePalette.ApplyButtonColors(
                    linkBtn,
                    _theme.AccentContainer,
                    _theme.CardHover,
                    _theme.Border,
                    _theme.Accent,
                    Colors.White,
                    _theme.Accent,
                    _theme.Accent);

                var captured = sk;
                linkBtn.Click += (_, _) =>
                {
                    LinkSkillToCurrentChat(captured.Id);
                    SwitchPage("chat");
                };

                Grid.SetColumn(stack, 0);
                Grid.SetColumn(linkBtn, 1);
                row.Children.Add(stack);
                row.Children.Add(linkBtn);

                SkillsListPanel.Children.Add(new Border
                {
                    Padding = new Thickness(14, 10, 14, 10),
                    CornerRadius = new CornerRadius(10),
                    Background = new SolidColorBrush(_theme.Card),
                    BorderBrush = new SolidColorBrush(_theme.Border),
                    BorderThickness = new Thickness(1),
                    Child = row,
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
                Background = new SolidColorBrush(_theme.Card),
                BorderBrush = new SolidColorBrush(_theme.Border),
                BorderThickness = new Thickness(1),
            };

            var row = new Grid { ColumnSpacing = 12 };
            row.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });
            row.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });

            var textStack = new StackPanel { Spacing = 2 };
            textStack.Children.Add(new TextBlock
            {
                Text = $"[{desc.Risk}] {desc.Title}",
                FontFamily = AppThemePalette.UiFont,
                FontWeight = FontWeights.SemiBold,
                Foreground = new SolidColorBrush(_theme.TextPrimary),
            });
            textStack.Children.Add(new TextBlock
            {
                Text = $"{desc.Description} ({desc.EndpointHint})",
                FontFamily = AppThemePalette.UiFont,
                Foreground = new SolidColorBrush(_theme.TextSecondary),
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
        _userPinnedSidebar = true;
        SetSidebarVisible(!_sidebarVisible);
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
            SetConnectionBadge("Offline (Engine stopped)", AppThemePalette.Coral);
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
