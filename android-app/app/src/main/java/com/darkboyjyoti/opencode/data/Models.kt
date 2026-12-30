package com.darkboyjyoti.opencode.data

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

@Serializable
data class ServerInfo(
    val version: String = "",
    val pid: Long = 0,
    val hostname: String? = null,
    val urls: List<String> = emptyList(),
)

@Immutable
@Serializable
data class ModelRef(
    val id: String,
    val providerID: String,
    val variant: String? = null,
)

@Immutable
@Serializable
data class SessionTime(
    val created: Double = 0.0,
    val updated: Double = 0.0,
    val archived: Double? = null,
)

@Serializable
data class SessionLocation(
    val directory: String? = null,
)

@Immutable
@Serializable
data class SessionFork(
    val sessionID: String? = null,
)

@Immutable
@Serializable
data class SessionRevert(
    val messageID: String,
    val partID: String? = null,
    val snapshot: String? = null,
)

@Immutable
@Serializable
data class SessionInfo(
    val id: String,
    val parentID: String? = null,
    val fork: SessionFork? = null,
    val revert: SessionRevert? = null,
    val projectID: String? = null,
    val agent: String? = null,
    val model: ModelRef? = null,
    val title: String? = null,
    val subpath: String? = null,
    val location: SessionLocation? = null,
    val outcome: String? = null,
    val time: SessionTime = SessionTime(),
)

@Immutable
@Serializable
data class AgentInfo(
    val id: String,
    val name: String,
    val description: String? = null,
    val mode: String = "primary",
    val hidden: Boolean = false,
    val model: ModelRef? = null,
)

@Serializable
data class ModelInfo(
    val id: String,
    val modelID: String? = null,
    val providerID: String,
    val name: String = "",
    val family: String? = null,
    val status: String? = null,
    val enabled: Boolean = true,
    val variants: List<String> = emptyList(),
    val contextLimit: Int = 0,
)

@Immutable
@Serializable
data class ProviderInfo(
    val id: String,
    val name: String,
    val activation: String = "auto",
)

@Immutable
@Serializable
data class McpStatus(
    val status: String,
    val error: String? = null,
)

@Immutable
@Serializable
data class McpServerInfo(
    val name: String,
    val title: String? = null,
    val status: McpStatus = McpStatus("unknown"),
    val integrationID: String? = null,
)

@Immutable
data class McpResourceInfo(
    val server: String,
    val name: String,
    val uri: String,
    val description: String? = null,
    val mimeType: String? = null,
    val isTemplate: Boolean = false,
)

@Immutable
@Serializable
data class CommandInfo(
    val name: String,
    val description: String? = null,
    val isBuiltIn: Boolean = false,
)

@Immutable
@Serializable
data class SkillInfo(
    val id: String,
    val name: String,
    val description: String? = null,
    val autoinvoke: Boolean? = null,
    val path: String = "",
    val content: String = "",
)

@Serializable
data class PermissionRequest(
    val id: String,
    val sessionID: String,
    val action: String,
    val resources: List<String> = emptyList(),
    val save: List<String> = emptyList(),
    val message: String? = null,
    val metadata: JsonObject? = null,
)

@Immutable
@Serializable
data class FileDiffInfo(
    val file: String = "",
    val filePath: String = "",
    val path: String = "",
    val status: String? = null,
    val type: String? = null,
    val before: String? = null,
    val after: String? = null,
    val patch: String? = null,
    val additions: Int = 0,
    val deletions: Int = 0,
) {
    val displayPath: String
        get() = file.ifBlank { filePath }.ifBlank { path }.ifBlank { "unknown" }

    val normalizedStatus: String
        get() = when ((status ?: type)?.lowercase()) {
            "added", "add", "create", "created" -> "added"
            "deleted", "delete", "remove", "removed" -> "deleted"
            else -> "modified"
        }
}

@Immutable
@Serializable
data class ProjectInfo(
    val id: String,
    val name: String? = null,
    val worktree: String? = null,
    val canonical: String? = null,
)

@Immutable
sealed class ChatPart {
    @Immutable
    data class Text(val text: String) : ChatPart()

    @Immutable
    data class Reasoning(val text: String) : ChatPart()

    @Immutable
    data class ToolInputField(
        val key: String,
        val value: String,
    )

    @Immutable
    data class ToolCall(
        val id: String,
        val name: String,
        val status: String, // streaming | running | completed | error
        val inputSummary: String = "",
        val outputSummary: String = "",
        val error: String? = null,
        val fileDiffs: List<FileDiffInfo> = emptyList(),
        val inputFields: List<ToolInputField> = emptyList(),
        val durationMs: Long? = null,
        val childSessionId: String? = null,
        val shellId: String? = null,
        val backgroundShell: BackgroundShell? = null,
        val startedMs: Long = 0L,
    ) : ChatPart()
}

