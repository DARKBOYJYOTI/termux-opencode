using System.Net;
using System.Net.Http.Headers;
using System.Runtime.CompilerServices;
using System.Text;
using System.Text.Json;
using System.Text.Json.Nodes;
using OpenCode.Core.Models;

namespace OpenCode.Core.Api;

/// <summary>
/// AOT-safe OpenCode HTTP + SSE API client mirroring Android's OpenCodeApi.kt.
/// Uses a single shared SocketsHttpHandler to prevent socket exhaustion and RAM leaks.
/// </summary>
public sealed class OpenCodeApiClient : IDisposable
{
    private readonly SocketsHttpHandler _handler;
    private readonly HttpClient _client;
    private readonly HttpClient _sseClient;
    private bool _disposed;

    public string BaseUrl { get; set; }
    public string Password { get; set; }

    public OpenCodeApiClient(string baseUrl = "http://127.0.0.1:4097", string password = "")
    {
        BaseUrl = NormalizeUrl(baseUrl);
        Password = password;

        _handler = new SocketsHttpHandler
        {
            PooledConnectionLifetime = TimeSpan.FromMinutes(5),
            PooledConnectionIdleTimeout = TimeSpan.FromMinutes(2),
            MaxConnectionsPerServer = 8,
            AutomaticDecompression = DecompressionMethods.GZip | DecompressionMethods.Deflate,
        };

        _client = new HttpClient(_handler, disposeHandler: false)
        {
            Timeout = TimeSpan.FromSeconds(30),
        };

        _sseClient = new HttpClient(_handler, disposeHandler: false)
        {
            Timeout = Timeout.InfiniteTimeSpan,
        };
    }

    public static string NormalizeUrl(string raw)
    {
        string trimmed = (raw ?? string.Empty).Trim().TrimEnd('/');
        if (string.IsNullOrEmpty(trimmed)) return "http://127.0.0.1:4097";
        if (!trimmed.StartsWith("http://", StringComparison.OrdinalIgnoreCase) &&
            !trimmed.StartsWith("https://", StringComparison.OrdinalIgnoreCase))
        {
            trimmed = "http://" + trimmed;
        }
        return trimmed;
    }

    private HttpRequestMessage CreateRequest(HttpMethod method, string path, string? jsonBody = null)
    {
        string url = NormalizeUrl(BaseUrl) + path;
        var req = new HttpRequestMessage(method, url);
        req.Headers.Accept.Add(new MediaTypeWithQualityHeaderValue("application/json"));
        if (!string.IsNullOrWhiteSpace(Password))
        {
            string creds = Convert.ToBase64String(Encoding.UTF8.GetBytes($"opencode:{Password}"));
            req.Headers.Authorization = new AuthenticationHeaderValue("Basic", creds);
        }
        if (jsonBody is not null)
        {
            req.Content = new StringContent(jsonBody, Encoding.UTF8, "application/json");
        }
        return req;
    }

    private async Task<JsonNode?> SendJsonAsync(HttpRequestMessage req, CancellationToken ct)
    {
        using var resp = await _client.SendAsync(req, ct).ConfigureAwait(false);
        string body = await resp.Content.ReadAsStringAsync(ct).ConfigureAwait(false);
        if (!resp.IsSuccessStatusCode)
        {
            throw new HttpRequestException($"HTTP {(int)resp.StatusCode}: {(body.Length > 200 ? body[..200] : body)}");
        }
        if (resp.StatusCode == HttpStatusCode.NoContent || string.IsNullOrWhiteSpace(body))
        {
            return null;
        }
        return JsonNode.Parse(body);
    }

    public async Task<ServerInfo> GetServerInfoAsync(CancellationToken ct = default)
    {
        using var req = CreateRequest(HttpMethod.Get, "/api/info");
        using var resp = await _client.SendAsync(req, ct).ConfigureAwait(false);
        resp.EnsureSuccessStatusCode();
        string body = await resp.Content.ReadAsStringAsync(ct).ConfigureAwait(false);
        return JsonSerializer.Deserialize(body, OpenCodeJsonContext.Default.ServerInfo)
            ?? new ServerInfo();
    }

