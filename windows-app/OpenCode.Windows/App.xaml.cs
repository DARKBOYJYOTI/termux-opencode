using Microsoft.UI.Xaml;
using OpenCode.Core.Api;
using OpenCode.Core.Bridge;
using OpenCode.Core.Engine;
using OpenCode.Core.Security;
using OpenCode.Core.Storage;
using OpenCode.Windows.Controls;

namespace OpenCode.Windows;

public sealed partial class App : Application
{
    private MainWindow? _mainWindow;

    public AppSettingsStore SettingsStore { get; }
    public MemoryStore MemoryStore { get; }
    public KillSwitchState KillSwitch { get; }
    public AiPermissionManager PermissionManager { get; private set; } = null!;
    public WindowsBridgeServer BridgeServer { get; private set; } = null!;
    public OpenCodeEngineService EngineService { get; }
    public OpenCodeApiClient ApiClient { get; }
    private GlobalKillSwitchHotkey? _globalHotkey;

    public App()
    {
        InitializeComponent();
        UnhandledException += (_, e) =>
        {
            e.Handled = true;
        };

        SettingsStore = new AppSettingsStore();
        MemoryStore = new MemoryStore();
        KillSwitch = new KillSwitchState();
        EngineService = new OpenCodeEngineService();

        var cfg = SettingsStore.Current;
        ApiClient = new OpenCodeApiClient(cfg.ServerUrl, cfg.ServerPassword);
    }

    protected override void OnLaunched(LaunchActivatedEventArgs args)
    {
        _mainWindow = new MainWindow(this);

        PermissionManager = new AiPermissionManager(
            SettingsStore,
            KillSwitch,
            promptHandler: (req, ct) => _mainWindow.ShowPermissionApprovalAsync(req, ct));

        BridgeServer = new WindowsBridgeServer(PermissionManager, MemoryStore, KillSwitch);
        BridgeServer.Start();

        _globalHotkey = new GlobalKillSwitchHotkey(KillSwitch);

        _mainWindow.InitializeServices();
        _mainWindow.Closed += (_, _) => ShutdownServices();
        _mainWindow.Activate();
    }

    private void ShutdownServices()
    {
        _globalHotkey?.Dispose();
        _globalHotkey = null;
        EngineService.Dispose();
        BridgeServer?.Dispose();
        ApiClient.Dispose();
        KillSwitch.Dispose();
    }
}
