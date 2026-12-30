package com.darkboyjyoti.opencode.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.Credentials
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.sse.EventSource
import okhttp3.sse.EventSourceListener
import okhttp3.sse.EventSources
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

internal fun isInjectedInstructionMessage(type: String?, metadata: JsonObject?, text: String): Boolean {
    if (type != "synthetic") return false
    return metadata?.get("instruction") != null ||
        text.trimStart().startsWith("Instructions from:", ignoreCase = true)
}

class OpenCodeApi(
    @Volatile var baseUrl: String = "http://127.0.0.1:4096",
    @Volatile var password: String = "",
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val sseClient = client.newBuilder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.SECONDS)
        .pingInterval(25, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val streamClient = client.newBuilder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    fun isLocalServer(): Boolean {
        val host = baseUrl.trim().toHttpUrlOrNull()?.host?.lowercase() ?: return false
        return host == "127.0.0.1" || host == "localhost" || host == "::1" || host == "0.0.0.0"
    }

    suspend fun streamDownloadToFile(
        url: String,
        destFile: File,
        expectedBytes: Long = -1L,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit = { _, _ -> },
    ): Long = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(url).get().build()
        val call = streamClient.newCall(req)
        try {
            call.execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IOException("Stream HTTP ${resp.code}")
                }
                val body = resp.body ?: throw IOException("Empty stream body")
                val total = body.contentLength().takeIf { it > 0L } ?: expectedBytes
                var downloaded = 0L
                var lastReportMs = 0L
                val buf = ByteArray(65536)
                body.byteStream().use { input ->
                    FileOutputStream(destFile).use { output ->
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val n = input.read(buf)
                            if (n < 0) break
                            if (n > 0) {
                                output.write(buf, 0, n)
                                downloaded += n
                                val now = System.currentTimeMillis()
                                if (now - lastReportMs >= 120L) {
                                    lastReportMs = now
                                    onProgress(downloaded, total)
                                }
                            }
                        }
                        output.flush()
                    }
                }
                onProgress(downloaded, total)
                downloaded
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            call.cancel()
            throw e
        }
    }

    private fun buildRequest(
        path: String,
        query: Map<String, String> = emptyMap(),
    ): Request.Builder {
        val cleanBase = baseUrl.trim().trimEnd('/')
        val full = "$cleanBase$path"
        val urlBuilder = full.toHttpUrlOrNull()?.newBuilder()
            ?: throw IOException("Invalid server URL: $full")
        query.forEach { (k, v) -> urlBuilder.addQueryParameter(k, v) }
        val builder = Request.Builder()
            .url(urlBuilder.build())
            .header("Accept", "application/json")
        if (password.isNotBlank()) {
            builder.header("Authorization", Credentials.basic("opencode", password))
        }
        return builder
    }

    private suspend fun executeJson(request: Request): JsonElement? = withContext(Dispatchers.IO) {
        fun runOnce(req: Request): Pair<Int, String> =
            client.newCall(req).execute().use { resp -> resp.code to resp.body?.string().orEmpty() }

        var (code, bodyStr) = runOnce(request)
        // If connected to a remote/PC server or an old session whose folder was deleted,
        // automatically retry without location[directory] so the server uses its own valid default location!
        val lowerErr = bodyStr.lowercase()
        val isLocationErr = code == 404 || code == 400 ||
            (code >= 500 && (lowerErr.contains("location") || lowerErr.contains("directory") || lowerErr.contains("not found") || lowerErr.contains("no such file")))
        if (isLocationErr && request.url.queryParameter("location[directory]") != null) {
            val cleanUrl = request.url.newBuilder()
                .removeAllQueryParameters("location[directory]")
                .build()
            val retryReq = request.newBuilder().url(cleanUrl).build()
            val retry = runOnce(retryReq)
            code = retry.first
            bodyStr = retry.second
        }
        if (code !in 200..299) {
            val msg = runCatching {
                json.parseToJsonElement(bodyStr).jsonObject["message"]?.jsonPrimitive?.contentOrNull
            }.getOrNull()
            throw IOException("HTTP $code: ${msg ?: bodyStr.take(200)}")
        }
        if (code == 204 || bodyStr.isBlank()) return@withContext null
        json.parseToJsonElement(bodyStr)
    }

    private fun locQuery(directory: String?): Map<String, String> {
        return if (!directory.isNullOrBlank()) mapOf("location[directory]" to directory) else emptyMap()
    }

    // ── Server ───────────────────────────────────────────────────────────────

    sealed interface ProbeResult {
        data class Ok(val info: ServerInfo) : ProbeResult
        data class Unauthorized(val message: String) : ProbeResult
        data class Error(val message: String) : ProbeResult
    }

    suspend fun probeServer(
        url: String = baseUrl,
        pass: String = password,
        timeoutSec: Long = 5L,
    ): ProbeResult = withContext(Dispatchers.IO) {
        val cleanUrl = normalizeServerUrl(url)
        val probeClient = client.newBuilder()
            .connectTimeout(timeoutSec, TimeUnit.SECONDS)
            .readTimeout(timeoutSec, TimeUnit.SECONDS)
            .build()
        val reqBuilder = Request.Builder()
            .url("$cleanUrl/api/info")
            .header("Accept", "application/json")
            .get()
        if (pass.isNotBlank()) {
            reqBuilder.header("Authorization", okhttp3.Credentials.basic("opencode", pass))
        }
        try {
            probeClient.newCall(reqBuilder.build()).execute().use { resp ->
                val code = resp.code
                val bodyStr = resp.body?.string().orEmpty()
                if (code == 401 || code == 403) {
                    val msg = runCatching {
                        json.parseToJsonElement(bodyStr).jsonObject["message"]?.jsonPrimitive?.contentOrNull
                    }.getOrNull() ?: "Authentication required"
                    return@withContext ProbeResult.Unauthorized("HTTP $code: $msg")
                }
                if (code !in 200..299) {
                    val msg = runCatching {
                        json.parseToJsonElement(bodyStr).jsonObject["message"]?.jsonPrimitive?.contentOrNull
                    }.getOrNull()
                    return@withContext ProbeResult.Error("HTTP $code: ${msg ?: bodyStr.take(180).ifBlank { resp.message }}")
                }
                val el = json.parseToJsonElement(bodyStr)
                val info = json.decodeFromJsonElement<ServerInfo>(el)
                ProbeResult.Ok(info)
            }
        } catch (e: Exception) {
            ProbeResult.Error(e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName)
        }
    }

    suspend fun getServerInfo(): ServerInfo {
        val el = executeJson(buildRequest("/api/info").get().build())
            ?: throw IOException("Empty /api/info response")
        return json.decodeFromJsonElement(el)
    }

    suspend fun reloadServer(): Unit {
        executeJson(
            buildRequest("/api/location/reload")
                .post("{}".toRequestBody(jsonMediaType))
                .build()
        )
    }

    // ── Sessions ─────────────────────────────────────────────────────────────

    suspend fun listSessions(limit: Int = 200, search: String? = null): List<SessionInfo> {
        val q = mutableMapOf("limit" to limit.toString(), "order" to "desc", "archived" to "false")
        if (!search.isNullOrBlank()) q["search"] = search
        val el = executeJson(buildRequest("/api/session", q).get().build()) ?: return emptyList()
        val arr = el.jsonObject["data"]?.jsonArray ?: return emptyList()
        return arr.mapNotNull { runCatching { json.decodeFromJsonElement<SessionInfo>(it) }.getOrNull() }
    }

    suspend fun getActiveSessionIds(): Set<String> {
        val el = executeJson(buildRequest("/api/session/active").get().build()) ?: return emptySet()
        val data = el.jsonObject["data"]?.jsonObject ?: return emptySet()
        return data.keys
    }

    suspend fun createSession(
        title: String? = null,
        directory: String? = null,
        agent: String? = null,
        model: ModelRef? = null,
    ): SessionInfo {
        val payload = buildJsonObject {
            if (!title.isNullOrBlank()) put("title", title)
            if (!agent.isNullOrBlank()) put("agent", agent)
            if (model != null) {
                put("model", buildJsonObject {
                    put("id", model.id)
                    put("providerID", model.providerID)
                    model.variant?.let { put("variant", it) }
                })
            }
            if (!directory.isNullOrBlank()) {
                put("location", buildJsonObject { put("directory", directory) })
            }
        }
        val el = executeJson(
            buildRequest("/api/session")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
        ) ?: throw IOException("Empty create session response")
        val data = el.jsonObject["data"] ?: el
        return json.decodeFromJsonElement(data)
    }

    suspend fun renameSession(sessionId: String, title: String) {
        val payload = buildJsonObject { put("title", title) }
        executeJson(
            buildRequest("/api/session/$sessionId")
                .patch(payload.toString().toRequestBody(jsonMediaType))
                .build()
        )
    }

    suspend fun deleteSession(sessionId: String) {
        executeJson(buildRequest("/api/session/$sessionId").delete().build())
    }

    suspend fun forkSession(sessionId: String): SessionInfo {
        val el = executeJson(
            buildRequest("/api/session/$sessionId/fork")
                .post("{}".toRequestBody(jsonMediaType))
                .build()
        ) ?: throw IOException("Empty fork response")
        return json.decodeFromJsonElement(el.jsonObject["data"] ?: el)
    }

    suspend fun switchAgent(sessionId: String, agentId: String) {
        val payload = buildJsonObject { put("agent", agentId) }
        executeJson(
            buildRequest("/api/session/$sessionId/agent")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
        )
    }

    suspend fun switchModel(sessionId: String, model: ModelRef) {
        val payload = buildJsonObject {
            put("model", buildJsonObject {
                put("id", model.id)
                put("providerID", model.providerID)
                model.variant?.let { put("variant", it) }
            })
        }
        executeJson(
            buildRequest("/api/session/$sessionId/model")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
        )
    }

    suspend fun sendPrompt(
        sessionId: String,
        text: String,
        files: List<PromptAttachment> = emptyList(),
    ) {
        val payload = buildJsonObject {
            put("text", text)
            if (files.isNotEmpty()) {
                put("files", buildJsonArray {
                    files.forEach { f ->
                        add(buildJsonObject {
                            put("uri", f.uri)
                            if (f.name.isNotBlank()) put("name", f.name)
                        })
                    }
                })
            }
        }
        executeJson(
            buildRequest("/api/session/$sessionId/prompt")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
        )
    }

    suspend fun runCommand(sessionId: String, name: String, text: String) {
        val payload = buildJsonObject {
            put("name", name)
            put("text", text)
        }
        executeJson(
            buildRequest("/api/session/$sessionId/command")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
        )
    }

    suspend fun generateSideQuestion(
        sessionId: String,
        question: String,
        directory: String? = null,
    ): String = withContext(Dispatchers.IO) {
        val cleanQuestion = question.trim()
        val btwPrompt = buildString {
            append("You are answering a quick side question (/btw) using the current session context. ")
            append("Answer directly and concisely in Markdown. ")
            append("Do NOT call tools, run shell commands, or modify files.\n\n")
            append(cleanQuestion)
        }
        val payload = buildJsonObject {
            put("prompt", btwPrompt)
        }
        val genClient = client.newBuilder()
            .readTimeout(120, TimeUnit.SECONDS)
            .build()
        val req = buildRequest("/api/session/$sessionId/generate", locQuery(directory))
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        val (code, bodyStr) = genClient.newCall(req).execute().use { resp ->
            resp.code to resp.body?.string().orEmpty()
        }

        if (code in 200..299) {
            val parsed = runCatching { json.parseToJsonElement(bodyStr) }.getOrNull()
            val obj = parsed as? JsonObject
            val dataObj = obj?.get("data") as? JsonObject
            val text = dataObj?.get("text")?.jsonPrimitive?.contentOrNull
                ?: obj?.get("text")?.jsonPrimitive?.contentOrNull
                ?: dataObj?.get("output")?.jsonPrimitive?.contentOrNull
                ?: obj?.get("output")?.jsonPrimitive?.contentOrNull
                ?: bodyStr
            return@withContext text.trim()
        }

        // Fallback for older OpenCode servers that do not expose /api/session/:id/generate
        if (code == 404 || code == 405 || code == 501) {
            val childPayload = buildJsonObject {
                put("title", "btw: ${cleanQuestion.take(40)}")
                put("parentID", sessionId)
                if (!directory.isNullOrBlank()) {
                    put("location", buildJsonObject { put("directory", directory) })
                }
            }
            val childEl = executeJson(
                buildRequest("/api/session")
                    .post(childPayload.toString().toRequestBody(jsonMediaType))
                    .build()
            ) ?: throw IOException("Failed to create temporary /btw session")
            val childData = childEl.jsonObject["data"] ?: childEl
            val childSession: SessionInfo = json.decodeFromJsonElement(childData)
            try {
                sendPrompt(childSession.id, btwPrompt)
                val deadline = System.currentTimeMillis() + 90_000L
                var idleStreak = 0
                while (System.currentTimeMillis() < deadline) {
                    kotlinx.coroutines.delay(700)
                    val active = runCatching { getActiveSessionIds() }.getOrDefault(emptySet())
                    if (childSession.id !in active) {
                        idleStreak++
                        if (idleStreak >= 2) break
                    } else {
                        idleStreak = 0
                    }
                }
                val msgs = getSessionMessages(childSession.id, limit = 20)
                val reply = msgs.lastOrNull { it.type == "assistant" }
                    ?.parts
                    ?.filterIsInstance<ChatPart.Text>()
                    ?.joinToString("\n\n") { it.text }
                    ?.trim()
                    .orEmpty()
                if (reply.isNotBlank()) return@withContext reply
                throw IOException("No answer returned from side question")
            } finally {
                runCatching { deleteSession(childSession.id) }
            }
        }

        val errMsg = runCatching {
            json.parseToJsonElement(bodyStr).jsonObject["message"]?.jsonPrimitive?.contentOrNull
        }.getOrNull()
        throw IOException("HTTP $code: ${errMsg ?: bodyStr.take(200)}")
    }

    suspend fun runShell(sessionId: String, command: String) {
        val payload = buildJsonObject { put("command", command) }
        executeJson(
            buildRequest("/api/session/$sessionId/shell")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
        )
    }

    suspend fun activateSkill(sessionId: String, skillId: String) {
        val payload = buildJsonObject {
            put("id", skillId)
            put("resume", true)
        }
        executeJson(
            buildRequest("/api/experimental/session/$sessionId/skill")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
        )
    }

    suspend fun compactSession(sessionId: String) {
        executeJson(
            buildRequest("/api/session/$sessionId/compact")
                .post("{}".toRequestBody(jsonMediaType))
                .build()
        )
    }

    suspend fun interruptSession(sessionId: String) {
        executeJson(
            buildRequest("/api/session/$sessionId/interrupt")
                .post("{}".toRequestBody(jsonMediaType))
                .build()
        )
    }

    suspend fun stageRevert(sessionId: String, messageId: String, files: Boolean = true) {
        val payload = buildJsonObject {
            put("messageID", messageId)
            put("files", files)
        }
        executeJson(
            buildRequest("/api/session/$sessionId/revert/stage")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
        )
    }

    suspend fun commitRevert(sessionId: String) {
        executeJson(
            buildRequest("/api/session/$sessionId/revert/commit")
                .post("{}".toRequestBody(jsonMediaType))
                .build()
        )
    }

    suspend fun clearRevert(sessionId: String) {
        executeJson(buildRequest("/api/session/$sessionId/revert").delete().build())
    }

    data class MessagePage(
        val messages: List<ChatMessage>,
        val nextCursor: String?,
    )

    suspend fun getSessionMessagesPage(
        sessionId: String,
        limit: Int = 25,
        cursor: String? = null,
    ): MessagePage {
        // OpenCode V2: initial page uses order=desc + limit; subsequent cursor pages MUST omit `order`
        // (combining cursor + order is rejected by OpenCode V2). Each page is desc, so reverse to chronological.
        val query = if (cursor.isNullOrBlank()) {
            mapOf("limit" to limit.coerceIn(1, 200).toString(), "order" to "desc")
        } else {
            mapOf("limit" to limit.coerceIn(1, 200).toString(), "cursor" to cursor)
        }
        val el = executeJson(
            buildRequest("/api/session/$sessionId/message", query).get().build()
        ) ?: return MessagePage(emptyList(), null)
        val obj = el.jsonObject
        val arr = obj["data"]?.jsonArray ?: return MessagePage(emptyList(), null)
        val nextCursor = obj["cursor"]?.jsonObject?.get("next")?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() }
        val parsed = arr.mapNotNull { parseMessage(it.jsonObject) }.reversed()
        return MessagePage(messages = parsed, nextCursor = nextCursor)
    }

    suspend fun getSessionMessages(sessionId: String, limit: Int = 200): List<ChatMessage> {
        return getSessionMessagesPage(sessionId, limit = limit, cursor = null).messages
    }

    suspend fun getSessionDiff(
        sessionId: String,
        directory: String? = null,
        fromMessageId: String? = null,
        toMessageId: String? = null,
        contextLines: Int = 3,
    ): List<FileDiffInfo> {
        val q = locQuery(directory).toMutableMap()
        q["context"] = contextLines.toString()
        if (!fromMessageId.isNullOrBlank()) q["from"] = fromMessageId
        if (!toMessageId.isNullOrBlank()) q["to"] = toMessageId
        val el = executeJson(buildRequest("/api/session/$sessionId/diff", q).get().build()) ?: return emptyList()
        val arr = el.jsonObject["data"]?.jsonArray ?: return emptyList()
        return arr.mapNotNull { runCatching { json.decodeFromJsonElement<FileDiffInfo>(it) }.getOrNull() }
    }

    suspend fun getVcsDiff(
        directory: String? = null,
        mode: String = "git",
        contextLines: Int = 3,
    ): List<FileDiffInfo> {
        val q = locQuery(directory).toMutableMap()
        q["mode"] = mode
        q["context"] = contextLines.toString()
        val el = executeJson(buildRequest("/api/vcs/diff", q).get().build()) ?: return emptyList()
        val arr = el.jsonObject["data"]?.jsonArray ?: return emptyList()
        return arr.mapNotNull { runCatching { json.decodeFromJsonElement<FileDiffInfo>(it) }.getOrNull() }
    }

    // ── Agents, Models, Providers ────────────────────────────────────────────

    suspend fun listAgents(directory: String? = null): List<AgentInfo> {
        val el = executeJson(buildRequest("/api/agent", locQuery(directory)).get().build())
            ?: executeJson(buildRequest("/api/agent").get().build())
            ?: return emptyList()
        val arr = el.jsonObject["data"]?.jsonArray ?: return emptyList()
        return arr.mapNotNull { item ->
            runCatching {
                val o = item.jsonObject
                val id = o["id"]?.jsonPrimitive?.contentOrNull ?: return@runCatching null
                val name = o["name"]?.jsonPrimitive?.contentOrNull ?: id
                val desc = o["description"]?.jsonPrimitive?.contentOrNull
                val mode = o["mode"]?.jsonPrimitive?.contentOrNull ?: "primary"
                val hidden = o["hidden"]?.jsonPrimitive?.contentOrNull == "true"
                val mObj = o["model"] as? JsonObject
                val modelRef = mObj?.let { mo ->
                    val mid = mo["id"]?.jsonPrimitive?.contentOrNull ?: mo["modelID"]?.jsonPrimitive?.contentOrNull
                    val pid = mo["providerID"]?.jsonPrimitive?.contentOrNull ?: "opencode"
                    val variant = mo["variant"]?.jsonPrimitive?.contentOrNull
                    if (!mid.isNullOrBlank()) ModelRef(id = mid, providerID = pid, variant = variant) else null
                }
                AgentInfo(id = id, name = name, description = desc, mode = mode, hidden = hidden, model = modelRef)
            }.getOrNull()
        }
    }

    private fun parseModelInfo(o: JsonObject): ModelInfo? {
        val id = o["id"]?.jsonPrimitive?.contentOrNull ?: return null
        val modelId = o["modelID"]?.jsonPrimitive?.contentOrNull ?: id
        val providerId = o["providerID"]?.jsonPrimitive?.contentOrNull ?: "default"
        val name = o["name"]?.jsonPrimitive?.contentOrNull ?: id
        val enabled = o["enabled"]?.jsonPrimitive?.contentOrNull != "false"
        val variantsEl = o["variants"]
        val variants = when (variantsEl) {
            is JsonArray -> variantsEl.mapNotNull { v ->
                (v as? JsonObject)?.get("id")?.jsonPrimitive?.contentOrNull
                    ?: (v as? JsonPrimitive)?.contentOrNull
            }
            is JsonObject -> variantsEl.keys.toList()
            else -> emptyList()
        }
        val contextLimit = o["limit"]?.jsonObject?.get("context")?.jsonPrimitive?.doubleOrNull?.toInt() ?: 0
        return ModelInfo(
            id = id,
            modelID = modelId,
            providerID = providerId,
            name = name,
            enabled = enabled,
            variants = variants,
            contextLimit = contextLimit,
        )
    }

    suspend fun listModels(directory: String? = null): List<ModelInfo> {
        val el = executeJson(buildRequest("/api/model", locQuery(directory)).get().build())
            ?: executeJson(buildRequest("/api/model").get().build())
            ?: return emptyList()
        val arr = el.jsonObject["data"]?.jsonArray ?: return emptyList()
        return arr.mapNotNull { item -> runCatching { parseModelInfo(item.jsonObject) }.getOrNull() }
    }

    suspend fun getDefaultModel(directory: String? = null): ModelInfo? {
        val el = executeJson(buildRequest("/api/model/default", locQuery(directory)).get().build())
            ?: executeJson(buildRequest("/api/model/default").get().build())
        val dataObj = (el as? JsonObject)?.get("data") as? JsonObject
        if (dataObj != null) {
            parseModelInfo(dataObj)?.let { return it }
        }
        return null
    }

    suspend fun listProviders(directory: String? = null): List<ProviderInfo> {
        val el = executeJson(buildRequest("/api/provider", locQuery(directory)).get().build()) ?: return emptyList()
        val arr = el.jsonObject["data"]?.jsonArray ?: return emptyList()
        return arr.mapNotNull { runCatching { json.decodeFromJsonElement<ProviderInfo>(it) }.getOrNull() }
    }

    // ── MCPs ─────────────────────────────────────────────────────────────────

    suspend fun listMcpServers(directory: String? = null): List<McpServerInfo> {
        val el = executeJson(buildRequest("/api/mcp", locQuery(directory)).get().build()) ?: return emptyList()
        val arr = el.jsonObject["data"]?.jsonArray ?: return emptyList()
        return arr.mapNotNull { runCatching { json.decodeFromJsonElement<McpServerInfo>(it) }.getOrNull() }
    }

    suspend fun listMcpResources(directory: String? = null): List<McpResourceInfo> {
        val el = executeJson(buildRequest("/api/mcp/resource", locQuery(directory)).get().build()) ?: return emptyList()
        val dataObj = el.jsonObject["data"] as? JsonObject ?: return emptyList()
        val out = mutableListOf<McpResourceInfo>()
        dataObj["resources"]?.jsonArray.orEmpty().forEach { item ->
            runCatching {
                val o = item.jsonObject
                out.add(
                    McpResourceInfo(
                        server = o["server"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        name = o["name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        uri = o["uri"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        description = o["description"]?.jsonPrimitive?.contentOrNull,
                        mimeType = o["mimeType"]?.jsonPrimitive?.contentOrNull,
                        isTemplate = false,
                    )
                )
            }
        }
        dataObj["templates"]?.jsonArray.orEmpty().forEach { item ->
            runCatching {
                val o = item.jsonObject
                out.add(
                    McpResourceInfo(
                        server = o["server"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        name = o["name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        uri = o["uriTemplate"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        description = o["description"]?.jsonPrimitive?.contentOrNull,
                        mimeType = o["mimeType"]?.jsonPrimitive?.contentOrNull,
                        isTemplate = true,
                    )
                )
            }
        }
        return out
    }

    suspend fun connectMcp(name: String, directory: String? = null) {
        executeJson(
            buildRequest("/api/experimental/mcp/$name/connect", locQuery(directory))
                .post("{}".toRequestBody(jsonMediaType))
                .build()
        )
    }

    suspend fun disconnectMcp(name: String, directory: String? = null) {
        executeJson(
            buildRequest("/api/experimental/mcp/$name/disconnect", locQuery(directory))
                .post("{}".toRequestBody(jsonMediaType))
                .build()
        )
    }

    suspend fun addLocalMcp(name: String, command: List<String>, directory: String? = null) {
        val payload = buildJsonObject {
            put("config", buildJsonObject {
                put("type", "local")
                put("command", buildJsonArray { command.forEach { add(JsonPrimitive(it)) } })
            })
        }
        executeJson(
            buildRequest("/api/experimental/mcp/$name", locQuery(directory))
                .put(payload.toString().toRequestBody(jsonMediaType))
                .build()
        )
    }

    suspend fun addRemoteMcp(name: String, url: String, directory: String? = null) {
        val payload = buildJsonObject {
            put("config", buildJsonObject {
                put("type", "remote")
                put("url", url)
            })
        }
        executeJson(
            buildRequest("/api/experimental/mcp/$name", locQuery(directory))
                .put(payload.toString().toRequestBody(jsonMediaType))
                .build()
        )
    }

    suspend fun removeMcp(name: String, directory: String? = null) {
        executeJson(buildRequest("/api/experimental/mcp/$name", locQuery(directory)).delete().build())
    }

    // ── Commands, Skills, Permissions, Config ────────────────────────────────

    suspend fun listCommands(directory: String? = null): List<CommandInfo> {
        val el = executeJson(buildRequest("/api/command", locQuery(directory)).get().build()) ?: return emptyList()
        val arr = el.jsonObject["data"]?.jsonArray ?: return emptyList()
        return arr.mapNotNull { runCatching { json.decodeFromJsonElement<CommandInfo>(it) }.getOrNull() }
    }

    suspend fun listSkills(directory: String? = null): List<SkillInfo> {
        val el = executeJson(buildRequest("/api/skill", locQuery(directory)).get().build()) ?: return emptyList()
        val arr = el.jsonObject["data"]?.jsonArray ?: return emptyList()
        return arr.mapNotNull { runCatching { json.decodeFromJsonElement<SkillInfo>(it) }.getOrNull() }
    }

    suspend fun listPermissions(directory: String? = null): List<PermissionRequest> {
        val el = executeJson(buildRequest("/api/permission/request", locQuery(directory)).get().build()) ?: return emptyList()
        val arr = el.jsonObject["data"]?.jsonArray ?: return emptyList()
        return arr.mapNotNull { runCatching { json.decodeFromJsonElement<PermissionRequest>(it) }.getOrNull() }
    }

    suspend fun replyPermission(sessionId: String, requestId: String, decision: String, message: String? = null) {
        val payload = buildJsonObject {
            put("decision", decision)
            if (!message.isNullOrBlank()) put("message", message.trim())
        }
        executeJson(
            buildRequest("/api/session/$sessionId/permission/$requestId/reply")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
        )
    }

    suspend fun getConfigRaw(directory: String? = null): String {
        val el = executeJson(buildRequest("/api/config", locQuery(directory)).get().build()) ?: return "[]"
        val pretty = Json { prettyPrint = true }
        return pretty.encodeToString(JsonElement.serializer(), el)
    }

    suspend fun getDefaultModelId(directory: String? = null): String? {
        val el = executeJson(buildRequest("/api/config", locQuery(directory)).get().build()) ?: return null
        val root = (el as? JsonObject) ?: return null
        val data = root["data"]
        fun extractModel(obj: JsonObject?): String? {
            if (obj == null) return null
            val direct = obj["model"]?.jsonPrimitive?.contentOrNull
            if (!direct.isNullOrBlank()) return direct.substringAfter("/")
            val mObj = (obj["model"] as? JsonObject)
            val id = mObj?.get("id")?.jsonPrimitive?.contentOrNull
            if (!id.isNullOrBlank()) return id
            return null
        }
        return when (data) {
            is JsonObject -> extractModel(data)
            is JsonArray -> data.firstNotNullOfOrNull { extractModel(it as? JsonObject) }
            else -> extractModel(root)
        }
    }

    suspend fun listProjects(): List<ProjectInfo> {
        val el = executeJson(buildRequest("/api/project").get().build()) ?: return emptyList()
        val arr = if (el is JsonArray) el else el.jsonObject["data"]?.jsonArray ?: return emptyList()
        return arr.mapNotNull { runCatching { json.decodeFromJsonElement<ProjectInfo>(it) }.getOrNull() }
    }

    suspend fun listIntegrations(directory: String? = null): List<IntegrationInfo> {
        val el = executeJson(buildRequest("/api/integration", locQuery(directory)).get().build()) ?: return emptyList()
        val arr = el.jsonObject["data"]?.jsonArray ?: return emptyList()
        return arr.mapNotNull { item ->
            runCatching {
                val obj = item.jsonObject
                val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@runCatching null
                val name = obj["name"]?.jsonPrimitive?.contentOrNull ?: id
                val conns = obj["connections"]?.jsonArray
                val methods = obj["methods"]?.jsonArray.orEmpty().mapNotNull { mEl ->
                    runCatching {
                        val m = mEl.jsonObject
                        val type = m["type"]?.jsonPrimitive?.contentOrNull ?: return@runCatching null
                        val mid = m["id"]?.jsonPrimitive?.contentOrNull ?: type
                        val label = m["label"]?.jsonPrimitive?.contentOrNull ?: when (type) {
                            "oauth" -> "Sign in with Browser (OAuth)"
                            "key" -> "API Key"
                            "command" -> "CLI Login"
                            "external" -> "External Auth"
                            else -> type
                        }
                        IntegrationMethodInfo(id = mid, type = type, label = label)
                    }.getOrNull()
                }
                IntegrationInfo(
                    id = id,
                    name = name,
                    connected = conns != null && conns.isNotEmpty(),
                    methods = methods,
                )
            }.getOrNull()
        }
    }

    suspend fun connectIntegrationKey(integrationId: String, apiKey: String, directory: String? = null) {
        val payload = buildJsonObject { put("key", apiKey.trim()) }
        executeJson(
            buildRequest("/api/integration/$integrationId/connect/key", locQuery(directory))
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
        )
    }

    suspend fun startIntegrationOAuth(
        integrationId: String,
        integrationName: String,
        methodId: String,
        directory: String? = null,
    ): OAuthAttemptState {
        val payload = buildJsonObject { put("methodID", methodId) }
        val el = executeJson(
            buildRequest("/api/integration/$integrationId/connect/oauth", locQuery(directory))
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
        ) ?: throw IOException("Empty OAuth start response")
        val data = el.jsonObject["data"]?.jsonObject ?: el.jsonObject
        return OAuthAttemptState(
            integrationId = integrationId,
            integrationName = integrationName,
            attemptId = data["attemptID"]?.jsonPrimitive?.contentOrNull ?: throw IOException("Missing attemptID"),
            url = data["url"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            instructions = data["instructions"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            mode = data["mode"]?.jsonPrimitive?.contentOrNull ?: "auto",
            paste = data["paste"]?.jsonPrimitive?.contentOrNull == "true",
            status = "pending",
        )
    }

    suspend fun getIntegrationOAuthStatus(
        integrationId: String,
        attemptId: String,
        directory: String? = null,
    ): Pair<String, String?> {
        val el = executeJson(
            buildRequest("/api/integration/$integrationId/connect/oauth/$attemptId", locQuery(directory))
                .get()
                .build()
        ) ?: return "pending" to null
        val data = el.jsonObject["data"]?.jsonObject ?: el.jsonObject
        val status = data["status"]?.jsonPrimitive?.contentOrNull ?: "pending"
        val err = data["error"]?.jsonPrimitive?.contentOrNull
            ?: data["message"]?.jsonPrimitive?.contentOrNull
        return status to err
    }

    suspend fun completeIntegrationOAuth(
        integrationId: String,
        attemptId: String,
        code: String?,
        directory: String? = null,
    ) {
        val payload = buildJsonObject {
            if (!code.isNullOrBlank()) put("code", code.trim())
            else put("code", kotlinx.serialization.json.JsonNull)
        }
        executeJson(
            buildRequest("/api/integration/$integrationId/connect/oauth/$attemptId/complete", locQuery(directory))
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
        )
    }

    suspend fun cancelIntegrationOAuth(
        integrationId: String,
        attemptId: String,
        directory: String? = null,
    ) {
        runCatching {
            executeJson(
                buildRequest("/api/integration/$integrationId/connect/oauth/$attemptId", locQuery(directory))
                    .delete()
                    .build()
            )
        }
    }

    suspend fun connectIntegrationExternal(
        integrationId: String,
        methodId: String,
        directory: String? = null,
    ) {
        val payload = buildJsonObject { put("methodID", methodId) }
        executeJson(
            buildRequest("/api/integration/$integrationId/connect/external", locQuery(directory))
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
        )
    }

    suspend fun startIntegrationCommand(
        integrationId: String,
        methodId: String,
        directory: String? = null,
    ) {
        val payload = buildJsonObject { put("methodID", methodId) }
        executeJson(
            buildRequest("/api/integration/$integrationId/connect/command", locQuery(directory))
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
        )
    }

    // ── Interactive Questions / Forms (OpenCode v2 Form API) ────────────────

    fun parseFormInfo(obj: JsonObject): PendingForm? {
        val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return null
        val sessionId = obj["sessionID"]?.jsonPrimitive?.contentOrNull ?: return null
        val title = obj["title"]?.jsonPrimitive?.contentOrNull ?: "Question"
        val fieldsArr = obj["fields"]?.jsonArray.orEmpty()
        val fields = fieldsArr.mapNotNull { el ->
            runCatching {
                val f = el.jsonObject
                val key = f["key"]?.jsonPrimitive?.contentOrNull ?: return@runCatching null
                val type = f["type"]?.jsonPrimitive?.contentOrNull ?: "string"
                val fTitle = f["title"]?.jsonPrimitive?.contentOrNull
                val desc = f["description"]?.jsonPrimitive?.contentOrNull
                val req = f["required"]?.jsonPrimitive?.contentOrNull == "true"
                val hidden = f["hidden"]?.jsonPrimitive?.contentOrNull == "true"
                val placeholder = f["placeholder"]?.jsonPrimitive?.contentOrNull
                val custom = f["custom"]?.jsonPrimitive?.contentOrNull == "true"
                val minItems = f["minItems"]?.jsonPrimitive?.contentOrNull?.toIntOrNull()
                val maxItems = f["maxItems"]?.jsonPrimitive?.contentOrNull?.toIntOrNull()
                val url = f["url"]?.jsonPrimitive?.contentOrNull

                val defaultEl = f["default"]
                val defaultString = (defaultEl as? JsonPrimitive)?.contentOrNull
                val defaultBool = (defaultEl as? JsonPrimitive)?.contentOrNull?.toBooleanStrictOrNull()
                val defaultList = (defaultEl as? kotlinx.serialization.json.JsonArray)
                    ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                    .orEmpty()

                val options = f["options"]?.jsonArray.orEmpty().mapNotNull { oEl ->
                    val o = oEl as? JsonObject ?: return@mapNotNull null
                    val oVal = o["value"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                    val oLabel = o["label"]?.jsonPrimitive?.contentOrNull ?: oVal
                    val oDesc = o["description"]?.jsonPrimitive?.contentOrNull
                    FormOption(value = oVal, label = oLabel, description = oDesc)
                }

                val whenConds = f["when"]?.jsonArray.orEmpty().mapNotNull { wEl ->
                    val w = wEl as? JsonObject ?: return@mapNotNull null
                    val wKey = w["key"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                    val wOp = w["op"]?.jsonPrimitive?.contentOrNull ?: "eq"
                    val wVal = w["value"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                    FormWhen(key = wKey, op = wOp, value = wVal)
                }

                FormField(
                    key = key,
                    type = type,
                    title = fTitle,
                    description = desc,
                    required = req,
                    hidden = hidden,
                    placeholder = placeholder,
                    defaultString = defaultString,
                    defaultBool = defaultBool,
                    defaultList = defaultList,
                    options = options,
                    custom = custom,
                    minItems = minItems,
                    maxItems = maxItems,
                    url = url,
                    whenConditions = whenConds,
                )
            }.getOrNull()
        }
        return PendingForm(id = id, sessionID = sessionId, title = title, fields = fields)
    }

    suspend fun listPendingForms(sessionId: String? = null): List<PendingForm> {
        val path = if (!sessionId.isNullOrBlank()) "/api/session/$sessionId/form" else "/api/form"
        val el = executeJson(buildRequest(path).get().build()) ?: return emptyList()
        val arr = el.jsonObject["data"]?.jsonArray ?: return emptyList()
        return arr.mapNotNull { (it as? JsonObject)?.let { o -> parseFormInfo(o) } }
    }

    suspend fun replyToForm(sessionId: String, formId: String, answer: JsonObject) {
        val payload = buildJsonObject { put("answer", answer) }
        executeJson(
            buildRequest("/api/session/$sessionId/form/$formId/reply")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
        )
    }

    suspend fun cancelForm(sessionId: String, formId: String, message: String? = null) {
        val query = if (!message.isNullOrBlank()) mapOf("message" to message) else emptyMap()
        executeJson(
            buildRequest("/api/session/$sessionId/form/$formId", query)
                .delete()
                .build()
        )
    }

    suspend fun listSavedPermissions(): List<SavedPermissionInfo> {
        val el = executeJson(buildRequest("/api/permission/saved").get().build()) ?: return emptyList()
        val arr = el.jsonObject["data"]?.jsonArray ?: return emptyList()
        return arr.mapNotNull { runCatching { json.decodeFromJsonElement<SavedPermissionInfo>(it) }.getOrNull() }
    }

    suspend fun deleteSavedPermission(id: String) {
        executeJson(buildRequest("/api/permission/saved/$id").delete().build())
    }

    suspend fun patchConfigShell(shellPath: String?) {
        val payload = buildJsonObject {
            if (shellPath.isNullOrBlank()) put("shell", kotlinx.serialization.json.JsonNull)
            else put("shell", shellPath.trim())
        }
        executeJson(
            buildRequest("/api/experimental/config")
                .patch(payload.toString().toRequestBody(jsonMediaType))
                .build()
        )
    }

    suspend fun findFiles(query: String, directory: String? = null, limit: Int = 25): List<FsEntry> {
        val q = locQuery(directory).toMutableMap()
        q["query"] = query
        q["limit"] = limit.toString()
        val el = executeJson(buildRequest("/api/fs/find", q).get().build()) ?: return emptyList()
        val arr = el.jsonObject["data"]?.jsonArray ?: return emptyList()
        return arr.mapNotNull { runCatching { json.decodeFromJsonElement<FsEntry>(it) }.getOrNull() }
    }

    suspend fun listDirectory(path: String? = null, directory: String? = null): List<FsEntry> {
        return listDirectoryResolved(path = path, directory = directory).second
    }

    suspend fun listDirectoryResolved(path: String? = null, directory: String? = null): Pair<String?, List<FsEntry>> {
        val q = locQuery(directory).toMutableMap()
        if (!path.isNullOrBlank()) q["path"] = path
        val el = executeJson(buildRequest("/api/fs/list", q).get().build()) ?: return null to emptyList()
        val resolvedDir = el.jsonObject["location"]?.jsonObject?.get("directory")?.jsonPrimitive?.contentOrNull
            ?.trim()?.takeIf { it.isNotBlank() }
        val arr = el.jsonObject["data"]?.jsonArray ?: return resolvedDir to emptyList()
        val entries = arr.mapNotNull { item ->
            runCatching {
                val o = item.jsonObject
                val rawPath = o["path"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
                val rawName = o["name"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
                val cleanName = rawName.trimEnd('/', '\\').substringAfterLast('/').substringAfterLast('\\')
                val derivedName = cleanName.ifBlank {
                    rawPath.trimEnd('/', '\\').substringAfterLast('/').substringAfterLast('\\').ifBlank { rawPath }
                }
                FsEntry(
                    name = derivedName,
                    path = rawPath,
                    type = o["type"]?.jsonPrimitive?.contentOrNull ?: "file",
                )
            }.getOrNull()
        }
        return resolvedDir to entries
    }

    // ── OpenCode v2 Non-Interactive Shell API (reliable Termux fallback for PTY) ──

    data class ShellRunInfo(
        val id: String,
        val status: String,
        val cwd: String,
        val exitCode: Int? = null,
    )

    data class ShellOutputChunk(
        val output: String,
        val cursor: Long,
        val truncated: Boolean = false,
    )

    suspend fun createShellCommand(
        command: String,
        cwd: String? = null,
        directory: String? = null,
        timeoutMs: Long = 120_000L,
    ): ShellRunInfo {
        val payload = buildJsonObject {
            put("command", command)
            if (!cwd.isNullOrBlank()) put("cwd", cwd)
            put("timeout", timeoutMs)
        }
        val el = executeJson(
            buildRequest("/api/shell", locQuery(directory))
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
        ) ?: throw IOException("Empty shell response")
        val data = el.jsonObject["data"]?.jsonObject ?: el.jsonObject
        return ShellRunInfo(
            id = data["id"]?.jsonPrimitive?.contentOrNull ?: throw IOException("Missing shell id"),
            status = data["status"]?.jsonPrimitive?.contentOrNull ?: "running",
            cwd = data["cwd"]?.jsonPrimitive?.contentOrNull ?: cwd.orEmpty(),
            exitCode = data["exit"]?.jsonPrimitive?.doubleOrNull?.toInt(),
        )
    }

    internal suspend fun shellJobs(sessionId: String): List<BackgroundShell> {
        val query = mapOf("sessionID" to sessionId, "kind" to "shell", "descendants" to "false")
        val result = executeJson(buildRequest("/api/experimental/job", query).get().build())
        return (result?.jsonObject?.get("data") as? JsonArray).orEmpty().mapNotNull {
            parseShellJob(it as? JsonObject ?: return@mapNotNull null, sessionId)
        }
    }

    internal suspend fun cancelShellJob(jobId: String) {
        require(jobId.matches(Regex("[a-zA-Z0-9_-]+")))
        executeJson(buildRequest("/api/experimental/job/$jobId/cancel")
            .post("{}".toRequestBody(jsonMediaType)).build())
    }

    suspend fun getShellInfo(shellId: String, directory: String? = null): ShellRunInfo? {
        val el = executeJson(buildRequest("/api/shell/$shellId", locQuery(directory)).get().build())
            ?: return null
        val data = el.jsonObject["data"]?.jsonObject ?: return null
        return ShellRunInfo(
            id = data["id"]?.jsonPrimitive?.contentOrNull ?: shellId,
            status = data["status"]?.jsonPrimitive?.contentOrNull ?: "unknown",
            cwd = data["cwd"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            exitCode = data["exit"]?.jsonPrimitive?.doubleOrNull?.toInt(),
        )
    }

    suspend fun getShellOutput(shellId: String, cursor: Long = 0L, directory: String? = null): ShellOutputChunk? {
        val q = locQuery(directory).toMutableMap()
        q["cursor"] = cursor.toString()
        val el = executeJson(buildRequest("/api/shell/$shellId/output", q).get().build()) ?: return null
        val data = el.jsonObject["data"]?.jsonObject ?: return null
        return ShellOutputChunk(
            output = data["output"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            cursor = data["cursor"]?.jsonPrimitive?.doubleOrNull?.toLong() ?: cursor,
            truncated = data["truncated"]?.jsonPrimitive?.contentOrNull == "true",
        )
    }

    suspend fun killShell(shellId: String, directory: String? = null) {
        runCatching {
            executeJson(buildRequest("/api/shell/$shellId", locQuery(directory)).delete().build())
        }
    }

    // ── Interactive PTY Terminals (OpenCode v2 PTY API) ─────────────────────

    private fun parsePtyInfo(o: JsonObject): PtyInfo? {
        val id = o["id"]?.jsonPrimitive?.contentOrNull ?: return null
        return PtyInfo(
            id = id,
            title = o["title"]?.jsonPrimitive?.contentOrNull ?: "shell",
            command = o["command"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            cwd = o["cwd"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            status = o["status"]?.jsonPrimitive?.contentOrNull ?: "running",
            pid = o["pid"]?.jsonPrimitive?.doubleOrNull?.toInt() ?: 0,
        )
    }

    suspend fun listPtys(directory: String? = null): List<PtyInfo> {
        val el = executeJson(buildRequest("/api/pty", locQuery(directory)).get().build())
            ?: executeJson(buildRequest("/api/pty").get().build())
            ?: return emptyList()
        val arr = el.jsonObject["data"]?.jsonArray ?: return emptyList()
        return arr.mapNotNull { (it as? JsonObject)?.let { o -> parsePtyInfo(o) } }
    }

    suspend fun createPty(cwd: String? = null, title: String? = null, directory: String? = null): PtyInfo {
        val payload = buildJsonObject {
            if (!cwd.isNullOrBlank()) put("cwd", cwd)
            if (!title.isNullOrBlank()) put("title", title)
        }
        val el = executeJson(
            buildRequest("/api/pty", locQuery(directory))
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
        ) ?: throw IOException("Empty create PTY response")
        val data = el.jsonObject["data"]?.jsonObject ?: el.jsonObject
        return parsePtyInfo(data) ?: throw IOException("Invalid PTY info")
    }

    suspend fun resizePty(ptyId: String, cols: Int, rows: Int, directory: String? = null) {
        val payload = buildJsonObject {
            put("size", buildJsonObject {
                put("cols", cols.coerceAtLeast(20))
                put("rows", rows.coerceAtLeast(8))
            })
        }
        runCatching {
            executeJson(
                buildRequest("/api/pty/$ptyId", locQuery(directory))
                    .put(payload.toString().toRequestBody(jsonMediaType))
                    .build()
            )
        }
    }

    suspend fun deletePty(ptyId: String, directory: String? = null) {
        runCatching {
            executeJson(buildRequest("/api/pty/$ptyId", locQuery(directory)).delete().build())
        }
    }

    fun connectPtyWebSocket(
        ptyId: String,
        directory: String? = null,
        listener: okhttp3.WebSocketListener,
    ): okhttp3.WebSocket {
        val httpBase = baseUrl.trimEnd('/')
        val wsBase = when {
            httpBase.startsWith("https://") -> "wss://" + httpBase.removePrefix("https://")
            httpBase.startsWith("http://") -> "ws://" + httpBase.removePrefix("http://")
            else -> "ws://$httpBase"
        }
        val q = if (!directory.isNullOrBlank()) {
            "?location%5Bdirectory%5D=${java.net.URLEncoder.encode(directory, "UTF-8")}"
        } else ""
        val reqBuilder = Request.Builder()
            .url("$wsBase/api/pty/$ptyId/connect$q")
        if (password.isNotBlank()) {
            reqBuilder.header("Authorization", okhttp3.Credentials.basic("opencode", password))
        }
        return sseClient.newWebSocket(reqBuilder.build(), listener)
    }

    suspend fun fetchImageAsDataUri(imageUrl: String): Pair<String, String> = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(imageUrl.trim()).get().build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("Image download failed: HTTP ${resp.code}")
            val bytes = resp.body?.bytes() ?: throw IOException("Empty image body")
            if (bytes.size > 15 * 1024 * 1024) throw IOException("Image exceeds 15 MB limit")
            val mime = resp.header("Content-Type")?.substringBefore(";")?.trim()
                ?.takeIf { it.startsWith("image/") } ?: "image/png"
            val b64 = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
            val fileName = imageUrl.substringAfterLast('/').substringBefore('?').ifBlank { "image.png" }
            "data:$mime;base64,$b64" to fileName
        }
    }

    // ── Real-time SSE Event Stream ───────────────────────────────────────────

    fun subscribeEvents(): Flow<ServerEvent> = callbackFlow {
        val req = buildRequest("/api/event")
            .header("Accept", "text/event-stream")
            .header("Cache-Control", "no-cache")
            .get()
            .build()

        val listener = object : EventSourceListener() {
            override fun onEvent(eventSource: EventSource, id: String?, type: String?, data: String) {
                runCatching {
                    var parsed = json.parseToJsonElement(data)
                    if (parsed is JsonPrimitive && parsed.isString) {
                        parsed = json.parseToJsonElement(parsed.content)
                    }
                    val obj = parsed.jsonObject
                    val evType = obj["type"]?.jsonPrimitive?.contentOrNull ?: type ?: "unknown"
                    val evData = obj["data"]?.jsonObject ?: obj
                    trySend(ServerEvent(type = evType, data = evData, raw = obj))
                }
            }

            override fun onFailure(eventSource: EventSource, t: Throwable?, response: Response?) {
                close(t ?: IOException("SSE failed: HTTP ${response?.code}"))
            }

            override fun onClosed(eventSource: EventSource) {
                close()
            }
        }

        val source = EventSources.createFactory(sseClient).newEventSource(req, listener)
        awaitClose { source.cancel() }
    }

    // ── Message Parser ───────────────────────────────────────────────────────

    private fun extractStructuredError(el: JsonElement?): String? {
        if (el == null) return null
        return when (el) {
            is JsonPrimitive -> el.contentOrNull?.takeIf { it.isNotBlank() }
            is JsonObject -> {
                val directMsg = el["message"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                val dataObj = el["data"] as? JsonObject
                val dataMsg = dataObj?.get("message")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: dataObj?.get("error")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                val name = el["name"]?.jsonPrimitive?.contentOrNull
                    ?: el["_tag"]?.jsonPrimitive?.contentOrNull
                    ?: el["code"]?.jsonPrimitive?.contentOrNull
                when {
                    dataMsg != null && name != null -> "$name: $dataMsg"
                    dataMsg != null -> dataMsg
                    directMsg != null && name != null && !directMsg.startsWith(name) -> "$name: $directMsg"
                    directMsg != null -> directMsg
                    name != null -> name
                    else -> el.toString().take(300)
                }
            }
            else -> el.toString().take(300)
        }
    }

    private fun parseMessage(obj: JsonObject): ChatMessage? {
        val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return null
        val type = obj["type"]?.jsonPrimitive?.contentOrNull ?: return null
        val created = obj["time"]?.jsonObject?.get("created")?.jsonPrimitive?.doubleOrNull?.toLong() ?: 0L

        return when (type) {
            "user", "synthetic" -> {
                val files = obj["files"]?.jsonArray.orEmpty().mapIndexedNotNull { idx, fEl ->
                    runCatching {
                        val fo = fEl.jsonObject
                        val uri = fo["uri"]?.jsonPrimitive?.contentOrNull ?: return@runCatching null
                        val name = fo["name"]?.jsonPrimitive?.contentOrNull ?: uri.substringAfterLast('/')
                        val kind = if (uri.startsWith("data:image/")) "image" else "file"
                        PromptAttachment(id = "${id}_f_$idx", uri = uri, name = name, kind = kind)
                    }.getOrNull()
                }
                val messageText = obj["text"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val notice = if (type == "synthetic") {
                    parseShellNotice(messageText, obj["metadata"] as? JsonObject, created)
                } else null
                ChatMessage(
                    id = id,
                    type = if (notice != null) "background_shell" else "user",
                    backgroundShell = notice,
                    createdMs = created,
                    text = messageText,
                    attachments = files,
                    isInjectedInstruction = isInjectedInstructionMessage(type, obj["metadata"] as? JsonObject, messageText),
                )
            }
            "system" -> ChatMessage(
                id = id,
                type = "system",
                createdMs = created,
                text = obj["text"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                warningText = obj["description"]?.jsonPrimitive?.contentOrNull,
            )
            "assistant" -> {
                val content = obj["content"]?.jsonArray.orEmpty()
                val parts = content.mapNotNull { item ->
                    val p = item.jsonObject
                    when (p["type"]?.jsonPrimitive?.contentOrNull) {
                        "text" -> ChatPart.Text(p["text"]?.jsonPrimitive?.contentOrNull.orEmpty())
                        "reasoning" -> ChatPart.Reasoning(p["text"]?.jsonPrimitive?.contentOrNull.orEmpty())
                        "tool" -> {
                            val tid = p["id"]?.jsonPrimitive?.contentOrNull ?: ""
                            val tname = p["name"]?.jsonPrimitive?.contentOrNull ?: "tool"
                            val state = p["state"]?.jsonObject
                            val status = state?.get("status")?.jsonPrimitive?.contentOrNull ?: "unknown"
                            val inputObj = state?.get("input") as? JsonObject
                            val input = state?.get("input")?.toString()?.take(1200).orEmpty()
                            val error = extractStructuredError(state?.get("error"))
                            val outText = extractToolContent(state?.get("content"))
                            val diffs = extractToolFileDiffs(tname, state)
                            val inputFields = extractToolInputFields(inputObj, hasFileDiffs = diffs.isNotEmpty())
                            val timeObj = state?.get("time") as? JsonObject
                            val startMs = (timeObj?.get("start") ?: timeObj?.get("started"))?.jsonPrimitive?.doubleOrNull?.toLong()
                            val endMs = (timeObj?.get("end") ?: timeObj?.get("completed"))?.jsonPrimitive?.doubleOrNull?.toLong()
                            val durationMs = if (startMs != null && endMs != null && endMs > startMs) {
                                endMs - startMs
                            } else {
                                timeObj?.get("duration")?.jsonPrimitive?.doubleOrNull?.toLong()?.takeIf { it > 0L }
                            }
                            val metaObj = state?.get("metadata") as? JsonObject
                            val childSid = (
                                metaObj?.get("sessionId")?.jsonPrimitive?.contentOrNull
                                    ?: metaObj?.get("sessionID")?.jsonPrimitive?.contentOrNull
                                )?.takeIf { it.isNotBlank() }
                            ChatPart.ToolCall(
                                id = tid,
                                name = tname,
                                status = when {
                                    !error.isNullOrBlank() -> "error"
                                    status in listOf("running", "streaming", "unknown") && (endMs ?: 0) > 0 -> "completed"
                                    else -> status
                                },
                                startedMs = startMs ?: 0L,
                                inputSummary = input,
                                outputSummary = outText,
                                error = error,
                                fileDiffs = diffs,
                                inputFields = inputFields,
                                durationMs = durationMs,
                                childSessionId = childSid,
                                shellId = metaObj?.field("shellID")
                                    ?: (state?.get("data") as? JsonObject)?.field("shellID")
                                    ?: Regex("""^Command moved to the background \(shell ID: ([\w-]+)\)""")
                                        .find(outText)?.groupValues?.get(1),
                            )
                        }
                        else -> null
                    }
                }
                val errText = extractStructuredError(obj["error"])
                val retryObj = obj["retry"] as? JsonObject
                val retryMsg = retryObj?.let { r ->
                    val attempt = r["attempt"]?.jsonPrimitive?.contentOrNull ?: "?"
                    val rErr = extractStructuredError(r["error"]) ?: "Retrying..."
                    "Retry #$attempt: $rErr"
                }
                val timeObj = obj["time"] as? JsonObject
                val completedMs = timeObj?.get("completed")?.jsonPrimitive?.doubleOrNull?.toLong() ?: 0L
                val firstTokenMs = timeObj?.get("firstToken")?.jsonPrimitive?.doubleOrNull?.toLong() ?: 0L
                val tokensObj = obj["tokens"] as? JsonObject
                val inputTok = tokensObj?.get("input")?.jsonPrimitive?.doubleOrNull?.toInt() ?: 0
                val outputTok = tokensObj?.get("output")?.jsonPrimitive?.doubleOrNull?.toInt() ?: 0
                val reasoningTok = tokensObj?.get("reasoning")?.jsonPrimitive?.doubleOrNull?.toInt() ?: 0
                val cacheObj = tokensObj?.get("cache") as? JsonObject
                val cacheReadTok = cacheObj?.get("read")?.jsonPrimitive?.doubleOrNull?.toInt() ?: 0
                val cacheWriteTok = cacheObj?.get("write")?.jsonPrimitive?.doubleOrNull?.toInt() ?: 0
                val costUsd = obj["cost"]?.jsonPrimitive?.doubleOrNull ?: 0.0
                ChatMessage(
                    id = id,
                    type = "assistant",
                    createdMs = created,
                    completedMs = completedMs,
                    firstTokenMs = firstTokenMs,
                    agent = obj["agent"]?.jsonPrimitive?.contentOrNull,
                    modelId = obj["model"]?.jsonObject?.get("id")?.jsonPrimitive?.contentOrNull,
                    parts = parts,
                    errorText = errText,
                    warningText = retryMsg,
                    inputTokens = inputTok,
                    outputTokens = outputTok,
                    reasoningTokens = reasoningTok,
                    cacheReadTokens = cacheReadTok,
                    cacheWriteTokens = cacheWriteTok,
                    costUsd = costUsd,
                )
            }
            "shell" -> ChatMessage(
                id = id,
                type = "shell",
                createdMs = created,
                completedMs = (obj["time"] as? JsonObject)?.field("completed")?.toLongOrNull() ?: 0,
                shellId = obj.field("shellID"),
                shellExit = obj.field("exit")?.toIntOrNull(),
                isBackgroundShell = (obj["metadata"] as? JsonObject)?.field("background") == "true",
                shellCommand = obj["command"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                shellStatus = obj["status"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                shellOutput = obj["output"]?.jsonObject?.get("output")?.jsonPrimitive?.contentOrNull.orEmpty(),
            )
            "skill" -> ChatMessage(
                id = id,
                type = "skill",
                createdMs = created,
                skillName = obj["name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                text = obj["text"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            )
            "compaction" -> {
                val status = obj["status"]?.jsonPrimitive?.contentOrNull
                val reason = obj["reason"]?.jsonPrimitive?.contentOrNull
                val summary = obj["summary"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val err = extractStructuredError(obj["error"])
                val title = when (status) {
                    "failed" -> "Compaction failed"
                    "running" -> "Compacting conversation..."
                    else -> if (!reason.isNullOrBlank()) "Context compacted ($reason)" else "Context compacted"
                }
                ChatMessage(
                    id = id,
                    type = "compaction",
                    createdMs = created,
                    text = title,
                    warningText = summary.takeIf { it.isNotBlank() },
                    errorText = err,
                )
            }
            else -> null
        }
    }

    private fun extractToolInputFields(
        inputObj: JsonObject?,
        hasFileDiffs: Boolean,
    ): List<ChatPart.ToolInputField> {
        if (inputObj == null || inputObj.isEmpty()) return emptyList()
        val priorityOrder = listOf(
            "command", "cmd", "description", "filePath", "path", "file",
            "pattern", "query", "url", "subagent_type", "prompt", "header", "question",
        )
        val skipWhenDiff = setOf("content", "oldString", "newString", "old_string", "new_string", "patch")
        val seen = HashSet<String>(inputObj.size)
        val out = ArrayList<ChatPart.ToolInputField>(inputObj.size.coerceAtMost(8))

        fun addKey(k: String) {
            if (!seen.add(k)) return
            if (hasFileDiffs && k in skipWhenDiff) return
            val vEl = inputObj[k] ?: return
            val raw = when (vEl) {
                is JsonPrimitive -> vEl.contentOrNull ?: vEl.toString()
                else -> vEl.toString()
            }.trim()
            if (raw.isBlank()) return
            val capped = if (raw.length > 500) raw.take(497) + "..." else raw
            out.add(ChatPart.ToolInputField(key = k, value = capped))
        }

        for (k in priorityOrder) {
            if (inputObj.containsKey(k)) addKey(k)
        }
        for (k in inputObj.keys) {
            if (out.size >= 8) break
            addKey(k)
        }
        return out
    }

    private fun extractToolContent(el: JsonElement?): String {
        if (el == null) return ""
        return when (el) {
            is JsonPrimitive -> el.contentOrNull.orEmpty()
            is JsonArray -> el.mapNotNull { item ->
                (item as? JsonObject)?.get("text")?.jsonPrimitive?.contentOrNull
                    ?: (item as? JsonPrimitive)?.contentOrNull
            }.joinToString("\n")
            is JsonObject -> el["text"]?.jsonPrimitive?.contentOrNull ?: el.toString()
        }.take(4000)
    }

    private fun extractToolFileDiffs(toolName: String, state: JsonObject?): List<FileDiffInfo> {
        if (state == null) return emptyList()
        val metadata = state["metadata"] as? JsonObject
        val result = mutableListOf<FileDiffInfo>()

        // 1. Standard OpenCode v2 metadata.files array (edit, apply_patch, patch, write)
        val filesArr = metadata?.get("files") as? JsonArray
        if (filesArr != null) {
            for (el in filesArr) {
                val parsed = runCatching { json.decodeFromJsonElement<FileDiffInfo>(el) }.getOrNull()
                if (parsed != null && (!parsed.patch.isNullOrBlank() || parsed.before != null || parsed.after != null)) {
                    result.add(parsed)
                }
            }
            if (result.isNotEmpty()) return result
        }

        // 2. Fallback: metadata.filediff object
        val filediffObj = metadata?.get("filediff") as? JsonObject
        if (filediffObj != null) {
            val parsed = runCatching { json.decodeFromJsonElement<FileDiffInfo>(filediffObj) }.getOrNull()
            if (parsed != null && (!parsed.patch.isNullOrBlank() || parsed.before != null || parsed.after != null)) {
                return listOf(parsed)
            }
        }

        // 3. Fallback: metadata.diff raw patch string
        val rawDiff = metadata?.get("diff")?.jsonPrimitive?.contentOrNull
        val inputObj = state["input"] as? JsonObject
        val inputPath = inputObj?.get("filePath")?.jsonPrimitive?.contentOrNull
            ?: inputObj?.get("path")?.jsonPrimitive?.contentOrNull
            ?: metadata?.get("filePath")?.jsonPrimitive?.contentOrNull
            ?: ""
        if (!rawDiff.isNullOrBlank()) {
            return listOf(
                FileDiffInfo(
                    file = inputPath.ifBlank { toolName },
                    status = "modified",
                    patch = rawDiff,
                ),
            )
        }

        // 4. Synthesize from edit / write tool input when server omits metadata.files
        val lower = toolName.lowercase()
        if (inputObj != null && (lower == "edit" || lower.endsWith("_edit"))) {
            val oldStr = inputObj["oldString"]?.jsonPrimitive?.contentOrNull
                ?: inputObj["old_string"]?.jsonPrimitive?.contentOrNull
            val newStr = inputObj["newString"]?.jsonPrimitive?.contentOrNull
                ?: inputObj["new_string"]?.jsonPrimitive?.contentOrNull
            if (oldStr != null && newStr != null && (oldStr.isNotEmpty() || newStr.isNotEmpty())) {
                return listOf(
                    FileDiffInfo(
                        file = inputPath.ifBlank { "edit" },
                        status = "modified",
                        before = oldStr,
                        after = newStr,
                    ),
                )
            }
        }
        if (inputObj != null && (lower == "write" || lower.endsWith("_write"))) {
            val content = inputObj["content"]?.jsonPrimitive?.contentOrNull
            if (!content.isNullOrEmpty() && inputPath.isNotBlank()) {
                val lineCount = content.lineSequence().count()
                return listOf(
                    FileDiffInfo(
                        file = inputPath,
                        status = "added",
                        after = content,
                        additions = lineCount,
                    ),
                )
            }
        }
        return emptyList()
    }
}
