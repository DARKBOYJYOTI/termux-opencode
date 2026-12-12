using System.Net;
using System.Net.Http.Headers;
using System.Runtime.CompilerServices;
using System.Text;
using System.Text.Json;
using System.Text.Json.Nodes;
using OpenCode.Core.Models;

namespace OpenCode.Core.Api;

/// <summary>
/// AOT-safe OpenCode v2 HTTP + SSE API client with full feature parity with Android's OpenCodeApi.kt.
/// Uses a single shared SocketsHttpHandler to prevent socket exhaustion and RAM leaks.
/// </summary>
public sealed class OpenCodeApiClient : IDisposable
{
    public const int DefaultPort = 4096;
    public const string DefaultBaseUrl = "http://127.0.0.1:4096";

    private readonly SocketsHttpHandler _handler;
    private readonly HttpClient _client;
    private readonly HttpClient _sseClient;
    private bool _disposed;

    public string BaseUrl { get; set; }
    public string Password { get; set; }

    public OpenCodeApiClient(string baseUrl = DefaultBaseUrl, string password = "")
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
        if (string.IsNullOrEmpty(trimmed)) return DefaultBaseUrl;
        if (!trimmed.StartsWith("http://", StringComparison.OrdinalIgnoreCase) &&
            !trimmed.StartsWith("https://", StringComparison.OrdinalIgnoreCase))
        {
            trimmed = "http://" + trimmed;
        }
        return trimmed;
    }

    public static bool IsLocalUrl(string url)
    {
        if (!Uri.TryCreate(NormalizeUrl(url), UriKind.Absolute, out var uri)) return false;
        return uri.Host.Equals("127.0.0.1", StringComparison.OrdinalIgnoreCase)
            || uri.Host.Equals("localhost", StringComparison.OrdinalIgnoreCase)
            || uri.Host.Equals("::1", StringComparison.OrdinalIgnoreCase);
    }

    public static int ExtractPort(string url, int fallback = DefaultPort)
    {
        if (Uri.TryCreate(NormalizeUrl(url), UriKind.Absolute, out var uri) && uri.Port > 0)
        {
            return uri.Port;
        }
        return fallback;
    }

    private static string WithDirectoryQuery(string path, string? directory)
    {
        if (string.IsNullOrWhiteSpace(directory)) return path;
        string sep = path.Contains('?') ? "&" : "?";
        return $"{path}{sep}directory={Uri.EscapeDataString(directory)}";
    }

    private static JsonNode? TryProp(JsonNode? node, string name) =>
        node is JsonObject obj && obj.TryGetPropertyValue(name, out var val) ? val : null;

    private static string? TryString(JsonNode? node, string name) =>
        TryProp(node, name) is JsonValue val && val.TryGetValue<string>(out var s) ? s : null;

    private static bool TryBool(JsonNode? node, string name, bool fallback)
    {
        var p = TryProp(node, name);
        if (p is JsonValue v)
        {
            if (v.TryGetValue<bool>(out var b)) return b;
            if (v.TryGetValue<string>(out var s) && bool.TryParse(s, out var bs)) return bs;
        }
        return fallback;
    }

    private static double TryDouble(JsonNode? node, string name) =>
        TryProp(node, name) is JsonValue val && val.TryGetValue<double>(out var d) ? d : 0;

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

    public async Task<List<SessionInfo>> ListSessionsAsync(int limit = 150, string? search = null, CancellationToken ct = default)
    {
        string path = $"/api/session?limit={limit}&order=desc&archived=false";
        if (!string.IsNullOrWhiteSpace(search))
        {
            path += $"&search={Uri.EscapeDataString(search.Trim())}";
        }
        using var req = CreateRequest(HttpMethod.Get, path);
        var root = await SendJsonAsync(req, ct).ConfigureAwait(false);
        var dataArr = (TryProp(root, "data") as JsonArray) ?? (root as JsonArray);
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

    public async Task<SessionInfo> CreateSessionAsync(
        string? title = null,
        string? directory = null,
        string? agent = null,
        ModelRef? model = null,
        CancellationToken ct = default)
    {
        var payload = new JsonObject();
        if (!string.IsNullOrWhiteSpace(title)) payload["title"] = title;
        if (!string.IsNullOrWhiteSpace(agent)) payload["agent"] = agent;
        if (model is not null)
        {
            var mObj = new JsonObject
            {
                ["id"] = model.Id,
                ["providerID"] = model.ProviderId,
            };
            if (!string.IsNullOrWhiteSpace(model.Variant)) mObj["variant"] = model.Variant;
            payload["model"] = mObj;
        }
        if (!string.IsNullOrWhiteSpace(directory))
        {
            payload["location"] = new JsonObject { ["directory"] = directory };
        }

        using var req = CreateRequest(HttpMethod.Post, "/api/session", payload.ToJsonString());
        var root = await SendJsonAsync(req, ct).ConfigureAwait(false);
        var dataNode = TryProp(root, "data") ?? root;
        if (dataNode is null) throw new InvalidOperationException("Empty create session response");
        return JsonSerializer.Deserialize(dataNode.ToJsonString(), OpenCodeJsonContext.Default.SessionInfo)
            ?? throw new InvalidOperationException("Invalid session response");
    }

    public async Task RenameSessionAsync(string sessionId, string title, CancellationToken ct = default)
    {
        var payload = new JsonObject { ["title"] = title };
        using var req = CreateRequest(HttpMethod.Patch, $"/api/session/{Uri.EscapeDataString(sessionId)}", payload.ToJsonString());
        await SendJsonAsync(req, ct).ConfigureAwait(false);
    }

    public async Task DeleteSessionAsync(string sessionId, CancellationToken ct = default)
    {
        using var req = CreateRequest(HttpMethod.Delete, $"/api/session/{Uri.EscapeDataString(sessionId)}");
        await SendJsonAsync(req, ct).ConfigureAwait(false);
    }

    public async Task<SessionInfo> ForkSessionAsync(string sessionId, CancellationToken ct = default)
    {
        using var req = CreateRequest(HttpMethod.Post, $"/api/session/{Uri.EscapeDataString(sessionId)}/fork", "{}");
        var root = await SendJsonAsync(req, ct).ConfigureAwait(false);
        var dataNode = TryProp(root, "data") ?? root;
        if (dataNode is null) throw new InvalidOperationException("Empty fork response");
        return JsonSerializer.Deserialize(dataNode.ToJsonString(), OpenCodeJsonContext.Default.SessionInfo)
            ?? throw new InvalidOperationException("Invalid fork response");
    }

    public async Task CompactSessionAsync(string sessionId, CancellationToken ct = default)
    {
        using var req = CreateRequest(HttpMethod.Post, $"/api/session/{Uri.EscapeDataString(sessionId)}/compact", "{}");
        await SendJsonAsync(req, ct).ConfigureAwait(false);
    }

    public async Task SwitchAgentAsync(string sessionId, string agentId, CancellationToken ct = default)
    {
        var payload = new JsonObject { ["agent"] = agentId };
        using var req = CreateRequest(HttpMethod.Post, $"/api/session/{Uri.EscapeDataString(sessionId)}/agent", payload.ToJsonString());
        await SendJsonAsync(req, ct).ConfigureAwait(false);
    }

    public async Task SwitchModelAsync(string sessionId, ModelRef model, CancellationToken ct = default)
    {
        var mObj = new JsonObject
        {
            ["id"] = model.Id,
            ["providerID"] = model.ProviderId,
        };
        if (!string.IsNullOrWhiteSpace(model.Variant)) mObj["variant"] = model.Variant;
        var payload = new JsonObject { ["model"] = mObj };
        using var req = CreateRequest(HttpMethod.Post, $"/api/session/{Uri.EscapeDataString(sessionId)}/model", payload.ToJsonString());
        await SendJsonAsync(req, ct).ConfigureAwait(false);
    }

    /// <summary>
    /// OpenCode v2 prompt endpoint: POST /api/session/:id/prompt with {"text": "...", "files": [...]}.
    /// </summary>
    public async Task SendPromptAsync(
        string sessionId,
        string text,
        IReadOnlyList<PromptAttachment>? files = null,
        CancellationToken ct = default)
    {
        var payload = new JsonObject
        {
            ["text"] = text,
        };
        if (files is { Count: > 0 })
        {
            var filesArr = new JsonArray();
            foreach (var f in files)
            {
                var fo = new JsonObject { ["uri"] = f.Uri };
                if (!string.IsNullOrWhiteSpace(f.Name)) fo["name"] = f.Name;
                filesArr.Add((JsonNode)fo);
            }
            payload["files"] = filesArr;
        }
        using var req = CreateRequest(HttpMethod.Post, $"/api/session/{Uri.EscapeDataString(sessionId)}/prompt", payload.ToJsonString());
        await SendJsonAsync(req, ct).ConfigureAwait(false);
    }

    public async Task RunCommandAsync(string sessionId, string name, string text = "", CancellationToken ct = default)
    {
        var payload = new JsonObject
        {
            ["name"] = name,
            ["text"] = text,
        };
        using var req = CreateRequest(HttpMethod.Post, $"/api/session/{Uri.EscapeDataString(sessionId)}/command", payload.ToJsonString());
        await SendJsonAsync(req, ct).ConfigureAwait(false);
    }

    public async Task ActivateSkillAsync(string sessionId, string skillId, CancellationToken ct = default)
    {
        var payload = new JsonObject { ["skill"] = skillId };
        using var req = CreateRequest(HttpMethod.Post, $"/api/session/{Uri.EscapeDataString(sessionId)}/skill", payload.ToJsonString());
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
        return TryString(TryProp(root, "data"), "text")
            ?? TryString(root, "text")
            ?? body;
    }

    // ── Agents, Models, Commands ──────────────────────────────────────────────

    public async Task<List<AgentInfo>> ListAgentsAsync(string? directory = null, CancellationToken ct = default)
    {
        using var req = CreateRequest(HttpMethod.Get, WithDirectoryQuery("/api/agent", directory));
        var root = await SendJsonAsync(req, ct).ConfigureAwait(false);
        var arr = (TryProp(root, "data") as JsonArray) ?? (root as JsonArray);
        if (arr is null) return [];

        var list = new List<AgentInfo>(arr.Count);
        foreach (var item in arr)
        {
            if (item is not JsonObject o) continue;
            string? id = TryString(o, "id");
            if (string.IsNullOrWhiteSpace(id)) continue;
            string name = TryString(o, "name") ?? id;
            string? desc = TryString(o, "description");
            string mode = TryString(o, "mode") ?? "primary";
            bool hidden = TryBool(o, "hidden", false);

            ModelRef? modelRef = null;
            if (TryProp(o, "model") is JsonObject mo)
            {
                string? mid = TryString(mo, "id") ?? TryString(mo, "modelID");
                string pid = TryString(mo, "providerID") ?? "opencode";
                string? variant = TryString(mo, "variant");
                if (!string.IsNullOrWhiteSpace(mid)) modelRef = new ModelRef(mid, pid, variant);
            }

            list.Add(new AgentInfo(id, name, desc, mode, hidden, modelRef));
        }
        return list;
    }

    private static ModelInfo? ParseModelInfo(JsonObject o)
    {
        string? id = TryString(o, "id");
        if (string.IsNullOrWhiteSpace(id)) return null;
        string modelId = TryString(o, "modelID") ?? id;
        string providerId = TryString(o, "providerID") ?? "default";
        string name = TryString(o, "name") ?? id;
        bool enabled = TryBool(o, "enabled", true);
        int contextLimit = (int)TryDouble(TryProp(o, "limit"), "context");

        var variants = new List<string>();
        var variantsNode = TryProp(o, "variants");
        if (variantsNode is JsonArray vArr)
        {
            foreach (var v in vArr)
            {
                string? vid = v is JsonObject vo
                    ? TryString(vo, "id") ?? TryString(vo, "name")
                    : v is JsonValue vv && vv.TryGetValue<string>(out var vs) ? vs : null;
                if (!string.IsNullOrWhiteSpace(vid)) variants.Add(vid);
            }
        }
        else if (variantsNode is JsonObject vObj)
        {
            foreach (var kv in vObj)
            {
                if (!string.IsNullOrWhiteSpace(kv.Key)) variants.Add(kv.Key);
            }
        }

        return new ModelInfo(id, providerId, name, TryString(o, "family"), enabled, contextLimit, modelId, variants);
    }

    public async Task<List<ModelInfo>> ListModelsAsync(string? directory = null, CancellationToken ct = default)
    {
        using var req = CreateRequest(HttpMethod.Get, WithDirectoryQuery("/api/model", directory));
        var root = await SendJsonAsync(req, ct).ConfigureAwait(false);
        var arr = (TryProp(root, "data") as JsonArray) ?? (root as JsonArray);
        if (arr is null) return [];

        var list = new List<ModelInfo>(arr.Count);
        foreach (var item in arr)
        {
            if (item is not JsonObject o) continue;
            var parsed = ParseModelInfo(o);
            if (parsed is not null) list.Add(parsed);
        }
        return list;
    }

    public async Task<ModelInfo?> GetDefaultModelAsync(string? directory = null, CancellationToken ct = default)
    {
        try
        {
            using var req = CreateRequest(HttpMethod.Get, WithDirectoryQuery("/api/model/default", directory));
            var root = await SendJsonAsync(req, ct).ConfigureAwait(false);
            if (TryProp(root, "data") is JsonObject dataObj) return ParseModelInfo(dataObj);
            if (root is JsonObject rootObj) return ParseModelInfo(rootObj);
        }
        catch
        {
        }
        return null;
    }

    public async Task<List<CommandInfo>> ListCommandsAsync(string? directory = null, CancellationToken ct = default)
    {
        using var req = CreateRequest(HttpMethod.Get, WithDirectoryQuery("/api/command", directory));
        var root = await SendJsonAsync(req, ct).ConfigureAwait(false);
        var arr = (TryProp(root, "data") as JsonArray) ?? (root as JsonArray);
        if (arr is null) return [];

        var list = new List<CommandInfo>(arr.Count);
        foreach (var item in arr)
        {
            if (item is null) continue;
            var parsed = JsonSerializer.Deserialize(item.ToJsonString(), OpenCodeJsonContext.Default.CommandInfo);
            if (parsed is not null) list.Add(parsed);
        }
        return list;
    }

    // ── Messages ──────────────────────────────────────────────────────────────

    public async Task<List<ChatMessage>> GetSessionMessagesAsync(string sessionId, int limit = 200, CancellationToken ct = default)
    {
        using var req = CreateRequest(HttpMethod.Get, $"/api/session/{Uri.EscapeDataString(sessionId)}/message?limit={limit}");
        var root = await SendJsonAsync(req, ct).ConfigureAwait(false);
        var arr = (TryProp(root, "data") as JsonArray) ?? (root as JsonArray);
        if (arr is null) return [];

        var results = new List<ChatMessage>(arr.Count);
        foreach (var node in arr)
        {
            if (node is not JsonObject obj) continue;

            string? msgType = TryString(obj, "type");
            if (!string.IsNullOrEmpty(msgType))
            {
                if (!msgType.Equals("user", StringComparison.OrdinalIgnoreCase) &&
                    !msgType.Equals("assistant", StringComparison.OrdinalIgnoreCase))
                {
                    continue;
                }

                string id = TryString(obj, "id") ?? Guid.NewGuid().ToString("N");
                double created = TryDouble(TryProp(obj, "time"), "created");
                string? modelLabel = TryString(TryProp(obj, "model"), "id");
                var textSb = new StringBuilder();
                var reasoningSb = new StringBuilder();

                if (msgType.Equals("user", StringComparison.OrdinalIgnoreCase))
                {
                    string? topText = TryString(obj, "text");
                    if (!string.IsNullOrWhiteSpace(topText))
                    {
                        textSb.Append(topText);
                    }
                }

                if (TryProp(obj, "content") is JsonArray contentArr)
                {
                    AppendContentParts(contentArr, textSb, reasoningSb);
                }
                else if (TryProp(obj, "parts") is JsonArray partsArr)
                {
                    AppendContentParts(partsArr, textSb, reasoningSb);
                }

                if (textSb.Length == 0 && reasoningSb.Length == 0) continue;
                results.Add(new ChatMessage(id, msgType.ToLowerInvariant(), textSb.ToString().Trim(), reasoningSb.ToString().Trim(), created, false, modelLabel));
                continue;
            }

            var info = TryProp(obj, "info") as JsonObject ?? obj;
            string legacyId = TryString(info, "id") ?? Guid.NewGuid().ToString("N");
            string legacyRole = TryString(info, "role") ?? "assistant";
            double legacyCreated = TryDouble(TryProp(info, "time"), "created");
            var legacyText = new StringBuilder();
            var legacyReasoning = new StringBuilder();
            if (TryProp(obj, "parts") is JsonArray legacyParts)
            {
                AppendContentParts(legacyParts, legacyText, legacyReasoning);
            }
            if (legacyText.Length == 0 && legacyReasoning.Length == 0) continue;
            results.Add(new ChatMessage(legacyId, legacyRole, legacyText.ToString().Trim(), legacyReasoning.ToString().Trim(), legacyCreated));
        }

        results.Sort(static (a, b) => a.CreatedAt.CompareTo(b.CreatedAt));
        return results;
    }

    private static void AppendContentParts(JsonArray parts, StringBuilder textSb, StringBuilder reasoningSb)
    {
        foreach (var p in parts)
        {
            if (p is not JsonObject pObj) continue;
            string pType = TryString(pObj, "type") ?? string.Empty;
            string pText = TryString(pObj, "text") ?? string.Empty;

            if (pType.Equals("reasoning", StringComparison.OrdinalIgnoreCase) ||
                pType.Equals("thinking", StringComparison.OrdinalIgnoreCase))
            {
                if (!string.IsNullOrEmpty(pText))
                {
                    if (reasoningSb.Length > 0) reasoningSb.AppendLine();
                    reasoningSb.Append(pText);
                }
            }
            else if (pType.Equals("text", StringComparison.OrdinalIgnoreCase))
            {
                if (!string.IsNullOrEmpty(pText))
                {
                    if (textSb.Length > 0) textSb.AppendLine();
                    textSb.Append(pText);
                }
            }
            else if (pType.Equals("tool-call", StringComparison.OrdinalIgnoreCase) ||
                     pType.Equals("tool_use", StringComparison.OrdinalIgnoreCase))
            {
                string toolName = TryString(pObj, "toolName") ?? TryString(pObj, "name") ?? "tool";
                if (textSb.Length > 0) textSb.AppendLine();
                textSb.Append($"[Tool: {toolName}]");
            }
        }
    }

    // ── MCP & Skills ──────────────────────────────────────────────────────────

    public async Task<List<McpServerInfo>> ListMcpServersAsync(string? directory = null, CancellationToken ct = default)
    {
        using var req = CreateRequest(HttpMethod.Get, WithDirectoryQuery("/api/mcp", directory));
        var root = await SendJsonAsync(req, ct).ConfigureAwait(false);
        var dataNode = TryProp(root, "data") ?? root;

        var list = new List<McpServerInfo>();
        if (dataNode is JsonArray arr)
        {
            foreach (var item in arr)
            {
                if (item is not JsonObject obj) continue;
                string name = TryString(obj, "name") ?? TryString(obj, "id") ?? "unknown";
                string? title = TryString(obj, "title") ?? name;
                var statusNode = TryProp(obj, "status");
                string status = statusNode is JsonValue sv && sv.TryGetValue<string>(out var sStr)
                    ? sStr
                    : TryString(statusNode, "status") ?? "unknown";
                string? err = TryString(statusNode, "error") ?? TryString(obj, "error");
                list.Add(new McpServerInfo(name, title, new McpStatus(status, err)));
            }
            return list;
        }

        if (dataNode is JsonObject dataObj)
        {
            foreach (var kv in dataObj)
            {
                if (kv.Value is not JsonObject valObj) continue;
                string status = TryString(valObj, "status") ?? "unknown";
                string? err = TryString(valObj, "error");
                list.Add(new McpServerInfo(kv.Key, kv.Key, new McpStatus(status, err)));
            }
        }
        return list;
    }

    public async Task ConnectMcpAsync(string name, string? directory = null, CancellationToken ct = default)
    {
        using var req = CreateRequest(HttpMethod.Post, WithDirectoryQuery($"/api/mcp/{Uri.EscapeDataString(name)}/connect", directory), "{}");
        await SendJsonAsync(req, ct).ConfigureAwait(false);
    }

    public async Task DisconnectMcpAsync(string name, string? directory = null, CancellationToken ct = default)
    {
        using var req = CreateRequest(HttpMethod.Post, WithDirectoryQuery($"/api/mcp/{Uri.EscapeDataString(name)}/disconnect", directory), "{}");
        await SendJsonAsync(req, ct).ConfigureAwait(false);
    }

    public async Task<List<SkillInfo>> ListSkillsAsync(string? directory = null, CancellationToken ct = default)
    {
        using var req = CreateRequest(HttpMethod.Get, WithDirectoryQuery("/api/skill", directory));
        var root = await SendJsonAsync(req, ct).ConfigureAwait(false);
        var arr = (TryProp(root, "data") as JsonArray) ?? (root as JsonArray);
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
