package com.example.ui

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.architecture.AvatarMood
import com.example.core.architecture.AvatarRegistry
import com.example.core.architecture.AvatarRenderer
import com.example.core.architecture.CompanionKernel
import com.example.core.architecture.CompanionUtterance
import com.example.core.architecture.ExtensionSlotInfo
import com.example.core.architecture.OpenAiCompatibleModelGateway
import com.example.core.architecture.PresenceSurface
import com.example.core.architecture.PresenceSurfaceType
import com.example.core.architecture.ReasoningEffort
import com.example.core.architecture.UiFeatureDescriptor
import com.example.core.architecture.UiFeatureRegistry
import com.example.ui.components.ThreeVrm3DAvatarRenderer
import androidx.compose.ui.graphics.ImageBitmap
import com.example.core.brain.CompanionActionResult
import com.example.core.brain.DateFormatters
import com.example.data.hub.CreativeHubRepository
import com.example.data.hub.HubAssetRecord
import com.example.data.hub.HubGachaMode
import com.example.data.hub.HubGachaUiState
import com.example.data.hub.HubJobState
import com.example.data.local.DiaryEntryEntity
import com.example.data.local.EpisodeMessageEntity
import com.example.data.local.MemoryNeuronEntity
import com.example.data.local.RelationshipTraitEntity
import com.example.data.local.SynapseEdgeEntity
import com.example.data.local.UserSettings
import com.example.ui.i18n.AppLanguage
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader

data class OriginInspection(
    val title: String,
    val neurons: List<MemoryNeuronEntity>,
    val sourceMessages: List<EpisodeMessageEntity>
)

