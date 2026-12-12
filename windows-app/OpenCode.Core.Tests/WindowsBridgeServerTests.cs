using System.Net;
using OpenCode.Core.Bridge;
using OpenCode.Core.Security;
using OpenCode.Core.Storage;
using Xunit;

namespace OpenCode.Core.Tests;

public sealed class WindowsBridgeServerTests : IDisposable
{
    private readonly string _settingsFile = Path.Combine(Path.GetTempPath(), $"opencode_bridge_s_{Guid.NewGuid():N}.json");
    private readonly string _memoryFile = Path.Combine(Path.GetTempPath(), $"opencode_bridge_m_{Guid.NewGuid():N}.json");

    [Fact]
    public async Task Bridge_RejectsUnauthorizedAndEnforcesPermissions()
    {
        using var killSwitch = new KillSwitchState();
        var settings = new AppSettingsStore(_settingsFile);
        var memory = new MemoryStore(_memoryFile);
        var perms = new AiPermissionManager(settings, killSwitch);

        using var bridge = new WindowsBridgeServer(perms, memory, killSwitch);
        bridge.Start();

        using var http = new HttpClient();

        // 1. Missing token -> 401
        using (var resp = await http.GetAsync($"{bridge.BaseUrl}/info"))
        {
            Assert.Equal(HttpStatusCode.Unauthorized, resp.StatusCode);
        }

        // 2. Valid token + SAFE /info -> 200
        using (var req = new HttpRequestMessage(HttpMethod.Get, $"{bridge.BaseUrl}/info"))
        {
            req.Headers.Add("X-Bridge-Token", bridge.Token);
            using var resp = await http.SendAsync(req);
            Assert.Equal(HttpStatusCode.OK, resp.StatusCode);
            string json = await resp.Content.ReadAsStringAsync();
            Assert.Contains("cpuCores", json, StringComparison.Ordinal);
        }

        // 3. Valid token + HIGH RISK GET /clipboard (default DENY) -> 403
        using (var req = new HttpRequestMessage(HttpMethod.Get, $"{bridge.BaseUrl}/clipboard"))
        {
            req.Headers.Add("X-Bridge-Token", bridge.Token);
            using var resp = await http.SendAsync(req);
            Assert.Equal(HttpStatusCode.Forbidden, resp.StatusCode);
        }

        // 4. Kill Switch engaged -> 423 Locked even on /info
        killSwitch.Trigger();
        using (var req = new HttpRequestMessage(HttpMethod.Get, $"{bridge.BaseUrl}/info"))
        {
            req.Headers.Add("X-Bridge-Token", bridge.Token);
            using var resp = await http.SendAsync(req);
            Assert.Equal(HttpStatusCode.Locked, resp.StatusCode);
        }
    }

    public void Dispose()
    {
        try { if (File.Exists(_settingsFile)) File.Delete(_settingsFile); } catch { }
        try { if (File.Exists(_memoryFile)) File.Delete(_memoryFile); } catch { }
    }
}
