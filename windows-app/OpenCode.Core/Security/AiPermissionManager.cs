using System.Collections.Concurrent;
using OpenCode.Core.Storage;

namespace OpenCode.Core.Security;

/// <summary>
/// 3-tier risk-graded permission gate mirroring Android's AiPermissionManager.kt.
/// Enforces KillSwitch -> App Policy (Deny/Ask/Always) -> OS Readiness (fail-closed).
/// </summary>
public sealed class AiPermissionManager
{
    private readonly AppSettingsStore _settingsStore;
    private readonly KillSwitchState _killSwitch;
    private readonly ConcurrentDictionary<AiCapability, PermissionPolicy> _policies = new();
    private readonly Func<PermissionPromptRequest, CancellationToken, Task<PermissionDecision>>? _promptHandler;
    private readonly Func<AiCapability, bool>? _osReadinessProbe;

    public enum PermissionDecision
    {
        DenyOnce,
        DenyAlways,
        AllowOnce,
        AllowAlways,
    }

    public event Action<AiCapability, PermissionPolicy>? PolicyChanged;

    public AiPermissionManager(
        AppSettingsStore settingsStore,
        KillSwitchState killSwitch,
        Func<PermissionPromptRequest, CancellationToken, Task<PermissionDecision>>? promptHandler = null,
        Func<AiCapability, bool>? osReadinessProbe = null)
    {
        _settingsStore = settingsStore;
        _killSwitch = killSwitch;
        _promptHandler = promptHandler;
        _osReadinessProbe = osReadinessProbe;

        var saved = _settingsStore.Current.PermissionPolicies;
        foreach (var desc in CapabilityCatalog.All)
        {
            string? raw = saved is not null && saved.TryGetValue(desc.Id, out var val) ? val : null;
            _policies[desc.Capability] = CapabilityCatalog.PolicyFromKey(raw, desc.DefaultPolicy);
        }
    }

    public PermissionPolicy GetPolicy(AiCapability capability)
    {
        return _policies.TryGetValue(capability, out var p)
            ? p
            : CapabilityCatalog.Get(capability).DefaultPolicy;
    }

    public void SetPolicy(AiCapability capability, PermissionPolicy policy)
    {
        _policies[capability] = policy;
        var map = _policies.ToDictionary(
            kv => CapabilityCatalog.Get(kv.Key).Id,
            kv => CapabilityCatalog.PolicyToKey(kv.Value));
        _settingsStore.Update(s => s with { PermissionPolicies = map });
        PolicyChanged?.Invoke(capability, policy);
    }

    public void ResetDefaults()
    {
        foreach (var desc in CapabilityCatalog.All)
        {
            _policies[desc.Capability] = desc.DefaultPolicy;
        }
        var map = _policies.ToDictionary(
            kv => CapabilityCatalog.Get(kv.Key).Id,
            kv => CapabilityCatalog.PolicyToKey(kv.Value));
        _settingsStore.Update(s => s with { PermissionPolicies = map });
    }

    public async Task<GateOutcome> RequestAccessAsync(
        AiCapability capability,
        string actionTitle,
        string targetDetail,
        CancellationToken cancellationToken = default)
    {
        if (_killSwitch.IsEngaged)
        {
            return GateOutcome.DeniedByKillSwitch;
        }

        var descriptor = CapabilityCatalog.Get(capability);
        var policy = GetPolicy(capability);

        if (policy == PermissionPolicy.Deny)
        {
            return GateOutcome.DeniedByUser;
        }

        if (policy == PermissionPolicy.Ask)
        {
            if (_promptHandler is null)
            {
                // Fail closed when no interactive approval UI is attached
                return GateOutcome.DeniedByUser;
            }

            using var linked = CancellationTokenSource.CreateLinkedTokenSource(
                cancellationToken,
                _killSwitch.ActiveToken);
            linked.CancelAfter(TimeSpan.FromSeconds(60));

            var req = new PermissionPromptRequest(
                RequestId: Guid.NewGuid().ToString("N"),
                Descriptor: descriptor,
                ActionTitle: actionTitle,
                TargetDetail: targetDetail);

            PermissionDecision decision;
            try
            {
                decision = await _promptHandler(req, linked.Token).ConfigureAwait(false);
            }
            catch (OperationCanceledException)
            {
                return _killSwitch.IsEngaged
                    ? GateOutcome.DeniedByKillSwitch
                    : GateOutcome.DeniedByUser;
            }

            switch (decision)
            {
                case PermissionDecision.AllowAlways:
                    SetPolicy(capability, PermissionPolicy.AllowAlways);
                    break;
                case PermissionDecision.AllowOnce:
                    break;
                case PermissionDecision.DenyAlways:
                    SetPolicy(capability, PermissionPolicy.Deny);
                    return GateOutcome.DeniedByUser;
                default:
                    return GateOutcome.DeniedByUser;
            }
        }

        if (_killSwitch.IsEngaged)
        {
            return GateOutcome.DeniedByKillSwitch;
        }

        if (descriptor.RequiresOsPrivacyCheck && !CheckOsReadiness(capability))
        {
            return GateOutcome.OsPermissionMissing;
        }

        return GateOutcome.Allowed;
    }

    public bool CheckOsReadiness(AiCapability capability)
    {
        if (_osReadinessProbe is not null)
        {
            try
            {
                return _osReadinessProbe(capability);
            }
            catch
            {
                return false; // Fail-closed on unknown probe error
            }
        }

        return true;
    }
}
