package com.example.core.brain

import com.example.core.architecture.CallSessionTranscript
import com.example.core.architecture.CompanionPluginRegistry
import com.example.core.architecture.CompanionUtterance
import com.example.core.architecture.EmbodimentRegistry
import com.example.core.architecture.ModelCapability
import com.example.core.architecture.ModelChatMessage
import com.example.core.architecture.ModelGateway
import com.example.core.architecture.ModelRequest
import com.example.core.architecture.ModelResult
import com.example.core.architecture.PerceptEvent
import com.example.core.architecture.PerceptModality
import com.example.core.architecture.PresenceSurfaceType
import com.example.core.architecture.RealtimeCallMode
import com.example.core.architecture.ReasoningEffort
import com.example.core.architecture.SensoryBus
import com.example.core.architecture.SensoryChannel
import com.example.data.local.AppDatabase
import com.example.data.local.DiaryEntryEntity
import com.example.data.local.EpisodeMessageEntity
import com.example.data.local.PreferencesRepository
import com.example.data.local.RelationshipTraitEntity
import com.example.data.local.toCsv
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

sealed interface CompanionActionResult {
    data class Success(val message: String = "") : CompanionActionResult
    data class Failure(val reason: String, val failedMessageId: Long? = null) : CompanionActionResult
}

/**
 * 伴侣核心大脑（CompanionCore）：
 * 统一连接「感知总线 SensoryBus」「类脑神经元记忆引擎」「双层人格锚点」
 * 「多模型路由网关 ModelGateway」「显现出口 EmbodimentRegistry」与「插件钩子」。
 */