data class EphemeralUiState(
    val selectedRouteId: String = UiFeatureRegistry.ROUTE_NOW,
    val showSettings: Boolean = false,
    val selectedDiaryDateKey: String? = null,
    val isReplying: Boolean = false,
    val isWritingDiary: Boolean = false,
    val isTestingApi: Boolean = false,
    val apiTestFeedback: String? = null,
    val apiTestSuccess: Boolean? = null,
    val isOnline: Boolean = true,
    val bannerMessage: String? = null,
    val originInspection: OriginInspection? = null,
    val includeApiKeysInBackup: Boolean = false,
    val failedMessageId: Long? = null,
    val currentMood: AvatarMood = AvatarMood.GENTLE,
    val speakingToken: Long = 0L,
    val isImporting3DModel: Boolean = false,
    val isTestingHub: Boolean = false,
    val hubTestFeedback: String? = null,
    val hubTestSuccess: Boolean? = null,
    val isSyncingHub: Boolean = false
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    // 统一挂载到进程级「一核多肢」微内核，确保未来小组件、桌宠、视频通话服务共享同一份记忆核心
    val kernel: CompanionKernel = CompanionKernel.getInstance(application)
    private val database = kernel.database
    private val preferencesRepository = kernel.preferencesRepository
    val companionCore = kernel.companionCore
    private val backupManager = kernel.backupManager

    val avatarRegistry: AvatarRegistry = kernel.avatarRegistry
    val registeredAvatars: StateFlow<List<AvatarRenderer>> = avatarRegistry.renderersFlow
    val dockFeatures: List<UiFeatureDescriptor> = kernel.uiFeatureRegistry.dockFeatures()

    val settings: StateFlow<UserSettings> = preferencesRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserSettings())

    val messages: StateFlow<List<EpisodeMessageEntity>> = database.episodeMessageDao()
        .observeAllMessages()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val neurons: StateFlow<List<MemoryNeuronEntity>> = database.memoryNeuronDao()
        .observeAllNeurons()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val edges: StateFlow<List<SynapseEdgeEntity>> = database.synapseEdgeDao()
        .observeAllEdges()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val diaries: StateFlow<List<DiaryEntryEntity>> = database.diaryEntryDao()
        .observeAllDiaries()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeDateKeys: StateFlow<List<String>> = database.episodeMessageDao()
        .observeActiveDateKeys()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val traits: StateFlow<List<RelationshipTraitEntity>> = database.relationshipTraitDao()
        .observeAllTraits()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val extensionSlots: StateFlow<List<ExtensionSlotInfo>> = settings
        .combine(avatarRegistry.renderersFlow) { currentSettings, _ ->
            kernel.inspectArchitectureSlots(currentSettings.hasVisionModel)
        }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            kernel.inspectArchitectureSlots(false)
        )

    private val creativeHubRepository: CreativeHubRepository = kernel.creativeHubRepository

    private val _hubAssets = MutableStateFlow(creativeHubRepository.loadCachedAssets())
    val hubAssets: StateFlow<List<HubAssetRecord>> = _hubAssets.asStateFlow()

    private val _hubGachaState = MutableStateFlow(HubGachaUiState())
    val hubGachaState: StateFlow<HubGachaUiState> = _hubGachaState.asStateFlow()

    private var gachaPollingJob: Job? = null

    private val _uiState = MutableStateFlow(EphemeralUiState(isOnline = checkNetworkOnline()))
    val uiState: StateFlow<EphemeralUiState> = _uiState.asStateFlow()

    init {
        // 将本全屏界面注册为显现出口总线的第一个默认「身体」
        companionCore.embodimentRegistry.registerSurface(
            object : PresenceSurface {
                override val surfaceType: PresenceSurfaceType = PresenceSurfaceType.IN_APP_CHAT
                override val isActive: Boolean = true
                override suspend fun present(utterance: CompanionUtterance) {
                    // 回复落地瞬间推导语义情绪并触发 3D BlendShape 表情与多音素说话口型
                    val inferredMood = AvatarMood.inferFromReply(utterance.text)
                    _uiState.update {
                        it.copy(
                            currentMood = inferredMood,
                            speakingToken = it.speakingToken + 1L
                        )
                    }
                }
            }
        )

        // 自动监听未来实时语音 / 视频通话结束事件，将通话实录无缝沉淀回记忆与晚间日记
        viewModelScope.launch {
            kernel.realtimeCallRegistry.callEndedTranscripts.collect { transcript ->
                val result = companionCore.commitCallTranscript(transcript)
                if (result is CompanionActionResult.Success && result.message.isNotBlank()) {
                    showBanner(result.message)
                }
            }
        }

        // 启动时自动静默润色手机里已有的“用户…”旧星星称呼（零数据丢失）
        viewModelScope.launch {
            companionCore.polishLegacyNeuronsIfNeeded()
        }

        // 启动时后台静默同步 AI 创作中台 manifest.json（仅在用户已配置中台地址时触发）
        viewModelScope.launch {
            if (checkNetworkOnline() && preferencesRepository.getSnapshot().hasHubConfig) {
                syncHubAssetsInternal(silent = true)
            }
        }
    }

    fun onAppForegrounded() {
        val online = checkNetworkOnline()
        _uiState.update { it.copy(isOnline = online) }
        if (online && !_uiState.value.isWritingDiary) {
            viewModelScope.launch {
                val settingsSnapshot = preferencesRepository.getSnapshot()
                if (!settingsSnapshot.autoDiaryEnabled || !settingsSnapshot.hasApiKey) return@launch
                val now = System.currentTimeMillis()
                if (DateFormatters.currentHour(now) < settingsSnapshot.diaryHour) return@launch
                val today = DateFormatters.todayKey(now)
                val existing = database.diaryEntryDao().getDiaryByDate(today)
                val count = database.episodeMessageDao().countUserMessagesOnDate(today)
                if (existing == null && count > 0) {
                    _uiState.update { it.copy(isWritingDiary = true) }
                    val result = companionCore.checkAndRunEveningAutoDiary()
                    _uiState.update { it.copy(isWritingDiary = false) }
                    if (result is CompanionActionResult.Success && result.message.isNotBlank()) {
                        showBanner(result.message)
                    }
                }
            }
        }
    }

    fun selectRoute(routeId: String) {
        _uiState.update { it.copy(selectedRouteId = routeId, selectedDiaryDateKey = null) }
    }

    fun openSettings() {
        _uiState.update {
            it.copy(
                showSettings = true,
                apiTestFeedback = null,
                apiTestSuccess = null,
                hubTestFeedback = null,
                hubTestSuccess = null
            )
        }
    }

    fun closeSettings() {
        _uiState.update { it.copy(showSettings = false) }
    }

    fun openDiaryDetail(dateKey: String) {
        _uiState.update { it.copy(selectedDiaryDateKey = dateKey) }
    }

    fun closeDiaryDetail() {
        _uiState.update { it.copy(selectedDiaryDateKey = null) }
    }

    fun dismissBanner() {
        _uiState.update { it.copy(bannerMessage = null) }
    }

    fun dismissOriginInspection() {
        _uiState.update { it.copy(originInspection = null) }
    }

    fun sendMessage(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || _uiState.value.isReplying) return
        val online = checkNetworkOnline()
        _uiState.update { it.copy(isReplying = true, isOnline = online, failedMessageId = null) }

        viewModelScope.launch {
            val result = companionCore.processTextPercept(trimmed)
            when (result) {
                is CompanionActionResult.Success -> _uiState.update {
                    it.copy(isReplying = false, failedMessageId = null)
                }
                is CompanionActionResult.Failure -> {
                    _uiState.update {
                        it.copy(isReplying = false, failedMessageId = result.failedMessageId)
                    }
                    showBanner(result.reason)
                }
            }
        }
    }

    fun retryFailedMessage() {
        val failedId = _uiState.value.failedMessageId ?: return
        if (_uiState.value.isReplying) return
        val online = checkNetworkOnline()
        _uiState.update { it.copy(isReplying = true, isOnline = online) }

        viewModelScope.launch {
            val result = companionCore.retryReplyForMessage(failedId)
            when (result) {
                is CompanionActionResult.Success -> _uiState.update {
                    it.copy(isReplying = false, failedMessageId = null)
                }
                is CompanionActionResult.Failure -> {
                    _uiState.update {
                        it.copy(isReplying = false, failedMessageId = result.failedMessageId ?: failedId)
                    }
                    showBanner(result.reason)
                }
            }
        }
    }

    fun deleteMessage(messageId: Long) {
        viewModelScope.launch {
            database.episodeMessageDao().deleteById(messageId)
            if (_uiState.value.failedMessageId == messageId) {
                _uiState.update { it.copy(failedMessageId = null) }
            }
        }
    }

    fun inspectReferencedOrigin(message: EpisodeMessageEntity) {
        val neuronIds = message.referencedNeuronIds()
        val msgIds = message.referencedMessageIds()
        if (neuronIds.isEmpty() && msgIds.isEmpty()) return

        viewModelScope.launch {
            val matchedNeurons = if (neuronIds.isNotEmpty()) {
                database.memoryNeuronDao().getNeuronsByIds(neuronIds)
            } else {
                emptyList()
            }
            val allSourceMsgIds = (msgIds + matchedNeurons.map { it.sourceMessageId }).distinct()
            val sourceMessages = if (allSourceMsgIds.isNotEmpty()) {
                database.episodeMessageDao().getMessagesByIds(allSourceMsgIds)
                    .sortedBy { it.createdAt }
            } else {
                emptyList()
            }
            _uiState.update {
                it.copy(
                    originInspection = OriginInspection(
                        title = "她从这些真实回忆里想起来的",
                        neurons = matchedNeurons,
                        sourceMessages = sourceMessages
                    )
                )
            }
        }
    }

    fun inspectNeuronOrigin(neuron: MemoryNeuronEntity) {
        viewModelScope.launch {
            val sourceMsg = database.episodeMessageDao().getMessageById(neuron.sourceMessageId)
            _uiState.update {
                it.copy(
                    originInspection = OriginInspection(
                        title = "这条记忆的真实出处",
                        neurons = listOf(neuron),
                        sourceMessages = listOfNotNull(sourceMsg)
                    )
                )
            }
        }
    }

    fun writeDiaryForDate(dateKey: String) {
        if (_uiState.value.isWritingDiary) return
        val online = checkNetworkOnline()
        _uiState.update { it.copy(isOnline = online) }
        if (!online) {
            showBanner("现在没联网，等有网了再让她写这篇日记。")
            return
        }
        _uiState.update { it.copy(isWritingDiary = true) }
        viewModelScope.launch {
            val result = companionCore.generateDiaryForDate(dateKey, isAuto = false)
            _uiState.update { it.copy(isWritingDiary = false) }
            when (result) {
                is CompanionActionResult.Success -> showBanner(result.message)
                is CompanionActionResult.Failure -> showBanner(result.reason)
            }
        }
    }

    fun toggleNeuronPin(neuron: MemoryNeuronEntity) {
        viewModelScope.launch {
            database.memoryNeuronDao().setPinned(neuron.id, !neuron.pinned)
        }
    }

    fun deleteNeuron(neuronId: Long) {
        viewModelScope.launch {
            database.synapseEdgeDao().deleteEdgesForNeuron(neuronId)
            database.memoryNeuronDao().deleteById(neuronId)
        }
    }

    fun editNeuronFact(neuronId: Long, newFact: String) {
        viewModelScope.launch {
            val updated = companionCore.synapticEngine.updateNeuronFact(neuronId, newFact)
            if (updated) {
                showBanner("这颗回忆星辰已经改好啦")
            }
        }
    }

    fun deleteTrait(traitId: Long) {
        viewModelScope.launch {
            database.relationshipTraitDao().deleteById(traitId)
        }
    }

    fun computeNeuronRetention(neuron: MemoryNeuronEntity): Float {
        return companionCore.synapticEngine.computeEbbinghausRetention(neuron).toFloat()
    }

    fun updateSettings(transform: (UserSettings) -> UserSettings) {
        viewModelScope.launch {
            preferencesRepository.updateSettings(transform)
        }
    }

    fun applyDeepSeekPreset() {
        updateSettings {
            it.copy(
                baseUrl = OpenAiCompatibleModelGateway.DEFAULT_DEEPSEEK_BASE_URL,
                modelName = OpenAiCompatibleModelGateway.DEFAULT_DEEPSEEK_MODEL,
                reasoningEffort = ReasoningEffort.HIGH
            )
        }
        showBanner("已恢复 DeepSeek 默认接口配置（思考程度：最高）")
    }

    fun setThemeMode(mode: ThemeMode) {
        updateSettings { it.copy(themeMode = mode) }
    }

    fun setAppLanguage(language: AppLanguage) {
        updateSettings { it.copy(appLanguage = language) }
    }

    private fun isEnglish(): Boolean = settings.value.appLanguage.isEnglish()

    private fun t(zh: String, en: String): String = if (isEnglish()) en else zh

    fun setAvatarId(avatarId: String) {
        updateSettings { it.copy(avatarId = avatarId) }
    }

    fun import3DModelFromUri(uri: Uri) {
        if (_uiState.value.isImporting3DModel) return
        _uiState.update { it.copy(isImporting3DModel = true) }
        viewModelScope.launch {
            val result = kernel.avatar3DRepository.importModelFromUri(uri)
            _uiState.update { it.copy(isImporting3DModel = false) }
            result.onSuccess { rec ->
                avatarRegistry.register(
                    ThreeVrm3DAvatarRenderer(
                        id = rec.id,
                        displayName = rec.displayName,
                        tagline = rec.tagline,
                        modelFileName = rec.fileName,
                        isUserImported = true
                    )
                )
                setAvatarId(rec.id)
                showBanner("已导入 3D 模型「${rec.displayName}」(${rec.format}) 并自动切换为当前形象")
            }.onFailure { err ->
                showBanner(err.localizedMessage ?: "导入 3D 模型失败，请选择有效的 .vrm 或 .glb 文件")
            }
        }
    }

    fun deleteImported3DModel(avatarId: String) {
        viewModelScope.launch {
            val deleted = kernel.avatar3DRepository.deleteImportedModel(avatarId)
            if (deleted) {
                avatarRegistry.unregister(avatarId)
                if (settings.value.avatarId == avatarId) {
                    setAvatarId(AvatarRegistry.DEFAULT_AVATAR_ID)
                }
                showBanner("已移除该外部导入的 3D 模型")
            }
        }
    }

    // -------------------------------------------------------------------------
    // AI 创作中台：配置检测、manifest.json 资产同步离线缓存、3D 配件挂载与三选一抽卡
    // -------------------------------------------------------------------------

    fun applyHubDefaultPreset() {
        updateSettings {
            it.copy(
                hubBaseUrl = CreativeHubRepository.DEFAULT_HUB_BASE_URL,
                hubApiKey = CreativeHubRepository.DEFAULT_HUB_API_KEY
            )
        }
        showBanner(t("已清空 AI 创作中台地址与密钥", "Cleared AI Creative Hub URL & token"))
    }

    fun testHubConnection() {
        if (_uiState.value.isTestingHub) return
        viewModelScope.launch {
            val snap = preferencesRepository.getSnapshot()
            if (!snap.hasHubConfig) {
                _uiState.update {
                    it.copy(
                        hubTestSuccess = false,
                        hubTestFeedback = t("请先填写你的中台服务地址 BASE_URL", "Please enter your Creative Hub BASE_URL first")
                    )
                }
                return@launch
            }
            _uiState.update { it.copy(isTestingHub = true, hubTestFeedback = null, hubTestSuccess = null) }
            val result = creativeHubRepository.checkHealth(snap.hubBaseUrl)
            result.onSuccess { health ->
                val usedGb = String.format(java.util.Locale.US, "%.1f", health.vramUsedMb / 1024f)
                val totalGb = String.format(java.util.Locale.US, "%.1f", health.vramTotalMb / 1024f)
                val comfyLabel = if (health.comfyuiOnline) {
                    t("ComfyUI 在线", "ComfyUI online")
                } else {
                    t("ComfyUI 离线", "ComfyUI offline")
                }
                val ckptLabel = health.defaultCheckpoint.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
                _uiState.update {
                    it.copy(
                        isTestingHub = false,
                        hubTestSuccess = true,
                        hubTestFeedback = if (isEnglish()) {
                            "${health.status} · $comfyLabel · ${health.gpuName} (VRAM ${usedGb}G / ${totalGb}G)$ckptLabel"
                        } else {
                            "${health.status} · $comfyLabel · ${health.gpuName}（显存 ${usedGb}G / ${totalGb}G）$ckptLabel"
                        }
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isTestingHub = false,
                        hubTestSuccess = false,
                        hubTestFeedback = err.localizedMessage
                            ?: t("无法连接中台，请确认服务地址", "Cannot reach Creative Hub. Check your server URL.")
                    )
                }
            }
        }
    }

    fun syncHubAssets(
        silent: Boolean = false,
        autoSelectAssetId: String? = null,
        preferredAssetName: String? = null
    ) {
        if (_uiState.value.isSyncingHub) return
        viewModelScope.launch {
            syncHubAssetsInternal(
                silent = silent,
                autoSelectAssetId = autoSelectAssetId,
                preferredAssetName = preferredAssetName
            )
        }
    }

    private suspend fun syncHubAssetsInternal(
        silent: Boolean,
        autoSelectAssetId: String? = null,
        preferredAssetName: String? = null
    ) {
        if (_uiState.value.isSyncingHub) return
        val snap = preferencesRepository.getSnapshot()
        if (!snap.hasHubConfig) {
            if (!silent) {
                showBanner(t("请先在设置中填写你的 AI 创作中台 BASE_URL", "Please configure your AI Creative Hub BASE_URL in Settings first"))
            }
            return
        }
        _uiState.update { it.copy(isSyncingHub = true) }
        val result = creativeHubRepository.syncManifestAndCache(snap.hubBaseUrl, snap.hubApiKey)
        _uiState.update { it.copy(isSyncingHub = false) }

        result.onSuccess { summary ->
            _hubAssets.value = summary.assets
            kernel.syncHubVrmsToRegistry(summary.assets)

            // 如果刚完成三选一抽卡定稿，自动匹配并热切换为新发布的 VRM 形象或自动佩戴新 GLB 配件
            val matchedNew = selectNewlyPublishedAsset(
                assets = summary.assets,
                assetId = autoSelectAssetId,
                assetName = preferredAssetName
            )
            if (matchedNew != null) {
                if (matchedNew.isVrmCompanion) {
                    setAvatarId("${AvatarRegistry.HUB_VRM_PREFIX}${matchedNew.id}")
                    showBanner(t("新造型「${matchedNew.name}」已缓存并完成热切换！", "Switched to new avatar \"${matchedNew.name}\"!"))
                    return
                } else if (matchedNew.isAccessoryGlb) {
                    setActiveAccessoryId(matchedNew.id)
                    showBanner(t("新 3D 配件「${matchedNew.name}」已自动挂载到骨骼！", "Equipped 3D accessory \"${matchedNew.name}\"!"))
                    return
                }
            }

            if (!silent) {
                val imgCount = summary.assets.count { it.isImageAsset }
                val vrmCount = summary.assets.count { it.isVrmCompanion }
                val glbCount = summary.assets.count { it.isAccessoryGlb }
                val msg = when {
                    summary.manifestEmpty -> t(
                        "已连上中台，资产清单暂为空，快去「三选一生图」创作第一张作品吧",
                        "Connected. Catalog is empty — open the Gacha Studio to generate your first asset."
                    )
                    summary.downloadedCount > 0 -> t(
                        "同步完成：新缓存 ${summary.downloadedCount} 个 3D 模型（共 $imgCount 张图片 · $vrmCount 套 VRM · $glbCount 个配件）",
                        "Synced ${summary.downloadedCount} new 3D model(s) ($imgCount images · $vrmCount VRMs · $glbCount accessories)"
                    )
                    else -> t(
                        "已刷新资产库：共 $imgCount 张图片 · $vrmCount 套 VRM · $glbCount 个 3D 配件",
                        "Catalog up to date: $imgCount images · $vrmCount VRMs · $glbCount accessories"
                    )
                }
                showBanner(msg)
            }
        }.onFailure { err ->
            if (!silent) {
                showBanner(
                    t(
                        "同步中台资产失败：${err.localizedMessage ?: "请检查服务地址或网络"}",
                        "Sync failed: ${err.localizedMessage ?: "Check your server URL or network"}"
                    )
                )
            }
        }
    }

    private fun selectNewlyPublishedAsset(
        assets: List<HubAssetRecord>,
        assetId: String?,
        assetName: String?
    ): HubAssetRecord? {
        if (!assetId.isNullOrBlank()) {
            assets.firstOrNull { it.id == assetId }?.let { return it }
        }
        if (!assetName.isNullOrBlank()) {
            assets.lastOrNull { it.name.equals(assetName.trim(), ignoreCase = true) }?.let { return it }
        }
        return null
    }

    fun setActiveAccessoryId(accessoryId: String) {
        val current = settings.value.activeAccessoryId
        val next = if (current == accessoryId) "" else accessoryId
        updateSettings { it.copy(activeAccessoryId = next) }
        if (next.isEmpty()) {
            showBanner("已卸下当前 3D 配件")
        } else {
            val acc = _hubAssets.value.firstOrNull { it.id == next }
            if (acc != null) {
                val boneLabel = acc.renderHints.attachBone ?: "head"
                showBanner("已将「${acc.name}」挂载到 $boneLabel 骨骼")
            }
        }
    }

    fun openGachaSheet() {
        _hubGachaState.update { it.copy(isOpen = true, errorMessage = null) }
        viewModelScope.launch {
            val snap = preferencesRepository.getSnapshot()
            if (!snap.hasHubConfig) return@launch
            if (checkNetworkOnline()) {
                syncHubAssetsInternal(silent = true)
            }
            creativeHubRepository.fetchTemplates(snap.hubBaseUrl, snap.hubApiKey).onSuccess { list ->
                if (list.isNotEmpty()) {
                    _hubGachaState.update { state ->
                        val keepSelected = list.any { it.templateId == state.selectedTemplateId }
                        state.copy(
                            templates = list,
                            selectedTemplateId = if (keepSelected) state.selectedTemplateId else list.first().templateId
                        )
                    }
                }
            }
        }
    }

    fun closeGachaSheet() {
        _hubGachaState.update { it.copy(isOpen = false) }
    }

    fun updateGachaMode(mode: HubGachaMode) {
        _hubGachaState.update { it.copy(mode = mode, errorMessage = null) }
    }

    fun updateGachaTemplate(templateId: String) {
        _hubGachaState.update { it.copy(selectedTemplateId = templateId) }
    }

    fun updateGachaReskinMode(reskinMode: String) {
        _hubGachaState.update { it.copy(reskinMode = reskinMode) }
    }

    fun updateGachaAttachBone(bone: String) {
        _hubGachaState.update { it.copy(attachBone = bone) }
    }

    fun updateGachaAspectRatio(ratio: String) {
        _hubGachaState.update { it.copy(aspectRatio = ratio) }
    }

    fun updateGachaPrompt(prompt: String) {
        _hubGachaState.update { it.copy(prompt = prompt, errorMessage = null) }
    }

    fun updateGachaNegativePrompt(negativePrompt: String) {
        _hubGachaState.update { it.copy(negativePrompt = negativePrompt) }
    }

    fun updateGachaAssetName(name: String) {
        _hubGachaState.update { it.copy(assetName = name) }
    }

    fun selectGachaCandidate(index: Int) {
        _hubGachaState.update { it.copy(selectedCandidateIndex = index, errorMessage = null) }
    }

    fun resetGachaJob() {
        gachaPollingJob?.cancel()
        gachaPollingJob = null
        _hubGachaState.update {
            it.copy(
                isSubmitting = false,
                isCommitting = false,
                activeJob = null,
                selectedCandidateIndex = null,
                lastCommittedAsset = null,
                errorMessage = null
            )
        }
    }

    fun cancelActiveGachaJob() {
        val jobId = _hubGachaState.value.activeJob?.jobId
        gachaPollingJob?.cancel()
        gachaPollingJob = null
        _hubGachaState.update {
            it.copy(
                isSubmitting = false,
                isCommitting = false,
                activeJob = null,
                selectedCandidateIndex = null,
                errorMessage = null
            )
        }
        if (!jobId.isNullOrBlank()) {
            viewModelScope.launch {
                val snap = preferencesRepository.getSnapshot()
                creativeHubRepository.cancelJob(snap.hubBaseUrl, snap.hubApiKey, jobId)
            }
        }
    }

    fun startGachaJob() {
        val current = _hubGachaState.value
        val prompt = current.prompt.trim()
        if (prompt.isEmpty()) {
            _hubGachaState.update { it.copy(errorMessage = "先写一句想让拾月生成的画面或换装描述吧") }
            return
        }
        if (current.isSubmitting || current.isCommitting) return

        gachaPollingJob?.cancel()
        _hubGachaState.update {
            it.copy(
                isSubmitting = true,
                errorMessage = null,
                activeJob = null,
                selectedCandidateIndex = null,
                lastCommittedAsset = null
            )
        }

        viewModelScope.launch {
            val snap = preferencesRepository.getSnapshot()
            if (!snap.hasHubConfig) {
                _hubGachaState.update {
                    it.copy(
                        isSubmitting = false,
                        errorMessage = t("请先在设置中配置 AI 创作中台地址 BASE_URL", "Please configure your AI Creative Hub BASE_URL in Settings first")
                    )
                }
                return@launch
            }
            val submitResult = when (current.mode) {
                HubGachaMode.IMAGE_DRAW -> creativeHubRepository.startImageGenerate(
                    baseUrl = snap.hubBaseUrl,
                    apiKey = snap.hubApiKey,
                    prompt = prompt,
                    negativePrompt = current.negativePrompt,
                    aspectRatio = current.aspectRatio,
                    numCandidates = 3,
                    steps = 26,
                    cfg = 6.0
                )
                HubGachaMode.VRM_RESKIN -> creativeHubRepository.startVrmReskin(
                    baseUrl = snap.hubBaseUrl,
                    apiKey = snap.hubApiKey,
                    templateId = current.selectedTemplateId,
                    prompt = prompt,
                    mode = current.reskinMode,
                    numCandidates = 3
                )
                HubGachaMode.GLB_ACCESSORY -> creativeHubRepository.startGlbGenerate(
                    baseUrl = snap.hubBaseUrl,
                    apiKey = snap.hubApiKey,
                    prompt = prompt,
                    attachBone = current.attachBone,
                    numCandidates = 3
                )
            }

            submitResult.onSuccess { initialJob ->
                _hubGachaState.update {
                    it.copy(
                        isSubmitting = false,
                        activeJob = initialJob,
                        selectedCandidateIndex = initialJob.selectedIndex ?: initialJob.candidates.firstOrNull()?.index
                    )
                }
                if (initialJob.status != "AWAITING_SELECTION" &&
                    initialJob.status != "COMPLETED" &&
                    initialJob.status != "FAILED" &&
                    initialJob.status != "CANCELLED"
                ) {
                    beginJobPolling(initialJob.jobId, expectCompletion = false)
                } else if (initialJob.status == "FAILED" || initialJob.status == "CANCELLED") {
                    _hubGachaState.update {
                        it.copy(errorMessage = initialJob.error ?: initialJob.message.ifBlank { "中台生成失败" })
                    }
                }
            }.onFailure { err ->
                _hubGachaState.update {
                    it.copy(
                        isSubmitting = false,
                        errorMessage = err.localizedMessage ?: "发起抽卡任务失败，请检查中台连接"
                    )
                }
            }
        }
    }

    fun commitSelectedCandidate() {
        val current = _hubGachaState.value
        val job = current.activeJob ?: return
        val selectedIdx = current.selectedCandidateIndex ?: job.candidates.firstOrNull()?.index ?: 0
        if (current.isCommitting) return

        val finalAssetName = current.assetName.trim().ifBlank {
            val prefix = when (current.mode) {
                HubGachaMode.IMAGE_DRAW -> "拾月立绘"
                HubGachaMode.VRM_RESKIN -> "拾月换装"
                HubGachaMode.GLB_ACCESSORY -> "拾月配件"
            }
            "${prefix}_${current.prompt.trim().take(8)}"
        }

        gachaPollingJob?.cancel()
        _hubGachaState.update { it.copy(isCommitting = true, errorMessage = null) }

        viewModelScope.launch {
            val snap = preferencesRepository.getSnapshot()
            val commitResult = creativeHubRepository.commitJobSelection(
                baseUrl = snap.hubBaseUrl,
                apiKey = snap.hubApiKey,
                jobId = job.jobId,
                selectedIndex = selectedIdx,
                assetName = finalAssetName,
                publishToApp = true
            )

            commitResult.onSuccess { updatedJob ->
                _hubGachaState.update { it.copy(activeJob = updatedJob) }
                when {
                    updatedJob.status == "COMPLETED" || updatedJob.finalAsset != null -> {
                        onGachaCommitFinished(updatedJob, finalAssetName)
                    }
                    updatedJob.status == "FAILED" || updatedJob.status == "CANCELLED" -> {
                        _hubGachaState.update {
                            it.copy(
                                isCommitting = false,
                                errorMessage = updatedJob.error ?: updatedJob.message.ifBlank { "拍板入库失败" }
                            )
                        }
                    }
                    else -> beginJobPolling(
                        jobId = updatedJob.jobId.ifBlank { job.jobId },
                        expectCompletion = true,
                        expectedAssetName = finalAssetName
                    )
                }
            }.onFailure { err ->
                _hubGachaState.update {
                    it.copy(
                        isCommitting = false,
                        errorMessage = err.localizedMessage ?: "拍板入库请求失败"
                    )
                }
            }
        }
    }

    private fun beginJobPolling(
        jobId: String,
        expectCompletion: Boolean,
        expectedAssetName: String? = null
    ) {
        gachaPollingJob?.cancel()
        gachaPollingJob = viewModelScope.launch {
            var consecutiveErrors = 0
            while (isActive) {
                delay(2000L)
                val snap = preferencesRepository.getSnapshot()
                val res = creativeHubRepository.getJobStatus(snap.hubBaseUrl, snap.hubApiKey, jobId)
                res.onSuccess { jobState ->
                    consecutiveErrors = 0
                    _hubGachaState.update { st ->
                        val autoPick = st.selectedCandidateIndex
                            ?: jobState.selectedIndex
                            ?: jobState.candidates.firstOrNull()?.index
                        st.copy(activeJob = jobState, selectedCandidateIndex = autoPick)
                    }
                    when (jobState.status) {
                        "AWAITING_SELECTION" -> if (!expectCompletion) return@launch
                        "COMPLETED" -> {
                            onGachaCommitFinished(jobState, expectedAssetName)
                            return@launch
                        }
                        "FAILED", "CANCELLED" -> {
                            _hubGachaState.update {
                                it.copy(
                                    isCommitting = false,
                                    errorMessage = jobState.error ?: jobState.message.ifBlank { "中台任务已终止 (${jobState.status})" }
                                )
                            }
                            return@launch
                        }
                    }
                }.onFailure { err ->
                    consecutiveErrors++
                    if (consecutiveErrors >= 5) {
                        _hubGachaState.update {
                            it.copy(
                                isCommitting = false,
                                errorMessage = "连续轮询失败：${err.localizedMessage ?: "网络中断"}"
                            )
                        }
                        return@launch
                    }
                }
            }
        }
    }

    private suspend fun onGachaCommitFinished(jobState: HubJobState, assetName: String?) {
        val mode = _hubGachaState.value.mode
        val committed = jobState.finalAsset
        if (mode == HubGachaMode.IMAGE_DRAW) {
            _hubGachaState.update {
                it.copy(
                    isCommitting = false,
                    activeJob = null,
                    selectedCandidateIndex = null,
                    assetName = "",
                    lastCommittedAsset = committed
                )
            }
            val displayName = committed?.name?.ifBlank { assetName } ?: assetName.orEmpty()
            showBanner("已拍板入库「$displayName」，正在刷新资产库…")
            syncHubAssetsInternal(silent = true)
        } else {
            _hubGachaState.update {
                it.copy(
                    isCommitting = false,
                    isOpen = false,
                    activeJob = null,
                    selectedCandidateIndex = null,
                    assetName = "",
                    lastCommittedAsset = committed
                )
            }
            syncHubAssetsInternal(
                silent = false,
                autoSelectAssetId = committed?.id ?: jobState.publishedAssetId,
                preferredAssetName = committed?.name ?: assetName
            )
        }
    }

    suspend fun loadHubPreviewBitmap(previewPathOrUrl: String): ImageBitmap? {
        val snap = settings.value
        return creativeHubRepository.fetchPreviewBitmap(
            baseUrl = snap.hubBaseUrl,
            apiKey = snap.hubApiKey,
            previewPathOrUrl = previewPathOrUrl
        )
    }

    override fun onCleared() {
        super.onCleared()
        gachaPollingJob?.cancel()
    }

    fun setIncludeApiKeysInBackup(include: Boolean) {
        _uiState.update { it.copy(includeApiKeysInBackup = include) }
    }

    fun testApiConnection() {
        if (_uiState.value.isTestingApi) return
        _uiState.update { it.copy(isTestingApi = true, apiTestFeedback = null, apiTestSuccess = null) }
        viewModelScope.launch {
            val result = companionCore.testConnection()
            when (result) {
                is CompanionActionResult.Success -> _uiState.update {
                    it.copy(isTestingApi = false, apiTestFeedback = result.message, apiTestSuccess = true)
                }
                is CompanionActionResult.Failure -> _uiState.update {
                    it.copy(isTestingApi = false, apiTestFeedback = result.reason, apiTestSuccess = false)
                }
            }
        }
    }

    fun exportBackupToUri(uri: Uri) {
        viewModelScope.launch {
            val includeKeys = _uiState.value.includeApiKeysInBackup
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val json = backupManager.exportToJsonString(includeApiKeys = includeKeys)
                    getApplication<Application>().contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                        out.flush()
                    } ?: error("无法写入所选文件")
                }
            }
            if (result.isSuccess) {
                showBanner("备份文件已导出，换手机或重装后可一键完整还原。")
            } else {
                showBanner("导出失败：${result.exceptionOrNull()?.localizedMessage ?: "请重试"}")
            }
        }
    }

    fun importBackupFromUri(uri: Uri) {
        viewModelScope.launch {
            val rawJsonResult = withContext(Dispatchers.IO) {
                runCatching {
                    getApplication<Application>().contentResolver.openInputStream(uri)?.use { input ->
                        BufferedReader(InputStreamReader(input, Charsets.UTF_8)).readText()
                    } ?: error("无法读取所选文件")
                }
            }
            val rawJson = rawJsonResult.getOrElse { err ->
                showBanner("读取备份失败：${err.localizedMessage ?: "文件不可读"}")
                return@launch
            }
            val restoreResult = backupManager.importFromJsonString(rawJson)
            restoreResult.onSuccess { summary ->
                showBanner(
                    "已还原 ${summary.messagesCount} 条对话、${summary.neuronsCount} 个记忆神经元、${summary.diariesCount} 篇日记"
                )
            }.onFailure { err ->
                showBanner("导入失败：${err.localizedMessage ?: "备份文件格式不正确"}")
            }
        }
    }

    private fun showBanner(msg: String) {
        _uiState.update { it.copy(bannerMessage = msg) }
    }

    private fun checkNetworkOnline(): Boolean = runCatching {
        val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE)
            as? ConnectivityManager ?: return@runCatching true
        val activeNetwork = cm.activeNetwork ?: return@runCatching false
        val capabilities = cm.getNetworkCapabilities(activeNetwork) ?: return@runCatching false
        capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }.getOrDefault(true)
}