    public async Task<List<SessionInfo>> ListSessionsAsync(int limit = 100, CancellationToken ct = default)
    {
        using var req = CreateRequest(HttpMethod.Get, $"/api/session?limit={limit}&order=desc&archived=false");
        var root = await SendJsonAsync(req, ct).ConfigureAwait(false);
        var dataArr = root?["data"] as JsonArray;
        if (dataArr is null) return [];

        var list = new List<SessionInfo>(dataArr.Count);
        foreach (var item in dataArr)
        {
            if (item is null) continue;
            var parsed = JsonSerializer.Deserialize(item.ToJsonString(), OpenCodeJsonContext.Default.SessionInfo);
            if (parsed is not null) list.Add(parsed);
        }
        return list;
    }

    public async Task<SessionInfo> CreateSessionAsync(string? title = null, string? directory = null, CancellationToken ct = default)
    {
        var payload = new JsonObject();
        if (!string.IsNullOrWhiteSpace(title)) payload["title"] = title;
        if (!string.IsNullOrWhiteSpace(directory))
        {
            payload["location"] = new JsonObject { ["directory"] = directory };
        }

        using var req = CreateRequest(HttpMethod.Post, "/api/session", payload.ToJsonString());
        var root = await SendJsonAsync(req, ct).ConfigureAwait(false);
        var dataNode = root?["data"] ?? root;
        if (dataNode is null) throw new InvalidOperationException("Empty create session response");
        return JsonSerializer.Deserialize(dataNode.ToJsonString(), OpenCodeJsonContext.Default.SessionInfo)
            ?? throw new InvalidOperationException("Invalid session response");
    }

    public async Task DeleteSessionAsync(string sessionId, CancellationToken ct = default)
    {
        using var req = CreateRequest(HttpMethod.Delete, $"/api/session/{Uri.EscapeDataString(sessionId)}");
        await SendJsonAsync(req, ct).ConfigureAwait(false);
    }

    public async Task SendPromptAsync(string sessionId, string text, CancellationToken ct = default)
    {
        var payload = new JsonObject
        {
            ["parts"] = new JsonArray
            {
                new JsonObject
                {
                    ["type"] = "text",
                    ["text"] = text,
                },
            },
        };
        using var req = CreateRequest(HttpMethod.Post, $"/api/session/{Uri.EscapeDataString(sessionId)}/prompt", payload.ToJsonString());
        await SendJsonAsync(req, ct).ConfigureAwait(false);
    }

    public async Task InterruptSessionAsync(string sessionId, CancellationToken ct = default)
    {
        using var req = CreateRequest(HttpMethod.Post, $"/api/session/{Uri.EscapeDataString(sessionId)}/abort", "{}");
        await SendJsonAsync(req, ct).ConfigureAwait(false);
    }

    /// <summary>
    /// /btw ephemeral side-question using POST /api/session/:id/generate (120s timeout).
    /// </summary>
    public async Task<string> GenerateSideQuestionAsync(string sessionId, string prompt, CancellationToken ct = default)
    {
        using var timeoutCts = CancellationTokenSource.CreateLinkedTokenSource(ct);
        timeoutCts.CancelAfter(TimeSpan.FromSeconds(120));

        var payload = new JsonObject { ["prompt"] = prompt };
        using var req = CreateRequest(
            HttpMethod.Post,
            $"/api/session/{Uri.EscapeDataString(sessionId)}/generate",
            payload.ToJsonString());

        using var resp = await _sseClient.SendAsync(req, timeoutCts.Token).ConfigureAwait(false);
        string body = await resp.Content.ReadAsStringAsync(timeoutCts.Token).ConfigureAwait(false);
        if (!resp.IsSuccessStatusCode)
        {
            throw new HttpRequestException($"HTTP {(int)resp.StatusCode}: {body}");
        }

        var root = JsonNode.Parse(body);
        return root?["data"]?["text"]?.GetValue<string>()
            ?? root?["text"]?.GetValue<string>()
            ?? body;
    }

