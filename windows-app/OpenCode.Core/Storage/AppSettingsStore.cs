using System.Text.Json;
using OpenCode.Core.Models;

namespace OpenCode.Core.Storage;

/// <summary>
/// Atomic JSON settings & strictly session-isolated prompt draft store.
/// Prevents cross-session draft bleed and guarantees crash-safe atomic writes.
/// </summary>
public sealed class AppSettingsStore
{
    public const string NewChatDraftKey = "__new_chat__";
    private const int MaxStoredDrafts = 60;

    private readonly object _gate = new();
    private readonly string _filePath;
    private AppSettingsData _current;

    public AppSettingsStore(string? customFilePath = null)
    {
        if (!string.IsNullOrWhiteSpace(customFilePath))
        {
            _filePath = customFilePath;
        }
        else
        {
            string appData = Path.Combine(
                Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),
                "OpenCodeDesktop");
            Directory.CreateDirectory(appData);
            _filePath = Path.Combine(appData, "settings.json");
        }

        _current = LoadInternal();
    }

    public AppSettingsData Current
    {
        get
        {
            lock (_gate) return _current;
        }
    }

    public void Update(Func<AppSettingsData, AppSettingsData> mutator)
    {
        lock (_gate)
        {
            _current = mutator(_current);
            SaveInternal(_current);
        }
    }

    public string GetDraft(string? sessionId)
    {
        string key = NormalizeDraftKey(sessionId);
        lock (_gate)
        {
            var drafts = _current.SessionDrafts;
            return drafts is not null && drafts.TryGetValue(key, out var text) ? text : string.Empty;
        }
    }

    public void SetDraft(string? sessionId, string text)
    {
        string key = NormalizeDraftKey(sessionId);
        lock (_gate)
        {
            var next = _current.SessionDrafts is not null
                ? new Dictionary<string, string>(_current.SessionDrafts, StringComparer.Ordinal)
                : new Dictionary<string, string>(StringComparer.Ordinal);

            if (string.IsNullOrEmpty(text))
            {
                if (!next.Remove(key)) return;
            }
            else
            {
                if (next.TryGetValue(key, out var existing) && string.Equals(existing, text, StringComparison.Ordinal))
                {
                    return;
                }
                next[key] = text;
                if (next.Count > MaxStoredDrafts)
                {
                    var oldestKey = next.Keys.FirstOrDefault(k => k != key && k != NewChatDraftKey);
                    if (oldestKey is not null) next.Remove(oldestKey);
                }
            }

            _current = _current with { SessionDrafts = next };
            SaveInternal(_current);
        }
    }

    public void MigrateDraft(string fromKey, string toSessionId)
    {
        if (string.IsNullOrWhiteSpace(toSessionId) || string.Equals(fromKey, toSessionId, StringComparison.Ordinal))
        {
            return;
        }

        lock (_gate)
        {
            var drafts = _current.SessionDrafts;
            if (drafts is null || !drafts.TryGetValue(fromKey, out var text) || string.IsNullOrEmpty(text))
            {
                return;
            }

            var next = new Dictionary<string, string>(drafts, StringComparer.Ordinal);
            next.Remove(fromKey);
            if (!next.ContainsKey(toSessionId))
            {
                next[toSessionId] = text;
            }

            _current = _current with { SessionDrafts = next };
            SaveInternal(_current);
        }
    }

    public static string NormalizeDraftKey(string? sessionId) =>
        string.IsNullOrWhiteSpace(sessionId) ? NewChatDraftKey : sessionId.Trim();

    private AppSettingsData LoadInternal()
    {
        try
        {
            if (!File.Exists(_filePath)) return new AppSettingsData();
            string json = File.ReadAllText(_filePath);
            return JsonSerializer.Deserialize(json, OpenCodeJsonContext.Default.AppSettingsData)
                ?? new AppSettingsData();
        }
        catch
        {
            return new AppSettingsData();
        }
    }

    private void SaveInternal(AppSettingsData data)
    {
        try
        {
            string? dir = Path.GetDirectoryName(_filePath);
            if (!string.IsNullOrEmpty(dir)) Directory.CreateDirectory(dir);
            string tmp = _filePath + ".tmp";
            string json = JsonSerializer.Serialize(data, OpenCodeJsonContext.Default.AppSettingsData);
            File.WriteAllText(tmp, json);
            File.Move(tmp, _filePath, overwrite: true);
        }
        catch
        {
            // Non-fatal persistence error; keep in-memory state consistent
        }
    }
}
