using System.Diagnostics;
using System.Net;
using System.Net.Sockets;
using System.Security.Cryptography;
using System.Text;
using System.Text.Json;
using System.Web;
using OpenCode.Core.Models;
using OpenCode.Core.Native;
using OpenCode.Core.Security;
using OpenCode.Core.Storage;

namespace OpenCode.Core.Bridge;

/// <summary>
/// Loopback-only (127.0.0.1) HTTP bridge mirroring Android's StandaloneBridgeServer.kt.
/// Secured by a 256-bit cryptographic X-Bridge-Token (constant-time compared), bounded body cap,
/// concurrency throttle, and strict AiPermissionManager + KillSwitch gates.
/// </summary>
public sealed class WindowsBridgeServer : IDisposable
{
    private const int MaxHeaderBytes = 16 * 1024;
    private const int MaxBodyBytes = 2 * 1024 * 1024;
    private const int MaxConcurrentClients = 16;

    private readonly AiPermissionManager _permissions;
    private readonly MemoryStore _memoryStore;
    private readonly KillSwitchState _killSwitch;
    private readonly byte[] _tokenBytes;
    private readonly SemaphoreSlim _concurrencyGate = new(MaxConcurrentClients, MaxConcurrentClients);
    private readonly CancellationTokenSource _shutdownCts = new();

    private TcpListener? _listener;
    private Task? _acceptLoop;
    private bool _disposed;

    public string Token { get; }
    public int Port { get; private set; }
    public string BaseUrl => Port > 0 ? $"http://127.0.0.1:{Port}" : string.Empty;

    public event Action<string, string>? BridgeActivity;

    public WindowsBridgeServer(
        AiPermissionManager permissions,
        MemoryStore memoryStore,
        KillSwitchState killSwitch)
    {
        _permissions = permissions;
        _memoryStore = memoryStore;
        _killSwitch = killSwitch;

        byte[] raw = RandomNumberGenerator.GetBytes(32);
        Token = Convert.ToHexString(raw).ToLowerInvariant();
        _tokenBytes = Encoding.ASCII.GetBytes(Token);
    }

    public void Start()
    {
        if (_disposed || _listener is not null) return;
        _listener = new TcpListener(IPAddress.Loopback, 0);
        _listener.Start(backlog: 16);
        Port = ((IPEndPoint)_listener.LocalEndpoint).Port;
        _acceptLoop = Task.Run(() => AcceptLoopAsync(_shutdownCts.Token));
    }

    private async Task AcceptLoopAsync(CancellationToken ct)
    {
        var listener = _listener;
        if (listener is null) return;

        while (!ct.IsCancellationRequested)
        {
            TcpClient client;
            try
            {
                client = await listener.AcceptTcpClientAsync(ct).ConfigureAwait(false);
            }
            catch (OperationCanceledException)
            {
                break;
            }
            catch (ObjectDisposedException)
            {
                break;
            }
            catch
            {
                continue;
            }

            if (!_concurrencyGate.Wait(0))
            {
                client.Dispose();
                continue;
            }

            _ = Task.Run(async () =>
            {
                try
                {
                    await HandleClientAsync(client, ct).ConfigureAwait(false);
                }
                finally
                {
                    client.Dispose();
                    _concurrencyGate.Release();
                }
            }, ct);
        }
    }

