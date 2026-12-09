package com.example.core.architecture

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

/**
 * 思考程度档位（默认最高）：
 * 统一映射至 DeepSeek thinking / reasoning_effort 及 OpenAI 兼容思考深度参数。
 */
enum class ReasoningEffort(
    val displayLabel: String,
    val apiValue: String,
    val hint: String
) {
    OFF(
        displayLabel = "关闭",
        apiValue = "none",
        hint = "直觉快答，不开启深度思考，响应最快"
    ),
    LOW(
        displayLabel = "轻度",
        apiValue = "low",
        hint = "轻度斟酌语气与回忆，兼顾速度与温度"
    ),
    MEDIUM(
        displayLabel = "中度",
        apiValue = "medium",
        hint = "细细体会情绪与前后文，回复与日记更周全"
    ),
    HIGH(
        displayLabel = "最高",
        apiValue = "high",
        hint = "充分深度思考，日常对话与晚间日记最细腻走心（思考稍慢）"
    )
}

/**
 * 模型能力路由枚举：
 * 允许按不同任务分流至不同模型（今天文字与记忆走 DeepSeek，未来眼镜看世界可独立路由至多模态视觉模型）。
 */
enum class ModelCapability(val displayName: String) {
    TEXT_CHAT("伴侣文字对话"),
    MEMORY_CONSOLIDATION("记忆整理与真实日记"),
    VISION_UNDERSTANDING("视觉理解（预留：眼镜/相机）"),
    VOICE_SYNTHESIS("语音交互（预留：通话/播报）")
}

data class ModelEndpointConfig(
    val baseUrl: String,
    val apiKey: String,
    val modelName: String
)

data class ModelChatMessage(
    val role: String,
    val content: String
)

data class ModelRequest(
    val capability: ModelCapability,
    val messages: List<ModelChatMessage>,
    val temperature: Double = 0.7,
    val maxTokens: Int = 800,
    val expectJson: Boolean = false,
    val reasoningEffort: ReasoningEffort = ReasoningEffort.HIGH
)

sealed interface ModelResult {
    data class Success(
        val content: String,
        val reasoningContent: String? = null
    ) : ModelResult

    data class Error(val userMessage: String, val httpCode: Int? = null) : ModelResult
}

/**
 * 抽象多模型路由网关接口：CompanionCore 只面向本接口编程，不绑死任何单一厂商。
 */
interface ModelGateway {
    suspend fun complete(
        config: ModelEndpointConfig,
        request: ModelRequest
    ): ModelResult

    suspend fun testConnection(config: ModelEndpointConfig): ModelResult
}

/**
 * 默认 OpenAI 兼容网关实现（开箱即支持 DeepSeek 思考模式，同时兼容任意 OpenAI 格式接口、思考模型与未来多模态 VLM 网关）。
 * 内置防空回与多档思考容错机制：
 * 1. 自动合并连续同角色消息（避免连发多句 user 触发 DeepSeek / 思考模型空响应或报错）；
 * 2. 根据思考程度档位自动注入 thinking / reasoning_effort 与充足 token 预算，并放宽深度思考超时；
 * 3. 若接口不支持扩展字段导致 400 或返回空白内容，自动逐级降级静默重试，绝不卡死对话。
 */
class OpenAiCompatibleModelGateway : ModelGateway {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private enum class ThinkingParamMode {
        FULL,        // DeepSeek thinking 开关 + reasoning_effort
        EFFORT_ONLY, // 仅标准 reasoning_effort（适配多数 OpenAI 兼容中转站）
        PLAIN        // 纯兼容请求（完全剥离扩展思考字段）
    }

