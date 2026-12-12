using OpenCode.Core.Security;
using OpenCode.Core.Storage;
using Xunit;

namespace OpenCode.Core.Tests;

public sealed class AiPermissionManagerTests : IDisposable
{
    private readonly string _tempFile = Path.Combine(Path.GetTempPath(), $"opencode_test_{Guid.NewGuid():N}.json");

    [Fact]
    public async Task HighRiskCapability_DefaultsToDeny()
    {
        using var killSwitch = new KillSwitchState();
        var store = new AppSettingsStore(_tempFile);
        var mgr = new AiPermissionManager(store, killSwitch);

        var outcome = await mgr.RequestAccessAsync(AiCapability.ForegroundInput, "Click", "x=10,y=10");
        Assert.Equal(GateOutcome.DeniedByUser, outcome);
    }

    [Fact]
    public async Task KillSwitch_OverridesAllowAlways_Immediately()
    {
        using var killSwitch = new KillSwitchState();
        var store = new AppSettingsStore(_tempFile);
        var mgr = new AiPermissionManager(store, killSwitch);

        Assert.Equal(GateOutcome.Allowed, await mgr.RequestAccessAsync(AiCapability.SystemInfo, "Info", "RAM"));

        killSwitch.Trigger();
        Assert.Equal(GateOutcome.DeniedByKillSwitch, await mgr.RequestAccessAsync(AiCapability.SystemInfo, "Info", "RAM"));

        killSwitch.Reset();
        Assert.Equal(GateOutcome.Allowed, await mgr.RequestAccessAsync(AiCapability.SystemInfo, "Info", "RAM"));
    }

    [Fact]
    public async Task AskPolicy_PromptsAndPersistsAllowAlways()
    {
        using var killSwitch = new KillSwitchState();
        var store = new AppSettingsStore(_tempFile);
        int promptCount = 0;

        var mgr = new AiPermissionManager(
            store,
            killSwitch,
            promptHandler: (_, _) =>
            {
                promptCount++;
                return Task.FromResult(AiPermissionManager.PermissionDecision.AllowAlways);
            });

        Assert.Equal(GateOutcome.Allowed, await mgr.RequestAccessAsync(AiCapability.ClipboardWrite, "Copy", "hello"));
        Assert.Equal(GateOutcome.Allowed, await mgr.RequestAccessAsync(AiCapability.ClipboardWrite, "Copy", "world"));
        Assert.Equal(1, promptCount);
        Assert.Equal(PermissionPolicy.AllowAlways, mgr.GetPolicy(AiCapability.ClipboardWrite));
    }

    [Fact]
    public async Task OsPrivacyProbe_FailsClosedWhenUnavailable()
    {
        using var killSwitch = new KillSwitchState();
        var store = new AppSettingsStore(_tempFile);
        var mgr = new AiPermissionManager(store, killSwitch, osReadinessProbe: _ => false);
        mgr.SetPolicy(AiCapability.MicrophoneVoice, PermissionPolicy.AllowAlways);

        var outcome = await mgr.RequestAccessAsync(AiCapability.MicrophoneVoice, "Mic", "WASAPI");
        Assert.Equal(GateOutcome.OsPermissionMissing, outcome);
    }

    public void Dispose()
    {
        try { if (File.Exists(_tempFile)) File.Delete(_tempFile); } catch { }
    }
}