    private async Task HandleClientAsync(TcpClient client, CancellationToken ct)
    {
        client.ReceiveTimeout = 30_000;
        client.SendTimeout = 30_000;

        using var stream = client.GetStream();
        using var reqCts = CancellationTokenSource.CreateLinkedTokenSource(ct);
        reqCts.CancelAfter(TimeSpan.FromSeconds(70));

        var headerBuf = new MemoryStream(1024);
        var single = new byte[1];
        int match = 0;

        while (headerBuf.Length < MaxHeaderBytes)
        {
            int n = await stream.ReadAsync(single.AsMemory(0, 1), reqCts.Token).ConfigureAwait(false);
            if (n <= 0) return;
            byte b = single[0];
            headerBuf.WriteByte(b);
            match = (match, b) switch
            {
                (0, (byte)'\r') => 1,
                (1, (byte)'\n') => 2,
                (2, (byte)'\r') => 3,
                (3, (byte)'\n') => 4,
                _ => 0,
            };
            if (match == 4) break;
        }

        string headerText = Encoding.UTF8.GetString(headerBuf.GetBuffer(), 0, (int)headerBuf.Length);
        string[] lines = headerText.Split("\r\n", StringSplitOptions.RemoveEmptyEntries);
        if (lines.Length == 0)
        {
            await WriteJsonAsync(stream, 400, new BridgeErrorResponse("Bad Request", 400), reqCts.Token);
            return;
        }

        string[] reqParts = lines[0].Split(' ', 3);
        if (reqParts.Length < 2)
        {
            await WriteJsonAsync(stream, 400, new BridgeErrorResponse("Bad Request", 400), reqCts.Token);
            return;
        }

        string method = reqParts[0].ToUpperInvariant();
        string fullTarget = reqParts[1];
        var headers = new Dictionary<string, string>(StringComparer.OrdinalIgnoreCase);
        for (int i = 1; i < lines.Length; i++)
        {
            int idx = lines[i].IndexOf(':');
            if (idx > 0)
            {
                headers[lines[i][..idx].Trim()] = lines[i][(idx + 1)..].Trim();
            }
        }

        if (!headers.TryGetValue("x-bridge-token", out var providedToken) || !IsValidToken(providedToken))
        {
            await WriteJsonAsync(stream, 401, new BridgeErrorResponse("Unauthorized", 401), reqCts.Token);
            return;
        }

        int contentLength = 0;
        if (headers.TryGetValue("content-length", out var clStr) && int.TryParse(clStr, out var parsedLen))
        {
            if (parsedLen < 0 || parsedLen > MaxBodyBytes)
            {
                await WriteJsonAsync(stream, 413, new BridgeErrorResponse("Payload Too Large", 413), reqCts.Token);
                return;
            }
            contentLength = parsedLen;
        }

        string bodyText = string.Empty;
        if (contentLength > 0)
        {
            byte[] bodyBytes = new byte[contentLength];
            int totalRead = 0;
            while (totalRead < contentLength)
            {
                int n = await stream.ReadAsync(bodyBytes.AsMemory(totalRead, contentLength - totalRead), reqCts.Token).ConfigureAwait(false);
                if (n <= 0) break;
                totalRead += n;
            }
            bodyText = Encoding.UTF8.GetString(bodyBytes, 0, totalRead).Trim();
        }

        int qIdx = fullTarget.IndexOf('?');
        string pathOnly = qIdx >= 0 ? fullTarget[..qIdx] : fullTarget;
        var query = HttpUtility.ParseQueryString(qIdx >= 0 ? fullTarget[(qIdx + 1)..] : string.Empty);

        BridgeActivity?.Invoke(method, pathOnly);

        switch (pathOnly)
        {
            case "/health":
                await WriteJsonAsync(stream, 200, new BridgeOkResponse(true, _killSwitch.IsEngaged ? "kill_switch_engaged" : "ready"), reqCts.Token);
                return;

            case "/info":
                if (!await EnforceGateAsync(stream, AiCapability.SystemInfo, "Read Windows System Info", "CPU, RAM, Power, OS", reqCts.Token)) return;
                await WriteRawJsonAsync(stream, 200, JsonSerializer.Serialize(WindowsSystemInfo.CaptureSystemInfo(), OpenCodeJsonContext.Default.SystemInfoSnapshot), reqCts.Token);
                return;

            case "/windows":
                if (!await EnforceGateAsync(stream, AiCapability.WindowInspection, "List Visible Desktop Windows", "Active window titles & PIDs", reqCts.Token)) return;
                await WriteRawJsonAsync(stream, 200, JsonSerializer.Serialize(WindowsSystemInfo.EnumerateVisibleWindows(), OpenCodeJsonContext.Default.ListWindowSummary), reqCts.Token);
                return;

            case "/clipboard" when method == "GET":
                if (!await EnforceGateAsync(stream, AiCapability.ClipboardRead, "Read Windows Clipboard", "Current clipboard text", reqCts.Token)) return;
                string clipText = WindowsSystemInfo.ReadClipboardText() ?? string.Empty;
                await WriteTextAsync(stream, 200, clipText, reqCts.Token);
                return;

            case "/clipboard" when method == "POST":
                if (!await EnforceGateAsync(stream, AiCapability.ClipboardWrite, "Write to Windows Clipboard", $"{bodyText.Length} chars", reqCts.Token)) return;
                bool wrote = WindowsSystemInfo.WriteClipboardText(bodyText);
                await WriteJsonAsync(stream, wrote ? 200 : 500, new BridgeOkResponse(wrote, wrote ? "copied" : "clipboard_busy"), reqCts.Token);
                return;

            case "/open":
            {
                string target = query["target"] ?? bodyText;
                if (string.IsNullOrWhiteSpace(target))
                {
                    await WriteJsonAsync(stream, 400, new BridgeErrorResponse("Missing target", 400), reqCts.Token);
                    return;
                }
                bool isUrl = Uri.TryCreate(target, UriKind.Absolute, out var uri) &&
                             (uri.Scheme is "http" or "https" or "mailto" or "ms-settings");
                var cap = isUrl ? AiCapability.OpenUrls : AiCapability.OpenFiles;
                if (!await EnforceGateAsync(stream, cap, isUrl ? "Open URL" : "Open File", target, reqCts.Token)) return;

                try
                {
                    Process.Start(new ProcessStartInfo(target) { UseShellExecute = true });
                    await WriteJsonAsync(stream, 200, new BridgeOkResponse(true, "opened"), reqCts.Token);
                }
                catch (Exception ex)
                {
                    await WriteJsonAsync(stream, 500, new BridgeErrorResponse(ex.Message, 500), reqCts.Token);
                }
                return;
            }

            case "/memory/view":
            {
                string? key = query["key"];
                if (string.IsNullOrWhiteSpace(key))
                {
                    var all = _memoryStore.ListAll();
                    await WriteRawJsonAsync(stream, 200, JsonSerializer.Serialize(all, OpenCodeJsonContext.Default.ListMemoryEntry), reqCts.Token);
                }
                else
                {
                    var item = _memoryStore.Get(key);
                    if (item is null)
                    {
                        await WriteJsonAsync(stream, 404, new BridgeErrorResponse("Memory key not found", 404), reqCts.Token);
                    }
                    else
                    {
                        await WriteRawJsonAsync(stream, 200, JsonSerializer.Serialize(item, OpenCodeJsonContext.Default.MemoryEntry), reqCts.Token);
                    }
                }
                return;
            }

            case "/memory/save" when method == "POST":
            {
                string? key = query["key"];
                if (string.IsNullOrWhiteSpace(key))
                {
                    await WriteJsonAsync(stream, 400, new BridgeErrorResponse("Missing key", 400), reqCts.Token);
                    return;
                }
                var saved = _memoryStore.Save(key, bodyText);
                await WriteRawJsonAsync(stream, 200, JsonSerializer.Serialize(saved, OpenCodeJsonContext.Default.MemoryEntry), reqCts.Token);
                return;
            }

            case "/memory/search":
            {
                string q = query["q"] ?? string.Empty;
                var matches = _memoryStore.Search(q);
                await WriteRawJsonAsync(stream, 200, JsonSerializer.Serialize(matches, OpenCodeJsonContext.Default.ListMemoryEntry), reqCts.Token);
                return;
            }

            case "/memory/delete":
            {
                string? key = query["key"];
                bool removed = !string.IsNullOrWhiteSpace(key) && _memoryStore.Delete(key);
                await WriteJsonAsync(stream, removed ? 200 : 404, new BridgeOkResponse(removed, removed ? "deleted" : "not_found"), reqCts.Token);
                return;
            }

            default:
                await WriteJsonAsync(stream, 404, new BridgeErrorResponse("Endpoint not found", 404), reqCts.Token);
                return;
        }
    }