    override suspend fun complete(
        config: ModelEndpointConfig,
        request: ModelRequest
    ): ModelResult = withContext(Dispatchers.IO) {
        val trimmedKey = config.apiKey.trim()
        if (trimmedKey.isEmpty()) {
            return@withContext ModelResult.Error("还没填写 API Key，先去设置里填上吧。")
        }

        val endpoint = resolveChatCompletionsUrl(config.baseUrl)
        val model = config.modelName.trim().ifEmpty { DEFAULT_DEEPSEEK_MODEL }
        val reasoningModel = isReasoningModel(model)
        val isDeepSeek = isDeepSeekEndpoint(config.baseUrl, model)
        val normalizedMessages = normalizeMessagesForApi(request.messages)
        val effort = request.reasoningEffort

        val initialMaxTokens = computeTokenBudget(
            requested = request.maxTokens,
            effort = effort,
            isReasoningModel = reasoningModel
        )
        val initialUseJsonFormat = request.expectJson && !reasoningModel && effort == ReasoningEffort.OFF
        val initialMode = if (isDeepSeek) ThinkingParamMode.FULL else ThinkingParamMode.EFFORT_ONLY
        val initialTemperature = if (reasoningModel || (isDeepSeek && effort != ReasoningEffort.OFF)) {
            null
        } else {
            request.temperature
        }

        val firstAttempt = executeOnce(
            endpoint = endpoint,
            apiKey = trimmedKey,
            model = model,
            messages = normalizedMessages,
            temperature = initialTemperature,
            maxTokens = initialMaxTokens,
            useJsonFormat = initialUseJsonFormat,
            effort = effort,
            paramMode = initialMode,
            isReasoningModel = reasoningModel
        )

        when (firstAttempt) {
            is AttemptOutcome.Success -> {
                return@withContext ModelResult.Success(
                    content = firstAttempt.content,
                    reasoningContent = firstAttempt.reasoningContent
                )
            }
            is AttemptOutcome.Empty -> {
                // 若首次在思考模式或 json_object 下返回空白正文，放宽预算并降级静默重试一次
                delay(400)
                val retryMaxTokens = if (firstAttempt.hitLengthLimit || reasoningModel || effort != ReasoningEffort.OFF) {
                    maxOf(initialMaxTokens, 8192)
                } else {
                    maxOf(initialMaxTokens, 1200)
                }
                val retryMode = if (firstAttempt.hasReasoningOnly && !reasoningModel) {
                    // 思考占满全部输出时，若非强制 reasoner 模型则改用轻一点的兼容模式兜底拿回正文
                    ThinkingParamMode.PLAIN
                } else {
                    ThinkingParamMode.EFFORT_ONLY
                }
                val retry = executeOnce(
                    endpoint = endpoint,
                    apiKey = trimmedKey,
                    model = model,
                    messages = normalizedMessages,
                    temperature = if (reasoningModel) null else request.temperature.coerceAtMost(0.85),
                    maxTokens = retryMaxTokens,
                    useJsonFormat = false,
                    effort = if (retryMode == ThinkingParamMode.PLAIN) ReasoningEffort.OFF else effort,
                    paramMode = retryMode,
                    isReasoningModel = reasoningModel
                )
                return@withContext when (retry) {
                    is AttemptOutcome.Success -> ModelResult.Success(
                        content = retry.content,
                        reasoningContent = retry.reasoningContent ?: firstAttempt.reasoningContent
                    )
                    is AttemptOutcome.HttpFailure -> ModelResult.Error(retry.userMessage, retry.httpCode)
                    is AttemptOutcome.NetworkFailure -> ModelResult.Error(retry.userMessage)
                    is AttemptOutcome.Empty -> {
                        val hint = if (retry.hasReasoningOnly) {
                            "本次深度思考篇幅太长没来得及说出正文，点一下重试或把思考程度调到「中度」试试。"
                        } else {
                            "大模型刚刚走了下神（返回为空），点一下重试就能接着聊。"
                        }
                        ModelResult.Error(hint)
                    }
                }
            }
            is AttemptOutcome.HttpFailure -> {
                // 400 常见于第三方中转站/旧模型不认识 thinking、reasoning_effort 或 temperature 字段，逐级静默降级
                if (firstAttempt.httpCode == 400) {
                    val fallbackModes = buildList {
                        if (initialMode == ThinkingParamMode.FULL) add(ThinkingParamMode.EFFORT_ONLY)
                        add(ThinkingParamMode.PLAIN)
                    }
                    for (fallbackMode in fallbackModes) {
                        delay(250)
                        val retry = executeOnce(
                            endpoint = endpoint,
                            apiKey = trimmedKey,
                            model = model,
                            messages = normalizedMessages,
                            temperature = null,
                            maxTokens = maxOf(initialMaxTokens, 2048),
                            useJsonFormat = false,
                            effort = effort,
                            paramMode = fallbackMode,
                            isReasoningModel = reasoningModel
                        )
                        if (retry is AttemptOutcome.Success) {
                            return@withContext ModelResult.Success(
                                content = retry.content,
                                reasoningContent = retry.reasoningContent
                            )
                        }
                        if (retry is AttemptOutcome.HttpFailure && retry.httpCode != 400) {
                            return@withContext ModelResult.Error(retry.userMessage, retry.httpCode)
                        }
                    }
                }
                return@withContext ModelResult.Error(firstAttempt.userMessage, firstAttempt.httpCode)
            }
            is AttemptOutcome.NetworkFailure -> {
                return@withContext ModelResult.Error(firstAttempt.userMessage)
            }
        }
    }

    override suspend fun testConnection(config: ModelEndpointConfig): ModelResult {
        return complete(
            config = config,
            request = ModelRequest(
                capability = ModelCapability.TEXT_CHAT,
                messages = listOf(
                    ModelChatMessage("system", "只回复两个字：通了"),
                    ModelChatMessage("user", "测试连通性")
                ),
                temperature = 0.0,
                maxTokens = 64,
                expectJson = false,
                reasoningEffort = ReasoningEffort.OFF
            )
        )
    }

