using System.Text.Json;
using System.Text.Json.Serialization;

namespace OpenCode.Core.Models;

[JsonSourceGenerationOptions(
    PropertyNameCaseInsensitive = true,
    DefaultIgnoreCondition = JsonIgnoreCondition.WhenWritingNull,
    WriteIndented = false)]
[JsonSerializable(typeof(ServerInfo))]
[JsonSerializable(typeof(ModelRef))]
[JsonSerializable(typeof(SessionInfo))]
[JsonSerializable(typeof(List<SessionInfo>))]
[JsonSerializable(typeof(AgentInfo))]
[JsonSerializable(typeof(List<AgentInfo>))]
[JsonSerializable(typeof(ModelInfo))]
[JsonSerializable(typeof(List<ModelInfo>))]
[JsonSerializable(typeof(McpServerInfo))]
[JsonSerializable(typeof(List<McpServerInfo>))]
[JsonSerializable(typeof(SkillInfo))]
[JsonSerializable(typeof(List<SkillInfo>))]
[JsonSerializable(typeof(CommandInfo))]
[JsonSerializable(typeof(List<CommandInfo>))]
[JsonSerializable(typeof(SystemInfoSnapshot))]
[JsonSerializable(typeof(WindowSummary))]
[JsonSerializable(typeof(List<WindowSummary>))]
[JsonSerializable(typeof(MemoryEntry))]
[JsonSerializable(typeof(List<MemoryEntry>))]
[JsonSerializable(typeof(AppSettingsData))]
[JsonSerializable(typeof(BridgeErrorResponse))]
[JsonSerializable(typeof(BridgeOkResponse))]
[JsonSerializable(typeof(Dictionary<string, string>))]
public sealed partial class OpenCodeJsonContext : JsonSerializerContext
{
    public static readonly JsonSerializerOptions IndentedOptions = new(Default.Options)
    {
        WriteIndented = true,
        TypeInfoResolver = Default,
    };
}
