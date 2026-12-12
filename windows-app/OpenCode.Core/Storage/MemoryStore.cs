using System.Text.Json;
using OpenCode.Core.Models;

namespace OpenCode.Core.Storage;

public sealed class MemoryStore
{
    private readonly object _gate = new();
    private readonly string _filePath;
    private Dictionary<string, MemoryEntry> _entries;

    public MemoryStore(string? customFilePath = null)
    {
        if (!string.IsNullOrWhiteSpace(customFilePath))
        {
            _filePath = customFilePath;
        }
        else
        {
            string dir = Path.Combine(
                Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),
                "OpenCodeDesktop");
            Directory.CreateDirectory(dir);
            _filePath = Path.Combine(dir, "memories.json");
        }

        _entries = LoadInternal();
    }

    public List<MemoryEntry> ListAll()
    {
        lock (_gate) return _entries.Values.OrderByDescending(e => e.UpdatedAtUtc, StringComparer.Ordinal).ToList();
    }

    public MemoryEntry? Get(string key)
    {
        lock (_gate) return _entries.TryGetValue(key, out var e) ? e : null;
    }

    public MemoryEntry Save(string key, string content)
    {
        lock (_gate)
        {
            var entry = new MemoryEntry(key.Trim(), content, DateTime.UtcNow.ToString("O"));
            _entries[entry.Key] = entry;
            SaveInternal();
            return entry;
        }
    }

    public bool Delete(string key)
    {
        lock (_gate)
        {
            if (!_entries.Remove(key)) return false;
            SaveInternal();
            return true;
        }
    }

    public List<MemoryEntry> Search(string query)
    {
        if (string.IsNullOrWhiteSpace(query)) return ListAll();
        lock (_gate)
        {
            return _entries.Values
                .Where(e =>
                    e.Key.Contains(query, StringComparison.OrdinalIgnoreCase) ||
                    e.Content.Contains(query, StringComparison.OrdinalIgnoreCase))
                .ToList();
        }
    }

    private Dictionary<string, MemoryEntry> LoadInternal()
    {
        try
        {
            if (!File.Exists(_filePath)) return new(StringComparer.OrdinalIgnoreCase);
            string json = File.ReadAllText(_filePath);
            var list = JsonSerializer.Deserialize(json, OpenCodeJsonContext.Default.ListMemoryEntry);
            return list is null
                ? new(StringComparer.OrdinalIgnoreCase)
                : list.ToDictionary(e => e.Key, StringComparer.OrdinalIgnoreCase);
        }
        catch
        {
            return new(StringComparer.OrdinalIgnoreCase);
        }
    }

    private void SaveInternal()
    {
        try
        {
            string? dir = Path.GetDirectoryName(_filePath);
            if (!string.IsNullOrEmpty(dir)) Directory.CreateDirectory(dir);
            string tmp = _filePath + ".tmp";
            string json = JsonSerializer.Serialize(_entries.Values.ToList(), OpenCodeJsonContext.Default.ListMemoryEntry);
            File.WriteAllText(tmp, json);
            File.Move(tmp, _filePath, overwrite: true);
        }
        catch
        {
        }
    }
}