    private sealed interface AttemptOutcome {
        data class Success(
            val content: String,
            val reasoningContent: String?
        ) : AttemptOutcome

        data class Empty(
            val hitLengthLimit: Boolean,
            val hasReasoningOnly: Boolean,
            val reasoningContent: String?
        ) : AttemptOutcome

        data class HttpFailure(val userMessage: String, val httpCode: Int) : AttemptOutcome
        data class NetworkFailure(val userMessage: String) : AttemptOutcome
    }

    private fun executeOnce(
        endpoint: String,
        apiKey: String,
        model: String,
        messages: List<ModelChatMessage>,
        temperature: Double?,
        maxTokens: Int,
        useJsonFormat: Boolean,
        effort: ReasoningEffort,
        paramMode: ThinkingParamMode,
        isReasoningModel: Boolean
    ): AttemptOutcome {
        val payload = JSONObject().apply {
            put("model", model)
            if (temperature != null) {
                put("temperature", temperature)
            }
            put("max_tokens", maxTokens)
            put("stream", false)
            if (useJsonFormat) {
                put("response_format", JSONObject().put("type", "json_object"))
            }

            when (paramMode) {
                ThinkingParamMode.FULL -> {
                    if (effort == ReasoningEffort.OFF) {
                        if (!isReasoningModel) {
                            put("thinking", JSONObject().put("type", "disabled"))
                        }
                    } else {
                        put("thinking", JSONObject().put("type", "enabled"))
                        put("reasoning_effort", effort.apiValue)
                    }
                }
                ThinkingParamMode.EFFORT_ONLY -> {
                    if (effort != ReasoningEffort.OFF) {
                        put("reasoning_effort", effort.apiValue)
                    }
                }
                ThinkingParamMode.PLAIN -> Unit
            }

            val msgArray = JSONArray()
            messages.forEach { msg ->
                msgArray.put(
                    JSONObject()
                        .put("role", msg.role)
                        .put("content", msg.content)
                )
            }
            put("messages", msgArray)
        }

        val httpRequest = Request.Builder()
            .url(endpoint)
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        return try {
            client.newCall(httpRequest).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return AttemptOutcome.HttpFailure(
                        userMessage = mapHttpError(response.code, rawBody),
                        httpCode = response.code
                    )
                }

                val parsed = parseChoicePayload(rawBody)
                if (parsed.content.isNullOrBlank()) {
                    AttemptOutcome.Empty(
                        hitLengthLimit = parsed.finishReason.equals("length", ignoreCase = true),
                        hasReasoningOnly = !parsed.reasoningContent.isNullOrBlank(),
                        reasoningContent = parsed.reasoningContent
                    )
                } else {
                    AttemptOutcome.Success(
                        content = parsed.content.trim(),
                        reasoningContent = parsed.reasoningContent?.trim()?.takeIf { it.isNotEmpty() }
                    )
                }
            }
        } catch (_: UnknownHostException) {
            AttemptOutcome.NetworkFailure("现在好像连不上网，等有网了再试。")
        } catch (_: SocketTimeoutException) {
            AttemptOutcome.NetworkFailure("这次深度思考用时有点久超时了，点一下重试或适当调低思考程度试试。")
        } catch (e: IOException) {
            AttemptOutcome.NetworkFailure("网络波动了一下：${e.localizedMessage ?: "连接中断"}")
        } catch (e: Exception) {
            AttemptOutcome.NetworkFailure("调用接口时出了点小状况：${e.localizedMessage ?: "未知错误"}")
        }
    }

    private data class ParsedChoicePayload(
        val content: String?,
        val finishReason: String,
        val reasoningContent: String?
    )

    private fun parseChoicePayload(rawBody: String): ParsedChoicePayload {
        return try {
            val root = JSONObject(rawBody)
            val choices = root.optJSONArray("choices")
            if (choices == null || choices.length() == 0) {
                return ParsedChoicePayload(null, "", null)
            }
            val first = choices.getJSONObject(0)
            val finishReason = first.optString("finish_reason", "")
            val message = first.optJSONObject("message")

            val extracted = when {
                message != null -> extractContentField(message.opt("content"))
                else -> first.optString("text", "").takeIf { it.isNotBlank() }
            }
            val reasoning = message?.let {
                extractContentField(it.opt("reasoning_content"))
                    ?: extractContentField(it.opt("reasoning"))
            }
            ParsedChoicePayload(extracted, finishReason, reasoning)
        } catch (_: Exception) {
            ParsedChoicePayload(null, "", null)
        }
    }

    private fun extractContentField(rawContent: Any?): String? {
        return when (rawContent) {
            null, JSONObject.NULL -> null
            is String -> rawContent.trim().takeIf { it.isNotEmpty() }
            is JSONArray -> {
                val sb = StringBuilder()
                for (i in 0 until rawContent.length()) {
                    val part = rawContent.opt(i)
                    when (part) {
                        is String -> sb.append(part)
                        is JSONObject -> {
                            val text = part.optString("text", "")
                            if (text.isNotBlank()) sb.append(text)
                        }
                    }
                }
                sb.toString().trim().takeIf { it.isNotEmpty() }
            }
            else -> rawContent.toString().trim().takeIf { it.isNotEmpty() }
        }
    }

    private fun resolveChatCompletionsUrl(rawBaseUrl: String): String {
        val cleaned = rawBaseUrl.trim().trimEnd('/').ifEmpty { DEFAULT_DEEPSEEK_BASE_URL }
        return when {
            cleaned.endsWith("/chat/completions") -> cleaned
            cleaned.endsWith("/v1") -> "$cleaned/chat/completions"
            else -> "$cleaned/chat/completions"
        }
    }

    private fun mapHttpError(code: Int, rawBody: String): String {
        val serverMsg = try {
            JSONObject(rawBody).optJSONObject("error")?.optString("message").orEmpty()
        } catch (_: Exception) {
            ""
        }
        return when (code) {
            401 -> "API Key 好像填错了或者已失效（401），去设置里核对一下。"
            402 -> "账户余额不足（402），请到 DeepSeek 后台检查一下额度。"
            404 -> "接口地址或模型名称没找到（404），检查一下 Base URL 和模型名。"
            429 -> "请求太频繁或额度受限（429），稍微等几秒再试。"
            in 500..599 -> "大模型服务端暂时有点忙（$code），过一会儿再聊。"
            else -> if (serverMsg.isNotBlank()) "请求失败（$code）：$serverMsg" else "请求失败（状态码 $code）"
        }
    }

    companion object {
        const val DEFAULT_DEEPSEEK_BASE_URL = "https://api.deepseek.com"
        const val DEFAULT_DEEPSEEK_MODEL = "deepseek-chat"

        internal fun isDeepSeekEndpoint(baseUrl: String, modelName: String): Boolean {
            return baseUrl.lowercase().contains("deepseek") ||
                modelName.lowercase().startsWith("deepseek")
        }

        internal fun computeTokenBudget(
            requested: Int,
            effort: ReasoningEffort,
            isReasoningModel: Boolean
        ): Int {
            val effortFloor = when (effort) {
                ReasoningEffort.OFF -> if (isReasoningModel) 2048 else requested
                ReasoningEffort.LOW -> 2048
                ReasoningEffort.MEDIUM -> 4096
                ReasoningEffort.HIGH -> 8192
            }
            return maxOf(requested, effortFloor).coerceAtMost(8192)
        }

        internal fun isReasoningModel(modelName: String): Boolean {
            val lower = modelName.lowercase()
            return lower.contains("reasoner") ||
                lower.contains("deepseek-r1") ||
                lower.startsWith("o1") ||
                lower.startsWith("o3") ||
                lower.contains("thinking")
        }

        /**
         * 规整消息角色序列，防止连续多条 user（如重试发出的重复问候）或窗口截断导致的开头 assistant
         * 触发 DeepSeek / 思考模型空返回或严格角色校验报错。
         */
        internal fun normalizeMessagesForApi(
            rawMessages: List<ModelChatMessage>
        ): List<ModelChatMessage> {
            val systemMessages = rawMessages.filter { it.role == "system" && it.content.isNotBlank() }
            val dialogMessages = rawMessages.filter { it.role != "system" && it.content.isNotBlank() }

            val merged = ArrayList<ModelChatMessage>(dialogMessages.size)
            dialogMessages.forEach { msg ->
                val clean = msg.content.trim()
                if (clean.isEmpty()) return@forEach
                val last = merged.lastOrNull()
                if (last != null && last.role == msg.role) {
                    val lastLines = last.content.lines()
                    // 连续发送完全相同的句子（例如连发多次“早上好”）时自动去重合并
                    val combined = if (lastLines.lastOrNull()?.trim() == clean) {
                        last.content
                    } else {
                        "${last.content}\n$clean"
                    }
                    merged[merged.lastIndex] = last.copy(content = combined)
                } else {
                    merged.add(ModelChatMessage(msg.role, clean))
                }
            }

            // 裁剪掉开头孤立的 assistant（OpenAI/DeepSeek 严格要求对话轮次从 user 开始）
            while (merged.isNotEmpty() && merged.first().role != "user") {
                merged.removeAt(0)
            }

            return buildList {
                if (systemMessages.isNotEmpty()) {
                    add(
                        ModelChatMessage(
                            role = "system",
                            content = systemMessages.joinToString("\n\n") { it.content.trim() }
                        )
                    )
                }
                addAll(merged)
            }
        }
    }
}