class CompanionCore(
    private val database: AppDatabase,
    private val preferencesRepository: PreferencesRepository,
    private val modelGateway: ModelGateway,
    val sensoryBus: SensoryBus = SensoryBus(),
    val embodimentRegistry: EmbodimentRegistry = EmbodimentRegistry(),
    val pluginRegistry: CompanionPluginRegistry = CompanionPluginRegistry()
) {
    private val messageDao = database.episodeMessageDao()
    private val neuronDao = database.memoryNeuronDao()
    private val edgeDao = database.synapseEdgeDao()
    private val diaryDao = database.diaryEntryDao()
    private val traitDao = database.relationshipTraitDao()

    val synapticEngine = SynapticMemoryEngine(neuronDao, edgeDao)
    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * 处理来自任意感知通道（当前为聊天输入框，未来可来自桌面悬浮窗/眼镜语音视觉）的一条感知事件。
     */
    suspend fun processTextPercept(
        rawText: String,
        targetSurface: PresenceSurfaceType = PresenceSurfaceType.IN_APP_CHAT
    ): CompanionActionResult {
        val text = rawText.trim()
        if (text.isEmpty()) return CompanionActionResult.Failure("内容为空")

        val now = System.currentTimeMillis()
        val today = DateFormatters.todayKey(now)
        val percept = PerceptEvent.TextUtterance(text = text, timestamp = now)
        sensoryBus.emit(percept)
        pluginRegistry.notifyPercept(percept)

        // 1. 无论是否联网，先将真实原话永久落盘至情景真相表
        val userMessageId = messageDao.insert(
            EpisodeMessageEntity(
                dateKey = today,
                role = ROLE_USER,
                content = text,
                channel = percept.channel.name,
                modality = percept.modality.name,
                createdAt = now
            )
        )

        return generateReplyForStoredUserMessage(
            userMessageId = userMessageId,
            text = text,
            dateKey = today,
            channelName = percept.channel.name,
            modalityName = percept.modality.name,
            targetSurface = targetSurface
        )
    }

    /**
     * 对之前发送成功落盘但未收到回复的用户原话发起静默重试（绝不重复插入气泡）。
     */
    suspend fun retryReplyForMessage(
        userMessageId: Long,
        targetSurface: PresenceSurfaceType = PresenceSurfaceType.IN_APP_CHAT
    ): CompanionActionResult {
        val existing = messageDao.getMessageById(userMessageId)
            ?: return CompanionActionResult.Failure("没找到刚才那条消息")
        if (existing.role != ROLE_USER) {
            return CompanionActionResult.Failure("只能重试你发出的消息")
        }
        return generateReplyForStoredUserMessage(
            userMessageId = existing.id,
            text = existing.content,
            dateKey = existing.dateKey,
            channelName = existing.channel,
            modalityName = existing.modality,
            targetSurface = targetSurface
        )
    }

    private suspend fun generateReplyForStoredUserMessage(
        userMessageId: Long,
        text: String,
        dateKey: String,
        channelName: String,
        modalityName: String,
        targetSurface: PresenceSurfaceType
    ): CompanionActionResult {
        val now = System.currentTimeMillis()
        val settings = preferencesRepository.getSnapshot()
        if (!settings.hasApiKey) {
            return CompanionActionResult.Failure(
                reason = "话已经帮你留在本地了；去设置填上 DeepSeek 钥匙就能马上收到她的回复。",
                failedMessageId = userMessageId
            )
        }

        // 2. 加载最近对话 + 激活类脑神经元记忆（1 跳突触联想）
        val recentDesc = messageDao.getRecentMessagesDesc(18)
        val recentChronological = recentDesc.reversed().filter { it.id < userMessageId }
        val recentContextSnippet = recentChronological.takeLast(4).joinToString(" ") { it.content }

        val activated = synapticEngine.activateRelevantMemories(
            queryText = text,
            recentContextText = recentContextSnippet,
            maxResults = 5,
            nowMillis = now
        )
        pluginRegistry.notifyMemoriesActivated(activated.map { it.neuron.id })

        val traits = traitDao.getAllTraits()
        val systemPrompt = PersonaAnchor.buildChatSystemPrompt(
            settings = settings,
            traits = traits,
            activatedMemories = activated,
            todayDateKey = dateKey
        )

        val requestMessages = buildList {
            add(ModelChatMessage("system", systemPrompt))
            recentChronological.forEach { msg ->
                val apiRole = if (msg.role == ROLE_USER) "user" else "assistant"
                add(ModelChatMessage(apiRole, msg.content))
            }
            add(ModelChatMessage("user", text))
        }

        // 3. 通过多模型路由网关请求自然口语回复（不强制 json_object，并注入用户所选思考程度）
        val result = modelGateway.complete(
            config = settings.primaryModelConfig(),
            request = ModelRequest(
                capability = ModelCapability.TEXT_CHAT,
                messages = requestMessages,
                temperature = 0.78,
                maxTokens = 800,
                expectJson = false,
                reasoningEffort = settings.reasoningEffort
            )
        )

        return when (result) {
            is ModelResult.Error -> CompanionActionResult.Failure(
                reason = result.userMessage,
                failedMessageId = userMessageId
            )
            is ModelResult.Success -> {
                val parsed = PromptJsonParser.parseChatReply(result.content)
                if (parsed.reply.isBlank()) {
                    return CompanionActionResult.Failure(
                        reason = "她刚刚没组织好语言，点一下重试再听她说。",
                        failedMessageId = userMessageId
                    )
                }

                // 4. 严格代码核验引用出处：只保留真正存在于激活池中的神经元与真实原话 ID
                val activatedById = activated.associateBy { it.neuron.id }
                val verifiedNeurons = parsed.referencedNeuronIds.mapNotNull { activatedById[it]?.neuron }
                val verifiedNeuronIds = verifiedNeurons.map { it.id }
                val verifiedMessageIds = verifiedNeurons.map { it.sourceMessageId }.distinct()

                val replyNow = System.currentTimeMillis()
                val companionMsgId = messageDao.insert(
                    EpisodeMessageEntity(
                        dateKey = DateFormatters.todayKey(replyNow),
                        role = ROLE_COMPANION,
                        content = parsed.reply,
                        channel = channelName,
                        modality = modalityName,
                        referencedNeuronIdsCsv = verifiedNeuronIds.toCsv(),
                        referencedMessageIdsCsv = verifiedMessageIds.toCsv(),
                        reasoningContent = result.reasoningContent.orEmpty(),
                        createdAt = replyNow
                    )
                )

                val utterance = CompanionUtterance(
                    messageId = companionMsgId,
                    text = parsed.reply,
                    moodHint = parsed.moodHint,
                    referencedNeuronIds = verifiedNeuronIds,
                    targetSurface = targetSurface,
                    timestamp = replyNow
                )
                embodimentRegistry.dispatch(utterance)
                pluginRegistry.notifyReplyGenerated(utterance)

                // 5. 后台静默执行类脑神经元提炼与冲突检查（不阻塞回复速度）
                backgroundScope.launch {
                    distillMemoriesInBackground(
                        userText = text,
                        companionReply = parsed.reply,
                        userMessageId = userMessageId,
                        companionMessageId = companionMsgId,
                        dateKey = dateKey
                    )
                }

                CompanionActionResult.Success()
            }
        }
    }

    /**
     * 为指定日期生成真实可核对的日记 + 夜间睡眠默契整理。
     * 绝对硬约束：若当天没有任何用户原话，绝不编造；所有 evidenceMessageIds 必须经代码二次核验属于当天。
     */
    suspend fun generateDiaryForDate(
        dateKey: String,
        isAuto: Boolean
    ): CompanionActionResult {
        val settings = preferencesRepository.getSnapshot()
        if (!settings.hasApiKey) {
            return CompanionActionResult.Failure("先去设置里填上 API Key，她才能把今天写成日记。")
        }

        val dayMessages = messageDao.getMessagesByDate(dateKey)
        val userMessages = dayMessages.filter { it.role == ROLE_USER }
        if (userMessages.isEmpty()) {
            return CompanionActionResult.Failure("这一天还没有你说过的话，为了保证日记真实，她不会凭空编造。")
        }

        val validMessageIdSet = dayMessages.map { it.id }.toSet()
        val formattedTranscript = dayMessages.joinToString("\n") { msg ->
            val speaker = if (msg.role == ROLE_USER) "主人" else settings.companionName
            val clock = DateFormatters.formatClock(msg.createdAt)
            "[MSG#${msg.id}] ($clock) $speaker：${msg.content}"
        }

        val existingTraits = traitDao.getAllTraits()
        val prompt = PersonaAnchor.buildDiaryAndSleepPrompt(
            settings = settings,
            dateKey = dateKey,
            dayMessagesText = formattedTranscript,
            existingTraits = existingTraits
        )

        val result = modelGateway.complete(
            config = settings.primaryModelConfig(),
            request = ModelRequest(
                capability = ModelCapability.MEMORY_CONSOLIDATION,
                messages = listOf(
                    ModelChatMessage("system", "你必须严格返回合法 JSON，并完全忠实于提供的对话事实。"),
                    ModelChatMessage("user", prompt)
                ),
                temperature = 0.55,
                maxTokens = 1200,
                expectJson = true,
                reasoningEffort = settings.reasoningEffort
            )
        )

        return when (result) {
            is ModelResult.Error -> CompanionActionResult.Failure(result.userMessage)
            is ModelResult.Success -> {
                val parsed = PromptJsonParser.parseDiaryResponse(result.content)
                    ?: return CompanionActionResult.Failure("日记整理返回格式异常，请稍后再试一次。")

                // 强制代码核验：只保留真实属于这一天的原话 ID；若模型未标出则默认锚定当天的用户原话
                val verifiedEvidence = parsed.evidenceMessageIds
                    .filter { it in validMessageIdSet }
                    .ifEmpty { userMessages.map { it.id } }

                val now = System.currentTimeMillis()
                val existing = diaryDao.getDiaryByDate(dateKey)
                diaryDao.upsert(
                    DiaryEntryEntity(
                        dateKey = dateKey,
                        title = parsed.title,
                        content = parsed.content,
                        moodTone = parsed.moodTone,
                        evidenceMessageIdsCsv = verifiedEvidence.toCsv(),
                        reasoningContent = result.reasoningContent.orEmpty(),
                        isAutoGenerated = isAuto,
                        createdAt = existing?.createdAt ?: now,
                        updatedAt = now
                    )
                )

                // 克制的睡眠默契生长（最多保留 8 条，不触碰灵魂底色）
                if (!parsed.newTrait.isNullOrBlank()) {
                    consolidateRelationshipTrait(parsed.newTrait, dateKey, now)
                }

                pluginRegistry.notifySleepConsolidation(dateKey)
                CompanionActionResult.Success("她写好了 ${DateFormatters.formatMonthDay(dateKey)} 的日记")
            }
        }
    }

    /**
     * 每晚到点后打开应用时自动检查并生成当日日记。
     */
    suspend fun checkAndRunEveningAutoDiary(): CompanionActionResult? {
        val settings = preferencesRepository.getSnapshot()
        if (!settings.autoDiaryEnabled || !settings.hasApiKey) return null

        val now = System.currentTimeMillis()
        if (DateFormatters.currentHour(now) < settings.diaryHour) return null

        val today = DateFormatters.todayKey(now)
        if (diaryDao.getDiaryByDate(today) != null) return null

        val userCount = messageDao.countUserMessagesOnDate(today)
        if (userCount <= 0) return null

        return generateDiaryForDate(today, isAuto = true)
    }

    suspend fun testConnection(): CompanionActionResult {
        val settings = preferencesRepository.getSnapshot()
        return when (val result = modelGateway.testConnection(settings.primaryModelConfig())) {
            is ModelResult.Success -> CompanionActionResult.Success("连通成功，她已经能听见你了。")
            is ModelResult.Error -> CompanionActionResult.Failure(result.userMessage)
        }
    }

    /**
     * 未来实时语音 / 视频通话结束后的统一记忆回写入口（RealtimeCallPort → CompanionCore）：
     * 自动将通话实录落盘至情景原话真相表，并触发后台神经元提炼，确保语音/视频通话与文字聊天共享同一份完整记忆与晚间日记。
     */
    suspend fun commitCallTranscript(transcript: CallSessionTranscript): CompanionActionResult {
        val validTurns = transcript.turns.filter { it.text.isNotBlank() }
        if (validTurns.isEmpty()) {
            return CompanionActionResult.Success()
        }

        val channel = when (transcript.mode) {
            RealtimeCallMode.VOICE_ONLY -> SensoryChannel.VOICE_MIC
            RealtimeCallMode.VIDEO_CALL -> SensoryChannel.PHONE_CAMERA
            RealtimeCallMode.GLASSES_POV -> SensoryChannel.GLASSES_VISION
        }
        val modality = if (transcript.mode == RealtimeCallMode.VOICE_ONLY) {
            PerceptModality.VOICE_TRANSCRIPT
        } else {
            PerceptModality.VISUAL_FRAME
        }
        val sceneMeta = if (transcript.visualSceneHighlights.isNotEmpty()) {
            "{\"callMode\":\"${transcript.mode.name}\",\"scenes\":${transcript.visualSceneHighlights.size}}"
        } else {
            "{\"callMode\":\"${transcript.mode.name}\"}"
        }

        var lastUserMsgId = 0L
        var lastCompanionMsgId = 0L
        var lastUserDateKey = DateFormatters.todayKey(transcript.endedAtMillis)
        val userLines = mutableListOf<String>()
        val companionLines = mutableListOf<String>()

        validTurns.forEach { turn ->
            val role = if (turn.role.equals(ROLE_COMPANION, ignoreCase = true)) ROLE_COMPANION else ROLE_USER
            val dateKey = DateFormatters.todayKey(turn.timestampMillis)
            val insertedId = messageDao.insert(
                EpisodeMessageEntity(
                    dateKey = dateKey,
                    role = role,
                    content = turn.text.trim(),
                    channel = channel.name,
                    modality = modality.name,
                    attachmentMetaJson = sceneMeta,
                    createdAt = turn.timestampMillis
                )
            )
            if (role == ROLE_USER) {
                lastUserMsgId = insertedId
                lastUserDateKey = dateKey
                userLines.add(turn.text.trim())
            } else {
                lastCompanionMsgId = insertedId
                companionLines.add(turn.text.trim())
            }
        }

        if (lastUserMsgId > 0L && userLines.isNotEmpty()) {
            val combinedUser = userLines.joinToString("\n").take(1200)
            val combinedCompanion = companionLines.joinToString("\n").take(1200)
            backgroundScope.launch {
                distillMemoriesInBackground(
                    userText = combinedUser,
                    companionReply = combinedCompanion,
                    userMessageId = lastUserMsgId,
                    companionMessageId = lastCompanionMsgId,
                    dateKey = lastUserDateKey
                )
            }
        }

        return CompanionActionResult.Success("这段通话已经稳稳收进你们的记忆长河里了")
    }

    /**
     * 启动时静默润色历史遗留的“用户…”机械称呼，完整保留原话与突触关系。
     */
    suspend fun polishLegacyNeuronsIfNeeded(): Int {
        val settings = preferencesRepository.getSnapshot()
        return synapticEngine.polishLegacyRoboticNeurons(settings.companionName)
    }

    private suspend fun distillMemoriesInBackground(
        userText: String,
        companionReply: String,
        userMessageId: Long,
        companionMessageId: Long,
        dateKey: String
    ) {
        if (userText.length < 4 && companionReply.length < 8) return
        val settings = preferencesRepository.getSnapshot()
        if (!settings.hasApiKey) return

        val activeSnapshot = neuronDao.getActiveNeurons().take(25).map { it.id to it.fact }
        val prompt = PersonaAnchor.buildMemoryExtractionPrompt(
            userText = userText,
            companionReply = companionReply,
            dateKey = dateKey,
            existingActiveMemories = activeSnapshot,
            companionName = settings.companionName,
            userNickname = settings.userNickname
        )

        val response = modelGateway.complete(
            config = settings.primaryModelConfig(),
            request = ModelRequest(
                capability = ModelCapability.MEMORY_CONSOLIDATION,
                messages = listOf(
                    ModelChatMessage("system", "只返回严格合法 JSON，且绝不使用“用户”等冰冷第三人称。"),
                    ModelChatMessage("user", prompt)
                ),
                temperature = 0.25,
                maxTokens = 700,
                expectJson = true,
                reasoningEffort = ReasoningEffort.OFF
            )
        )

        if (response is ModelResult.Success) {
            val candidates = PromptJsonParser.parseMemoryExtraction(response.content)
            candidates.take(4).forEach { candidate ->
                val isFromCompanion = candidate.sourceSpeaker == ROLE_COMPANION ||
                    (candidate.category.equals("COMPANION", ignoreCase = true) && companionMessageId > 0L)
                val anchoredMessageId = if (isFromCompanion && companionMessageId > 0L) {
                    companionMessageId
                } else {
                    userMessageId
                }
                val rawQuote = candidate.sourceQuote
                val verifiedQuote = when {
                    rawQuote.isNotBlank() && isFromCompanion && companionReply.contains(rawQuote) -> rawQuote
                    rawQuote.isNotBlank() && userText.contains(rawQuote) -> rawQuote
                    rawQuote.isNotBlank() && companionReply.contains(rawQuote) -> rawQuote
                    isFromCompanion && companionReply.isNotBlank() -> companionReply.take(60)
                    else -> userText.take(60)
                }
                synapticEngine.integrateNewNeuron(
                    category = candidate.category,
                    fact = candidate.fact,
                    sourceMessageId = anchoredMessageId,
                    sourceDateKey = dateKey,
                    sourceQuote = verifiedQuote,
                    keywords = candidate.keywords,
                    importance = candidate.importance,
                    supersedesNeuronId = candidate.supersedesNeuronId,
                    explicitRelatedIds = candidate.relatedNeuronIds
                )
            }
        }
    }

    private suspend fun consolidateRelationshipTrait(
        observation: String,
        dateKey: String,
        nowMillis: Long
    ) {
        val current = traitDao.getAllTraits()
        val duplicate = current.any { existing ->
            existing.observation == observation ||
                existing.observation.contains(observation.take(10))
        }
        if (duplicate) return

        traitDao.insert(
            RelationshipTraitEntity(
                observation = observation,
                category = "相处默契",
                sourceDateKey = dateKey,
                createdAt = nowMillis,
                updatedAt = nowMillis
            )
        )

        // 严格上限 8 条，淘汰最旧的一条，避免人格生长失控或撑爆上下文
        val refreshed = traitDao.getAllTraits()
        if (refreshed.size > MAX_TRAITS) {
            refreshed.drop(MAX_TRAITS).forEach { oldTrait ->
                traitDao.deleteById(oldTrait.id)
            }
        }
    }

    companion object {
        const val ROLE_USER = "USER"
        const val ROLE_COMPANION = "COMPANION"
        private const val MAX_TRAITS = 8
    }
}