    public async Task<List<ChatMessage>> GetSessionMessagesAsync(string sessionId, int limit = 200, CancellationToken ct = default)
    {
        using var req = CreateRequest(HttpMethod.Get, $"/api/session/{Uri.EscapeDataString(sessionId)}/message?limit={limit}");
        var root = await SendJsonAsync(req, ct).ConfigureAwait(false);
        var arr = (root?["data"] as JsonArray) ?? (root as JsonArray);
        if (arr is null) return [];

        var results = new List<ChatMessage>(arr.Count);
        foreach (var node in arr)
        {
            if (node is not JsonObject obj) continue;
            var info = obj["info"] as JsonObject ?? obj;
            string id = info["id"]?.GetValue<string>() ?? Guid.NewGuid().ToString("N");
            string role = info["role"]?.GetValue<string>() ?? "assistant";
            double created = info["time"]?["created"]?.GetValue<double>() ?? 0;

            var textSb = new StringBuilder();
            var reasoningSb = new StringBuilder();
            if (obj["parts"] is JsonArray parts)
            {
                foreach (var p in parts)
                {
                    if (p is not JsonObject pObj) continue;
                    string pType = pObj["type"]?.GetValue<string>() ?? string.Empty;
                    string pText = pObj["text"]?.GetValue<string>() ?? string.Empty;
                    if (pType == "reasoning") reasoningSb.Append(pText);
                    else if (pType == "text") textSb.Append(pText);
                }
            }

            results.Add(new ChatMessage(id, role, textSb.ToString(), reasoningSb.ToString(), created));
        }
        return results;
    }

    public async Task<List<McpServerInfo>> ListMcpServersAsync(CancellationToken ct = default)
    {
        using var req = CreateRequest(HttpMethod.Get, "/api/mcp");
        var root = await SendJsonAsync(req, ct).ConfigureAwait(false);
        var dataObj = (root?["data"] as JsonObject) ?? (root as JsonObject);
        if (dataObj is null) return [];

        var list = new List<McpServerInfo>();
        foreach (var kv in dataObj)
        {
            string status = kv.Value?["status"]?.GetValue<string>() ?? "unknown";
            string? err = kv.Value?["error"]?.GetValue<string>();
            list.Add(new McpServerInfo(kv.Key, kv.Key, new McpStatus(status, err)));
        }
        return list;
    }

    public async Task<List<SkillInfo>> ListSkillsAsync(CancellationToken ct = default)
    {
        using var req = CreateRequest(HttpMethod.Get, "/api/skill");
        var root = await SendJsonAsync(req, ct).ConfigureAwait(false);
        var arr = (root?["data"] as JsonArray) ?? (root as JsonArray);
        if (arr is null) return [];

        var list = new List<SkillInfo>(arr.Count);
        foreach (var item in arr)
        {
            if (item is null) continue;
            var parsed = JsonSerializer.Deserialize(item.ToJsonString(), OpenCodeJsonContext.Default.SkillInfo);
            if (parsed is not null) list.Add(parsed);
        }
        return list;
    }

    /// <summary>
    /// Streaming SSE reader with HttpCompletionOption.ResponseHeadersRead (zero response buffering).
    /// </summary>
    public async IAsyncEnumerable<string> StreamEventsAsync([EnumeratorCancellation] CancellationToken ct)
    {
        using var req = CreateRequest(HttpMethod.Get, "/api/event");
        req.Headers.Accept.Clear();
        req.Headers.Accept.Add(new MediaTypeWithQualityHeaderValue("text/event-stream"));

        using var resp = await _sseClient.SendAsync(req, HttpCompletionOption.ResponseHeadersRead, ct).ConfigureAwait(false);
        resp.EnsureSuccessStatusCode();

        await using var stream = await resp.Content.ReadAsStreamAsync(ct).ConfigureAwait(false);
        using var reader = new StreamReader(stream, Encoding.UTF8, detectEncodingFromByteOrderMarks: false, bufferSize: 4096, leaveOpen: true);

        var dataBuilder = new StringBuilder();
        while (!ct.IsCancellationRequested)
        {
            string? line = await reader.ReadLineAsync(ct).ConfigureAwait(false);
            if (line is null) break;

            if (line.Length == 0)
            {
                if (dataBuilder.Length > 0)
                {
                    yield return dataBuilder.ToString();
                    dataBuilder.Clear();
                }
                continue;
            }

            if (line.StartsWith("data:", StringComparison.Ordinal))
            {
                if (dataBuilder.Length > 0) dataBuilder.Append('\n');
                dataBuilder.Append(line.Length > 5 && line[5] == ' ' ? line[6..] : line[5..]);
            }
        }
    }

    public void Dispose()
    {
        if (_disposed) return;
        _disposed = true;
        _client.Dispose();
        _sseClient.Dispose();
        _handler.Dispose();
    }
}
