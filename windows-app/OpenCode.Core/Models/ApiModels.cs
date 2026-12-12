using System.Text.Json.Serialization;

namespace OpenCode.Core.Models;

public sealed record ServerInfo(
    [property: JsonPropertyName("version")] string Version = "",
    [property: JsonPropertyName("pid")] long Pid = 0,
    [property: JsonPropertyName("hostname")] string? Hostname = null,
    [property: JsonPropertyName("urls")] List<string>? Urls = null);

public sealed record ModelRef(
    [property: JsonPropertyName("id")] string Id,
    [property: JsonPropertyName("providerID")] string ProviderId,
    [property: JsonPropertyName("variant")] string? Variant = null);

public sealed record SessionTime(
    [property: JsonPropertyName("created")] double Created = 0,
    [property: JsonPropertyName("updated")] double Updated = 0,
    [property: JsonPropertyName("archived")] double? Archived = null);

public sealed record SessionLocation(
    [property: JsonPropertyName("directory")] string? Directory = null);

public sealed record SessionInfo(
    [property: JsonPropertyName("id")] string Id,
    [property: JsonPropertyName("parentID")] string? ParentId = null,
    [property: JsonPropertyName("projectID")] string? ProjectId = null,
    [property: JsonPropertyName("agent")] string? Agent = null,
    [property: JsonPropertyName("model")] ModelRef? Model = null,
    [property: JsonPropertyName("title")] string? Title = null,
    [property: JsonPropertyName("location")] SessionLocation? Location = null,
    [property: JsonPropertyName("time")] SessionTime? Time = null);

public sealed record AgentInfo(
    [property: JsonPropertyName("id")] string Id,
    [property: JsonPropertyName("name")] string Name,
    [property: JsonPropertyName("description")] string? Description = null,
    [property: JsonPropertyName("mode")] string Mode = "primary",
    [property: JsonPropertyName("hidden")] bool Hidden = false,
    [property: JsonPropertyName("model")] ModelRef? Model = null);

public sealed record ModelInfo(
    [property: JsonPropertyName("id")] string Id,
    [property: JsonPropertyName("providerID")] string ProviderId,
    [property: JsonPropertyName("name")] string Name = "",
    [property: JsonPropertyName("family")] string? Family = null,
    [property: JsonPropertyName("enabled")] bool Enabled = true,
    [property: JsonPropertyName("contextLimit")] int ContextLimit = 0,
    [property: JsonPropertyName("modelID")] string? ModelId = null,
    [property: JsonPropertyName("variants")] List<string>? Variants = null)
{
    public string EffectiveModelId => !string.IsNullOrWhiteSpace(ModelId) ? ModelId : Id;
    public string DisplayLabel => string.IsNullOrWhiteSpace(Name) ? EffectiveModelId : Name;
}

public sealed record PromptAttachment(
    string Uri,
    string Name);

public sealed record McpStatus(
    [property: JsonPropertyName("status")] string Status = "unknown",
    [property: JsonPropertyName("error")] string? Error = null);

public sealed record McpServerInfo(
    [property: JsonPropertyName("name")] string Name,
    [property: JsonPropertyName("title")] string? Title = null,
    [property: JsonPropertyName("status")] McpStatus? Status = null);

public sealed record SkillInfo(
    [property: JsonPropertyName("id")] string Id,
    [property: JsonPropertyName("name")] string Name,
    [property: JsonPropertyName("description")] string? Description = null,
    [property: JsonPropertyName("path")] string Path = "");

public sealed record CommandInfo(
    [property: JsonPropertyName("name")] string Name,
    [property: JsonPropertyName("description")] string? Description = null,
    [property: JsonPropertyName("isBuiltIn")] bool IsBuiltIn = false);

public sealed record ChatMessage(
    string Id,
    string Role,
    string Text,
    string Reasoning,
    double CreatedAt,
    bool IsStreaming = false,
    string? ModelLabel = null);

public sealed record SystemInfoSnapshot(
    [property: JsonPropertyName("osVersion")] string OsVersion,
    [property: JsonPropertyName("architecture")] string Architecture,
    [property: JsonPropertyName("cpuCores")] int CpuCores,
    [property: JsonPropertyName("totalRamMb")] ulong TotalRamMb,
    [property: JsonPropertyName("availableRamMb")] ulong AvailableRamMb,
    [property: JsonPropertyName("memoryLoadPercent")] uint MemoryLoadPercent,
    [property: JsonPropertyName("batteryPercent")] int? BatteryPercent,
    [property: JsonPropertyName("onAcPower")] bool OnAcPower,
    [property: JsonPropertyName("machineName")] string MachineName);

public sealed record WindowSummary(
    [property: JsonPropertyName("hwnd")] long Hwnd,
    [property: JsonPropertyName("pid")] uint Pid,
    [property: JsonPropertyName("title")] string Title);

public sealed record MemoryEntry(
    [property: JsonPropertyName("key")] string Key,
    [property: JsonPropertyName("content")] string Content,
    [property: JsonPropertyName("updatedAtUtc")] string UpdatedAtUtc);

public sealed record AppSettingsData(
    [property: JsonPropertyName("serverUrl")] string ServerUrl = "http://127.0.0.1:4096",
    [property: JsonPropertyName("serverPassword")] string ServerPassword = "",
    [property: JsonPropertyName("autoStartLocalEngine")] bool AutoStartLocalEngine = true,
    [property: JsonPropertyName("workingDirectory")] string WorkingDirectory = "",
    [property: JsonPropertyName("colorTheme")] string ColorTheme = "claude",
    [property: JsonPropertyName("permissionPolicies")] Dictionary<string, string>? PermissionPolicies = null,
    [property: JsonPropertyName("sessionDrafts")] Dictionary<string, string>? SessionDrafts = null);

public sealed record BridgeErrorResponse(
    [property: JsonPropertyName("error")] string Error,
    [property: JsonPropertyName("code")] int Code);

public sealed record BridgeOkResponse(
    [property: JsonPropertyName("ok")] bool Ok,
    [property: JsonPropertyName("message")] string Message = "");
