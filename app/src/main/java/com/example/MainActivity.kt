package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.architecture.UiFeatureRegistry
import com.example.core.brain.DateFormatters
import com.example.ui.MainViewModel
import com.example.ui.components.AmbientAuraBackground
import com.example.ui.components.CreativeHubGachaSheet
import com.example.ui.components.FloatingGlassDock
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.LocalIsEnglish
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.MemoryScreen
import com.example.ui.screens.RiverScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.AiqingShijiTheme
import com.example.ui.theme.LocalStationeryColors

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AiqingShijiApp()
        }
    }
}

@Composable
fun AiqingShijiApp(
    viewModel: MainViewModel = viewModel()
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val neurons by viewModel.neurons.collectAsStateWithLifecycle()
    val edges by viewModel.edges.collectAsStateWithLifecycle()
    val diaries by viewModel.diaries.collectAsStateWithLifecycle()
    val activeDateKeys by viewModel.activeDateKeys.collectAsStateWithLifecycle()
    val traits by viewModel.traits.collectAsStateWithLifecycle()
    val extensionSlots by viewModel.extensionSlots.collectAsStateWithLifecycle()
    val registeredAvatars by viewModel.registeredAvatars.collectAsStateWithLifecycle()
    val hubAssets by viewModel.hubAssets.collectAsStateWithLifecycle()
    val hubGachaState by viewModel.hubGachaState.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val density = LocalDensity.current
    val isImeVisible = WindowInsets.ime.getBottom(density) > 0

    // 监听回到前台：自动刷新网络状态并检查是否到点写晚间日记
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onAppForegrounded()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(uiState.bannerMessage) {
        val msg = uiState.bannerMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.dismissBanner()
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            viewModel.exportBackupToUri(uri)
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importBackupFromUri(uri)
        }
    }

    val import3DModelLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.import3DModelFromUri(uri)
        }
    }

    val neuronsById = remember(neurons) { neurons.associateBy { it.id } }
    val activeAccessory = remember(hubAssets, settings.activeAccessoryId) {
        hubAssets.firstOrNull { it.isAccessoryGlb && it.id == settings.activeAccessoryId }
    }

    val isEnglish = settings.appLanguage.isEnglish()

    CompositionLocalProvider(
        LocalAppLanguage provides settings.appLanguage,
        LocalIsEnglish provides isEnglish
    ) {
        AiqingShijiTheme(themeMode = settings.themeMode) {
        AmbientAuraBackground(
            intensity = if (uiState.isReplying) 1.2f else 1.0f
        ) {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = {
                    val colors = LocalStationeryColors.current
                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier
                            .navigationBarsPadding()
                            .padding(
                                start = 20.dp,
                                end = 20.dp,
                                bottom = if (uiState.showSettings || isImeVisible) 14.dp else 148.dp
                            )
                    ) { data ->
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = colors.glassSurface,
                            border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.35f)),
                            shadowElevation = 6.dp
                        ) {
                            Text(
                                text = data.visuals.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.inkPrimary,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                            )
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (uiState.showSettings) {
                        SettingsScreen(
                            settings = settings,
                            avatarRegistry = viewModel.avatarRegistry,
                            registeredAvatars = registeredAvatars,
                            extensionSlots = extensionSlots,
                            hubAssets = hubAssets,
                            messagesCount = messages.size,
                            neuronsCount = neurons.size,
                            edgesCount = edges.size,
                            diariesCount = diaries.size,
                            isTestingApi = uiState.isTestingApi,
                            apiTestFeedback = uiState.apiTestFeedback,
                            apiTestSuccess = uiState.apiTestSuccess,
                            isTestingHub = uiState.isTestingHub,
                            hubTestFeedback = uiState.hubTestFeedback,
                            hubTestSuccess = uiState.hubTestSuccess,
                            isSyncingHub = uiState.isSyncingHub,
                            isImporting3DModel = uiState.isImporting3DModel,
                            includeApiKeysInBackup = uiState.includeApiKeysInBackup,
                            onBack = viewModel::closeSettings,
                            onUpdateSettings = viewModel::updateSettings,
                            onApplyDeepSeekPreset = viewModel::applyDeepSeekPreset,
                            onTestApiConnection = viewModel::testApiConnection,
                            onApplyHubDefaultPreset = viewModel::applyHubDefaultPreset,
                            onTestHubConnection = viewModel::testHubConnection,
                            onSyncHubAssets = { viewModel.syncHubAssets(silent = false) },
                            onOpenGachaSheet = viewModel::openGachaSheet,
                            onToggleAccessory = viewModel::setActiveAccessoryId,
                            onThemeModeChange = viewModel::setThemeMode,
                            onAppLanguageChange = viewModel::setAppLanguage,
                            onAvatarIdChange = viewModel::setAvatarId,
                            onImport3DModelClick = {
                                import3DModelLauncher.launch(arrayOf("*/*"))
                            },
                            onDeleteImported3DModel = viewModel::deleteImported3DModel,
                            onIncludeApiKeysChange = viewModel::setIncludeApiKeysInBackup,
                            onExportBackupClick = {
                                val fileName = if (isEnglish) {
                                    "AiqingShiji_Backup_${DateFormatters.todayKey()}.json"
                                } else {
                                    "爱情拾记备份_${DateFormatters.todayKey()}.json"
                                }
                                exportLauncher.launch(fileName)
                            },
                            onImportBackupClick = {
                                importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                            }
                        )
                    } else {
                        Crossfade(
                            targetState = uiState.selectedRouteId,
                            label = "main_route_crossfade",
                            modifier = Modifier.fillMaxSize()
                        ) { routeId ->
                            when (routeId) {
                                UiFeatureRegistry.ROUTE_RIVER -> RiverScreen(
                                    diaries = diaries,
                                    activeDateKeys = activeDateKeys,
                                    allMessages = messages,
                                    companionName = settings.companionName,
                                    avatarRegistry = viewModel.avatarRegistry,
                                    avatarId = settings.avatarId,
                                    selectedDiaryDateKey = uiState.selectedDiaryDateKey,
                                    isWritingDiary = uiState.isWritingDiary,
                                    onSelectDiaryDate = viewModel::openDiaryDetail,
                                    onCloseDiaryDetail = viewModel::closeDiaryDetail,
                                    onWriteDiaryForDate = viewModel::writeDiaryForDate,
                                    onOpenSettings = viewModel::openSettings
                                )

                                UiFeatureRegistry.ROUTE_MEMORY -> MemoryScreen(
                                    companionName = settings.companionName,
                                    avatarRegistry = viewModel.avatarRegistry,
                                    avatarId = settings.avatarId,
                                    neurons = neurons,
                                    edges = edges,
                                    traits = traits,
                                    originInspection = uiState.originInspection,
                                    computeRetention = viewModel::computeNeuronRetention,
                                    onTogglePin = viewModel::toggleNeuronPin,
                                    onEditNeuron = viewModel::editNeuronFact,
                                    onDeleteNeuron = viewModel::deleteNeuron,
                                    onInspectNeuron = viewModel::inspectNeuronOrigin,
                                    onDismissOrigin = viewModel::dismissOriginInspection,
                                    onDeleteTrait = viewModel::deleteTrait,
                                    onOpenSettings = viewModel::openSettings
                                )

                                else -> ChatScreen(
                                    messages = messages,
                                    neuronsById = neuronsById,
                                    settings = settings,
                                    avatarRegistry = viewModel.avatarRegistry,
                                    activeAccessory = activeAccessory,
                                    currentMood = uiState.currentMood,
                                    speakingToken = uiState.speakingToken,
                                    isReplying = uiState.isReplying,
                                    isWritingDiary = uiState.isWritingDiary,
                                    isOnline = uiState.isOnline,
                                    isImeVisible = isImeVisible,
                                    failedMessageId = uiState.failedMessageId,
                                    originInspection = uiState.originInspection,
                                    onSendMessage = viewModel::sendMessage,
                                    onRetryFailedMessage = viewModel::retryFailedMessage,
                                    onDeleteMessage = viewModel::deleteMessage,
                                    onInspectOrigin = viewModel::inspectReferencedOrigin,
                                    onDismissOrigin = viewModel::dismissOriginInspection,
                                    onOpenGachaSheet = viewModel::openGachaSheet,
                                    onOpenSettings = viewModel::openSettings
                                )
                            }
                        }

                        // 底部单手悬浮磨砂胶囊导航栏（进入日记详情或弹出键盘时优雅隐退）
                        val showDock = uiState.selectedDiaryDateKey == null && !isImeVisible
                        AnimatedVisibility(
                            visible = showDock,
                            enter = slideInVertically { it } + fadeIn(),
                            exit = slideOutVertically { it } + fadeOut(),
                            modifier = Modifier.align(Alignment.BottomCenter)
                        ) {
                            FloatingGlassDock(
                                features = viewModel.dockFeatures,
                                selectedRouteId = uiState.selectedRouteId,
                                onSelectRoute = viewModel::selectRoute
                            )
                        }
                    }

                    // AI 创作中台 v2.0「三选一生图 / 换装」抽卡面板（聊天页与设置页均可一键唤起）
                    if (hubGachaState.isOpen) {
                        CreativeHubGachaSheet(
                            state = hubGachaState,
                            hubAssets = hubAssets,
                            isSyncingHub = uiState.isSyncingHub,
                            onDismiss = viewModel::closeGachaSheet,
                            onModeChange = viewModel::updateGachaMode,
                            onTemplateChange = viewModel::updateGachaTemplate,
                            onReskinModeChange = viewModel::updateGachaReskinMode,
                            onAttachBoneChange = viewModel::updateGachaAttachBone,
                            onAspectRatioChange = viewModel::updateGachaAspectRatio,
                            onPromptChange = viewModel::updateGachaPrompt,
                            onNegativePromptChange = viewModel::updateGachaNegativePrompt,
                            onAssetNameChange = viewModel::updateGachaAssetName,
                            onStartJob = viewModel::startGachaJob,
                            onSelectCandidate = viewModel::selectGachaCandidate,
                            onCommitSelection = viewModel::commitSelectedCandidate,
                            onCancelJob = viewModel::cancelActiveGachaJob,
                            onResetJob = viewModel::resetGachaJob,
                            onRefreshManifest = { viewModel.syncHubAssets(silent = false) },
                            loadPreviewBitmap = viewModel::loadHubPreviewBitmap
                        )
                    }
                }
            }
        }
    }
    }
}