    private async Task<bool> EnforceGateAsync(
        NetworkStream stream,
        AiCapability capability,
        string actionTitle,
        string targetDetail,
        CancellationToken ct)
    {
        var outcome = await _permissions.RequestAccessAsync(capability, actionTitle, targetDetail, ct).ConfigureAwait(false);
        if (outcome == GateOutcome.Allowed) return true;

        var desc = CapabilityCatalog.Get(capability);
        (int code, string msg) = outcome switch
        {
            GateOutcome.DeniedByKillSwitch => (423, "Hardware Kill Switch (Ctrl+Alt+Esc) is engaged. Reset kill switch in OpenCode Desktop."),
            GateOutcome.OsPermissionMissing => (412, $"Windows OS privacy permission for '{desc.Title}' is disabled."),
            _ => (403, $"Permission denied for '{desc.Title}'. Update it in OpenCode Desktop > Permissions."),
        };
        await WriteJsonAsync(stream, code, new BridgeErrorResponse(msg, code), ct).ConfigureAwait(false);
        return false;
    }

    private bool IsValidToken(string provided)
    {
        if (string.IsNullOrEmpty(provided)) return false;
        byte[] candidate = Encoding.ASCII.GetBytes(provided);
        return candidate.Length == _tokenBytes.Length &&
               CryptographicOperations.FixedTimeEquals(candidate, _tokenBytes);
    }