data class ChatMessage(
    val id: String,
    val type: String, // user | assistant | shell | skill | compaction | system | error | warning
    val createdMs: Long = 0L,
    val completedMs: Long = 0L,
    val firstTokenMs: Long = 0L,
    val text: String = "",
    val agent: String? = null,
    val modelId: String? = null,
    val parts: List<ChatPart> = emptyList(),
    val attachments: List<PromptAttachment> = emptyList(),
    val errorText: String? = null,
    val warningText: String? = null,
    val isInjectedInstruction: Boolean = false,
    val shellCommand: String? = null,
    val shellOutput: String? = null,
    val shellStatus: String? = null,
    val shellId: String? = null,
    val shellExit: Int? = null,
    val isBackgroundShell: Boolean = false,
    val backgroundShell: BackgroundShell? = null,
    val skillName: String? = null,
    val isStreaming: Boolean = false,
    val inputTokens: Int = 0,
    val outputTokens: Int = 0,
    val reasoningTokens: Int = 0,
    val cacheReadTokens: Int = 0,
    val cacheWriteTokens: Int = 0,
    val costUsd: Double = 0.0,
) {
    val totalTokens: Int
        get() = inputTokens + outputTokens + reasoningTokens + cacheReadTokens + cacheWriteTokens

    val durationSec: Double?
        get() = if (completedMs > createdMs && createdMs > 0L) (completedMs - createdMs) / 1000.0 else null

    val tokensPerSec: Double?
        get() {
            val out = outputTokens + reasoningTokens
            if (out <= 0 || completedMs <= 0L) return null
            val start = if (firstTokenMs in createdMs until completedMs) firstTokenMs else createdMs
            val sec = (completedMs - start) / 1000.0
            return if (sec > 0.05) out / sec else null
        }
}

data class ServerEvent(
    val type: String,
    val data: JsonObject,
    val raw: JsonElement? = null,
)

@Immutable
@Serializable
data class PromptAttachment(
    val id: String,
    val uri: String, // data:image/...;base64,... or file:///...
    val name: String,
    val kind: String, // image | url | file
    val blobKey: String? = null,
    val localMime: String? = null,
)

@Serializable
data class PromptDraft(
    val text: String = "",
    val attachments: List<PromptAttachment> = emptyList(),
)

@Immutable
@Serializable
data class IntegrationMethodInfo(
    val id: String = "",
    val type: String = "key", // oauth | key | command | external | env
    val label: String = "",
)

@Serializable
data class IntegrationInfo(
    val id: String,
    val name: String,
    val connected: Boolean = false,
    val methods: List<IntegrationMethodInfo> = emptyList(),
)

@Immutable
data class OAuthAttemptState(
    val integrationId: String,
    val integrationName: String,
    val attemptId: String,
    val url: String,
    val instructions: String,
    val mode: String, // auto | code
    val paste: Boolean = false,
    val status: String = "pending", // pending | complete | failed
    val error: String? = null,
)

@Immutable
@Serializable
data class SavedPermissionInfo(
    val id: String,
    val projectID: String = "",
    val action: String = "",
    val resource: String = "",
)

@Immutable
@Serializable
data class FsEntry(
    val name: String = "",
    val path: String = "",
    val type: String = "file",
)

@Immutable
data class FormOption(
    val value: String,
    val label: String,
    val description: String? = null,
)

@Immutable
data class FormWhen(
    val key: String,
    val op: String, // "eq" | "neq"
    val value: String,
)

data class FormField(
    val key: String,
    val type: String, // string | multiselect | boolean | number | integer | external
    val title: String? = null,
    val description: String? = null,
    val required: Boolean = false,
    val hidden: Boolean = false,
    val placeholder: String? = null,
    val defaultString: String? = null,
    val defaultBool: Boolean? = null,
    val defaultList: List<String> = emptyList(),
    val options: List<FormOption> = emptyList(),
    val custom: Boolean = false,
    val minItems: Int? = null,
    val maxItems: Int? = null,
    val url: String? = null,
    val whenConditions: List<FormWhen> = emptyList(),
)

data class PendingForm(
    val id: String,
    val sessionID: String,
    val title: String,
    val fields: List<FormField> = emptyList(),
)

@Immutable
data class PtyInfo(
    val id: String,
    val title: String = "shell",
    val command: String = "",
    val cwd: String = "",
    val status: String = "running",
    val pid: Int = 0,
)