    private static Task WriteJsonAsync(NetworkStream stream, int statusCode, BridgeErrorResponse body, CancellationToken ct) =>
        WriteRawJsonAsync(stream, statusCode, JsonSerializer.Serialize(body, OpenCodeJsonContext.Default.BridgeErrorResponse), ct);

    private static Task WriteJsonAsync(NetworkStream stream, int statusCode, BridgeOkResponse body, CancellationToken ct) =>
        WriteRawJsonAsync(stream, statusCode, JsonSerializer.Serialize(body, OpenCodeJsonContext.Default.BridgeOkResponse), ct);

    private static Task WriteRawJsonAsync(NetworkStream stream, int statusCode, string json, CancellationToken ct) =>
        WriteResponseAsync(stream, statusCode, "application/json; charset=utf-8", json, ct);

    private static Task WriteTextAsync(NetworkStream stream, int statusCode, string text, CancellationToken ct) =>
        WriteResponseAsync(stream, statusCode, "text/plain; charset=utf-8", text, ct);

    private static async Task WriteResponseAsync(NetworkStream stream, int statusCode, string contentType, string body, CancellationToken ct)
    {
        byte[] payload = Encoding.UTF8.GetBytes(body);
        string statusText = statusCode switch
        {
            200 => "OK",
            400 => "Bad Request",
            401 => "Unauthorized",
            403 => "Forbidden",
            404 => "Not Found",
            412 => "Precondition Failed",
            413 => "Payload Too Large",
            423 => "Locked",
            _ => "Internal Server Error",
        };

        string header =
            $"HTTP/1.1 {statusCode} {statusText}\r\n" +
            $"Content-Type: {contentType}\r\n" +
            $"Content-Length: {payload.Length}\r\n" +
            "Connection: close\r\n" +
            "Cache-Control: no-store\r\n\r\n";

        byte[] headerBytes = Encoding.ASCII.GetBytes(header);
        await stream.WriteAsync(headerBytes, ct).ConfigureAwait(false);
        if (payload.Length > 0)
        {
            await stream.WriteAsync(payload, ct).ConfigureAwait(false);
        }
        await stream.FlushAsync(ct).ConfigureAwait(false);
    }

    public void Dispose()
    {
        if (_disposed) return;
        _disposed = true;
        try { _shutdownCts.Cancel(); } catch { }
        try { _listener?.Stop(); } catch { }
        _listener = null;
        try { _acceptLoop?.Wait(1000); } catch { }
        _shutdownCts.Dispose();
        _concurrencyGate.Dispose();
    }
}
