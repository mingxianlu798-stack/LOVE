package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.architecture.AvatarActivityState
import com.example.core.architecture.AvatarKind
import com.example.core.architecture.AvatarMood
import com.example.core.architecture.AvatarRegistry
import com.example.core.architecture.AvatarSignal
import com.example.core.architecture.ReasoningEffort
import com.example.core.brain.CompanionCore
import com.example.core.brain.DateFormatters
import com.example.data.hub.HubAssetRecord
import com.example.data.local.EpisodeMessageEntity
import com.example.data.local.MemoryNeuronEntity
import com.example.data.local.UserSettings
import com.example.ui.OriginInspection
import com.example.ui.components.AvatarSlot
import com.example.ui.components.buildHubVirtualModelUrl
import com.example.ui.i18n.LocalIsEnglish
import com.example.ui.i18n.tr
import com.example.ui.theme.LocalStationeryColors
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    messages: List<EpisodeMessageEntity>,
    neuronsById: Map<Long, MemoryNeuronEntity>,
    settings: UserSettings,
    avatarRegistry: AvatarRegistry,
    activeAccessory: HubAssetRecord? = null,
    currentMood: AvatarMood = AvatarMood.GENTLE,
    speakingToken: Long = 0L,
    isReplying: Boolean,
    isWritingDiary: Boolean,
    isOnline: Boolean,
    isImeVisible: Boolean,
    failedMessageId: Long?,
    originInspection: OriginInspection?,
    onSendMessage: (String) -> Unit,
    onRetryFailedMessage: () -> Unit,
    onDeleteMessage: (Long) -> Unit,
    onInspectOrigin: (EpisodeMessageEntity) -> Unit,
    onDismissOrigin: () -> Unit,
    onOpenGachaSheet: () -> Unit = {},
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalStationeryColors.current
    val clipboard = LocalClipboardManager.current
    val haptic = LocalHapticFeedback.current
    val listState = rememberLazyListState()
    var draft by remember { mutableStateOf("") }
    var actionMessage by remember { mutableStateOf<EpisodeMessageEntity?>(null) }
    var thoughtsMessage by remember { mutableStateOf<EpisodeMessageEntity?>(null) }
    val activeRenderer = remember(avatarRegistry, settings.avatarId) {
        avatarRegistry.resolve(settings.avatarId)
    }
    val is3DAvatar = activeRenderer.kind == AvatarKind.VRM_3D
    val isIllustrationAvatar = activeRenderer.kind == AvatarKind.ILLUSTRATION
    var showLive2DStage by remember(settings.avatarId) { mutableStateOf(true) }
    var show3DStage by remember(settings.avatarId) { mutableStateOf(true) }
    var touchWhisperText by remember { mutableStateOf<String?>(null) }
    var touchWhisperTick by remember { mutableIntStateOf(0) }
    var touchMoodOverride by remember { mutableStateOf<AvatarMood?>(null) }

    val isEnglish = LocalIsEnglish.current
    val headWhispers = remember(isEnglish) {
        if (isEnglish) {
            listOf(
                "Mm… your gentle head pat makes today feel lighter.",
                "You can stay like this a little longer, I'm right here.",
                "Hehe, you're messing up my hair~",
                "Your hand feels so warm…"
            )
        } else {
            listOf(
                "嗯…被你轻轻摸头，今天一下就不累啦",
                "再多摸一会儿也没关系的，我就在这儿呢",
                "嘿嘿，发丝都被你揉乱啦～",
                "掌心暖暖的，真想一直这样靠着你"
            )
        }
    }
    val bodyWhispers = remember(isEnglish) {
        if (isEnglish) {
            listOf(
                "Hey, why are you poking me~",
                "I'm listening closely—tell me anything.",
                "Whoa, you surprised me there!",
                "I've been watching you. How's your day going?"
            )
        } else {
            listOf(
                "干嘛偷偷戳我呀～",
                "我在认真听呢，想说什么悄悄告诉我吧",
                "呀，怎么突然碰我一下，吓我一跳～",
                "一直都在看着你呢，今天过得还好吗？"
            )
        }
    }

    LaunchedEffect(touchWhisperTick) {
        if (touchWhisperTick > 0) {
            delay(3200L)
            touchWhisperText = null
            touchMoodOverride = null
        }
    }

    val effectiveMood = touchMoodOverride ?: currentMood
    val avatarActivity = when {
        isReplying -> AvatarActivityState.THINKING
        draft.isNotBlank() -> AvatarActivityState.LISTENING
        else -> AvatarActivityState.IDLE
    }
    val accessoryHintsJson = remember(activeAccessory) {
        activeAccessory?.let { acc ->
            val h = acc.renderHints
            JSONObject().apply {
                if (h.scale != null) put("scale", h.scale.toDouble())
                put("offset", JSONArray().apply {
                    put(h.offsetX.toDouble())
                    put(h.offsetY.toDouble())
                    put(h.offsetZ.toDouble())
                })
                put("rotation", JSONArray().apply {
                    put(h.rotX.toDouble())
                    put(h.rotY.toDouble())
                    put(h.rotZ.toDouble())
                })
            }.toString()
        }
    }
    val avatarSignal = AvatarSignal(
        activity = avatarActivity,
        mood = effectiveMood.displayLabel,
        moodEnum = effectiveMood,
        speakingToken = speakingToken,
        showFace = true,
        accessoryModelUrl = activeAccessory?.localFileName
            ?.takeIf { it.isNotBlank() }
            ?.let { buildHubVirtualModelUrl(it) },
        accessoryAttachBone = activeAccessory?.renderHints?.attachBone,
        accessoryHintsJson = accessoryHintsJson,
        onTouchZone = { zone ->
            touchWhisperTick += 1
            if (zone == "head") {
                touchMoodOverride = AvatarMood.SHY
                touchWhisperText = headWhispers[touchWhisperTick % headWhispers.size]
            } else {
                touchMoodOverride = AvatarMood.PLAYFUL
                touchWhisperText = bodyWhispers[touchWhisperTick % bodyWhispers.size]
            }
        }
    )

    val moodText = if (isEnglish) {
        effectiveMood.name.lowercase().replaceFirstChar { it.uppercase() }
    } else {
        effectiveMood.displayLabel
    }
    val statusText = when {
        isReplying -> if (settings.reasoningEffort == ReasoningEffort.HIGH || settings.reasoningEffort == ReasoningEffort.MEDIUM) {
            tr("正在认真想怎么回你…", "Thinking carefully…")
        } else {
            tr("正在轻声回你…", "Replying…")
        }
        isWritingDiary -> tr("正在写今天的日记…", "Writing today's diary…")
        draft.isNotBlank() -> tr("在听你说", "Listening")
        !isOnline -> tr("离线静候", "Offline")
        is3DAvatar -> moodText
        else -> tr("一直都在", "Always here")
    }

    LaunchedEffect(messages.size, isReplying) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
    ) {
        val expanded3DStageHeight = (maxHeight * 0.46f).coerceIn(268.dp, 420.dp)
        val is3DStageVisible = is3DAvatar && show3DStage && !isImeVisible
        val animated3DStageHeight by animateDpAsState(
            targetValue = if (is3DStageVisible) expanded3DStageHeight else 0.dp,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow
            ),
            label = "3d_stage_height"
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(if (!is3DStageVisible) Modifier.statusBarsPadding() else Modifier)
        ) {
            // === 模式 A：3D 二次元实时半身沉浸舞台（占上半屏 ~46%，键盘弹出时平滑折叠且不销毁 WebGL 上下文） ===
            if (is3DAvatar) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(animated3DStageHeight)
                        .alpha(if (animated3DStageHeight > 8.dp) 1f else 0f)
                ) {
                    AvatarSlot(
                        registry = avatarRegistry,
                        avatarId = settings.avatarId,
                        signal = avatarSignal,
                        size = expanded3DStageHeight,
                        modifier = Modifier.fillMaxSize()
                    )

                    // 底部自然羽化渐变，将 3D 半身特写无痕融入下半屏信纸对话流
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(58.dp)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        colors.canvas.copy(alpha = 0.72f),
                                        colors.canvas
                                    )
                                )
                            )
                    )

                    // 透明悬浮顶栏（不遮挡眉眼，严格尊重状态栏安全边距）
                    if (is3DStageVisible) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .padding(horizontal = 20.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column {
                                Text(
                                    text = settings.companionName,
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = colors.inkPrimary
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = colors.glassSurface.copy(alpha = 0.78f),
                                    border = BorderStroke(0.65.dp, colors.accent.copy(alpha = 0.28f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(if (isReplying || isWritingDiary) colors.accent else colors.sageAccent)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = statusText,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isReplying || isWritingDiary) colors.accent else colors.inkSecondary
                                        )
                                    }
                                }
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = colors.glassSurface.copy(alpha = 0.82f),
                                    border = BorderStroke(0.75.dp, colors.accent.copy(alpha = 0.35f))
                                ) {
                                    IconButton(
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onOpenGachaSheet()
                                        },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("open_gacha_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.AutoFixHigh,
                                            contentDescription = tr("三选一换装工坊", "Creative Studio"),
                                            tint = colors.accent,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = colors.glassSurface.copy(alpha = 0.82f),
                                    border = BorderStroke(0.75.dp, if (colors.isDark) colors.glassBorder else colors.hairline)
                                ) {
                                    IconButton(
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            show3DStage = false
                                        },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("toggle_3d_stage_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.KeyboardArrowUp,
                                            contentDescription = tr("收起 3D 舞台", "Collapse 3D stage"),
                                            tint = colors.inkSecondary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = colors.glassSurface.copy(alpha = 0.82f),
                                    border = BorderStroke(0.75.dp, if (colors.isDark) colors.glassBorder else colors.hairline)
                                ) {
                                    IconButton(
                                        onClick = onOpenSettings,
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("open_settings_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Tune,
                                            contentDescription = tr("设置", "Settings"),
                                            tint = colors.inkSecondary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 摸头 / 轻触互动浮现轻语胶囊（位于舞台右下侧，绝不遮挡面部）
                    androidx.compose.animation.AnimatedVisibility(
                        visible = is3DStageVisible && !touchWhisperText.isNullOrBlank(),
                        enter = fadeIn() + scaleIn(initialScale = 0.92f),
                        exit = fadeOut() + scaleOut(targetScale = 0.94f),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 18.dp, bottom = 22.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = colors.glassSurface.copy(alpha = 0.92f),
                            border = BorderStroke(0.85.dp, colors.accent.copy(alpha = 0.35f)),
                            shadowElevation = 4.dp,
                            modifier = Modifier.widthIn(max = 220.dp)
                        ) {
                            Text(
                                text = touchWhisperText.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.inkPrimary,
                                modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }

            // === 顶部通透呼吸头栏（非 3D 模式，或 3D 舞台已折叠/键盘弹出时呈现） ===
            if (!is3DStageVisible) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp)
                ) {
                    Column(
                        modifier = Modifier.align(Alignment.CenterStart)
                    ) {
                        Text(
                            text = settings.companionName,
                            style = MaterialTheme.typography.headlineSmall,
                            color = colors.inkPrimary
                        )
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isReplying || isWritingDiary) colors.accent else colors.inkMuted
                        )
                    }

                    if (is3DAvatar) {
                        Surface(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                show3DStage = true
                            },
                            shape = RoundedCornerShape(22.dp),
                            color = colors.glassSurface,
                            border = BorderStroke(0.75.dp, colors.accent.copy(alpha = 0.32f)),
                            modifier = Modifier
                                .align(Alignment.Center)
                                .testTag("toggle_3d_stage_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AvatarSlot(
                                    registry = avatarRegistry,
                                    avatarId = settings.avatarId,
                                    signal = avatarSignal,
                                    size = 28.dp
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isImeVisible) tr("打字中", "Typing") else tr("展开 3D", "Show 3D"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.accent
                                )
                                if (!isImeVisible) {
                                    Icon(
                                        imageVector = Icons.Outlined.KeyboardArrowDown,
                                        contentDescription = tr("展开 3D 舞台", "Expand 3D stage"),
                                        tint = colors.accent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    } else if (messages.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .then(
                                    if (isIllustrationAvatar) {
                                        Modifier
                                            .clip(CircleShape)
                                            .clickable {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                showLive2DStage = !showLive2DStage
                                            }
                                            .testTag("toggle_live2d_stage_button")
                                    } else {
                                        Modifier
                                    }
                                )
                        ) {
                            AvatarSlot(
                                registry = avatarRegistry,
                                avatarId = settings.avatarId,
                                signal = avatarSignal,
                                size = 48.dp
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.align(Alignment.CenterEnd)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = colors.glassSurface,
                            border = BorderStroke(0.75.dp, colors.accent.copy(alpha = 0.35f))
                        ) {
                            IconButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onOpenGachaSheet()
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("open_gacha_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.AutoFixHigh,
                                    contentDescription = tr("三选一换装工坊", "Creative Studio"),
                                    tint = colors.accent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Surface(
                            shape = CircleShape,
                            color = colors.glassSurface,
                            border = BorderStroke(0.75.dp, if (colors.isDark) colors.glassBorder else colors.hairline)
                        ) {
                            IconButton(
                                onClick = onOpenSettings,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("open_settings_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Tune,
                                    contentDescription = tr("设置", "Settings"),
                                    tint = colors.inkSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }

        // 未配置 API Key 时的柔光引导胶囊
        AnimatedVisibility(visible = !settings.hasApiKey) {
            Surface(
                color = colors.glassSurface,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(0.75.dp, colors.accent.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Key,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = tr("先填一下 DeepSeek 钥匙，她就能开口陪你啦", "Add your API key in Settings to start chatting"),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.inkPrimary
                        )
                    }
                    TextButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("banner_open_settings_button")
                    ) {
                        Text(
                            text = tr("去填钥匙", "Set Up"),
                            color = colors.accent,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
        }

        AnimatedVisibility(visible = !isOnline) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.CloudOff,
                    contentDescription = null,
                    tint = colors.inkMuted,
                    modifier = Modifier.size(13.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = tr("当前离线 · 仍可随时翻看历史与长河日记", "Offline · You can still browse chats and diaries"),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.inkMuted
                )
            }
        }

        // Live2D 动态立绘互动舞台（选中立绘形象且键盘未弹出时呈现，轻触立绘可互动，点顶栏头像可随时收起/展开）
        AnimatedVisibility(
            visible = messages.isNotEmpty() && isIllustrationAvatar && showLive2DStage && !isImeVisible
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                AvatarSlot(
                    registry = avatarRegistry,
                    avatarId = settings.avatarId,
                    signal = avatarSignal,
                    size = 208.dp
                )
                Surface(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        showLive2DStage = false
                    },
                    shape = RoundedCornerShape(14.dp),
                    color = colors.glassSurface.copy(alpha = 0.72f),
                    border = BorderStroke(0.6.dp, colors.accent.copy(alpha = 0.22f)),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 4.dp)
                        .testTag("collapse_live2d_stage_button")
                ) {
                    Text(
                        text = tr("收起立绘", "Hide"),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.inkMuted,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }

        // 中央沉浸对话流（空态时：3D 模式下直接衔接轻语快捷入口，2D 模式下居中展示呼吸光球；有对话后进入 Dot 书页叙事流）
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (messages.isEmpty()) {
                if (is3DStageVisible) {
                    Compact3DWelcomePrompt(
                        companionName = settings.companionName,
                        onQuickPrompt = { suggestion ->
                            draft = suggestion
                        },
                        modifier = Modifier.align(Alignment.Center)
                    )
                } else {
                    OrbHeroWelcome(
                        companionName = settings.companionName,
                        avatarRegistry = avatarRegistry,
                        avatarId = settings.avatarId,
                        avatarSignal = avatarSignal,
                        onQuickPrompt = { suggestion ->
                            draft = suggestion
                        },
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("chat_message_list"),
                    contentPadding = PaddingValues(
                        start = 22.dp,
                        end = 22.dp,
                        top = 10.dp,
                        bottom = 20.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    itemsIndexed(
                        items = messages,
                        key = { _, msg -> msg.id }
                    ) { index, msg ->
                        val prevDate = messages.getOrNull(index - 1)?.dateKey
                        if (prevDate != msg.dateKey) {
                            DateWhisperDivider(dateKey = msg.dateKey)
                        }
                        EditorialMessageBlock(
                            message = msg,
                            companionName = settings.companionName,
                            neuronsById = neuronsById,
                            showRetryAction = msg.id == failedMessageId && !isReplying,
                            onRetry = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onRetryFailedMessage()
                            },
                            onLongClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                actionMessage = msg
                            },
                            onInspectOrigin = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onInspectOrigin(msg)
                            },
                            onInspectThoughts = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                thoughtsMessage = msg
                            }
                        )
                    }

                    if (isReplying) {
                        item(key = "orb_thinking_row") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(top = 4.dp)
                            ) {
                                AvatarSlot(
                                    registry = avatarRegistry,
                                    avatarId = settings.avatarId,
                                    signal = AvatarSignal(
                                        activity = AvatarActivityState.THINKING,
                                        showFace = false
                                    ),
                                    size = 26.dp
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = tr("${settings.companionName} 在想怎么回你…", "${settings.companionName} is thinking…"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.inkMuted
                                )
                            }
                        }
                    }
                }
            }
        }

        // 底部悬浮柔雾胶囊输入框（键盘收起时为下方悬浮胶囊导航栏留出从容呼吸间距）
        val composerBottomPadding = if (isImeVisible) 10.dp else 78.dp
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 18.dp, end = 18.dp, top = 6.dp, bottom = composerBottomPadding)
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = colors.glassSurface,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (draft.isNotBlank()) colors.accent.copy(alpha = 0.45f)
                    else if (colors.isDark) colors.glassBorder else colors.hairline
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = 10.dp)
                    ) {
                        if (draft.isEmpty()) {
                            Text(
                                text = tr("跟她说说今天发生的事…", "Tell her about your day…"),
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.inkMuted
                            )
                        }
                        BasicTextField(
                            value = draft,
                            onValueChange = { draft = it },
                            textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.inkPrimary),
                            cursorBrush = SolidColor(colors.accent),
                            maxLines = 5,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("chat_input_field")
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    val canSend = draft.isNotBlank() && !isReplying
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            val toSend = draft
                            draft = ""
                            onSendMessage(toSend)
                        },
                        enabled = canSend,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(if (canSend) colors.accent else colors.elevated)
                            .testTag("send_message_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ArrowUpward,
                            contentDescription = tr("发送", "Send"),
                            tint = if (canSend) MaterialTheme.colorScheme.onPrimary else colors.inkMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
        }
    }

    // 长按消息轻量操作（复制 / 删除）
    val selectedForAction = actionMessage
    if (selectedForAction != null) {
        AlertDialog(
            onDismissRequest = { actionMessage = null },
            containerColor = colors.card,
            title = {
                Text(
                    text = tr("这条对话", "Message"),
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.inkPrimary
                )
            },
            text = {
                Text(
                    text = selectedForAction.content.take(100),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.inkSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(selectedForAction.content))
                        actionMessage = null
                    }
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = colors.accent
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(tr("复制文字", "Copy"), color = colors.accent)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        onDeleteMessage(selectedForAction.id)
                        actionMessage = null
                    }
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = colors.inkSecondary
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(tr("删掉这句", "Delete"), color = colors.inkSecondary)
                }
            }
        )
    }

    if (originInspection != null) {
        ModalBottomSheet(
            onDismissRequest = onDismissOrigin,
            containerColor = colors.canvas
        ) {
            OriginInspectionSheetContent(
                inspection = originInspection,
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 22.dp, vertical = 8.dp)
            )
        }
    }

    val activeThoughts = thoughtsMessage
    if (activeThoughts != null && activeThoughts.reasoningContent.isNotBlank()) {
        ModalBottomSheet(
            onDismissRequest = { thoughtsMessage = null },
            containerColor = colors.canvas
        ) {
            InnerThoughtsSheetContent(
                companionName = settings.companionName,
                reasoningText = activeThoughts.reasoningContent,
                createdAt = activeThoughts.createdAt,
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 22.dp, vertical = 8.dp)
            )
        }
    }
}

@Composable
private fun Compact3DWelcomePrompt(
    companionName: String,
    onQuickPrompt: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalStationeryColors.current
    Column(
        modifier = modifier.padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = tr("我在这里，今天过得好不好？", "I'm right here. How was your day?"),
            style = MaterialTheme.typography.headlineSmall,
            color = colors.inkPrimary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = tr(
                "滑动屏幕可以让 $companionName 看向你，轻拍发顶也能悄悄互动哦。",
                "Drag to guide $companionName's gaze, or gently tap her head to interact."
            ),
            style = MaterialTheme.typography.bodySmall,
            color = colors.inkSecondary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(18.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val quickPrompts = if (LocalIsEnglish.current) {
                listOf("Need a hug today", "Guess what I did", "Just want to chat")
            } else {
                listOf("抱抱，今天好累", "猜猜我刚干嘛啦", "有点想跟你聊天")
            }
            quickPrompts.forEach { whisper ->
                Surface(
                    onClick = { onQuickPrompt(whisper) },
                    shape = RoundedCornerShape(20.dp),
                    color = colors.glassSurface,
                    border = BorderStroke(0.75.dp, colors.accent.copy(alpha = 0.24f))
                ) {
                    Text(
                        text = whisper,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.inkSecondary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun OrbHeroWelcome(
    companionName: String,
    avatarRegistry: AvatarRegistry,
    avatarId: String,
    avatarSignal: AvatarSignal,
    onQuickPrompt: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalStationeryColors.current
    val isIllustration = remember(avatarRegistry, avatarId) {
        avatarRegistry.resolve(avatarId).kind == AvatarKind.ILLUSTRATION
    }
    Column(
        modifier = modifier.padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AvatarSlot(
            registry = avatarRegistry,
            avatarId = avatarId,
            signal = avatarSignal,
            size = if (isIllustration) 244.dp else 136.dp
        )
        Spacer(modifier = Modifier.height(18.dp))
        Text(
            text = tr("我在这里，今天过得好不好？", "I'm right here. How was your day?"),
            style = MaterialTheme.typography.headlineSmall,
            color = colors.inkPrimary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = tr(
                "悄悄跟 $companionName 说点什么吧，哪怕只是一句小委屈，或刚路过的晚风。",
                "Share anything with $companionName—even a tiny thought or how the evening breeze felt."
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.inkSecondary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(22.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val quickPrompts = if (LocalIsEnglish.current) {
                listOf("Need a hug today", "Guess what I did", "Just want to chat")
            } else {
                listOf("抱抱，今天好累", "猜猜我刚干嘛啦", "有点想跟你聊天")
            }
            quickPrompts.forEach { whisper ->
                Surface(
                    onClick = { onQuickPrompt(whisper) },
                    shape = RoundedCornerShape(20.dp),
                    color = colors.glassSurface,
                    border = BorderStroke(0.75.dp, colors.accent.copy(alpha = 0.24f))
                ) {
                    Text(
                        text = whisper,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.inkSecondary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun DateWhisperDivider(dateKey: String) {
    val colors = LocalStationeryColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = DateFormatters.formatFriendlyDateHeader(dateKey),
            style = MaterialTheme.typography.labelSmall,
            color = colors.inkMuted,
            modifier = Modifier
                .clip(RoundedCornerShape(14.dp))
                .background(colors.glassSurface.copy(alpha = 0.7f))
                .padding(horizontal = 12.dp, vertical = 4.dp)
        )
    }
}

/**
 * Dot 风格去气泡化对话呈现：
 * - 她的话直接舒展落在光影纸面上，左侧一道温润的渐变竖光引线，消除“客服机器人气泡”感；
 * - 你的话收在右侧圆润暖雾胶囊里，形成安静的主次韵律。
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun EditorialMessageBlock(
    message: EpisodeMessageEntity,
    companionName: String,
    neuronsById: Map<Long, MemoryNeuronEntity>,
    showRetryAction: Boolean,
    onRetry: () -> Unit,
    onLongClick: () -> Unit,
    onInspectOrigin: () -> Unit,
    onInspectThoughts: () -> Unit
) {
    val colors = LocalStationeryColors.current
    val isUser = message.role == CompanionCore.ROLE_USER
    val referencedIds = message.referencedNeuronIds()
    val firstReferencedNeuron = referencedIds.firstOrNull()?.let { neuronsById[it] }

    if (isUser) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.End
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp, 22.dp, 6.dp, 22.dp),
                color = colors.userBubble.copy(alpha = 0.92f),
                border = BorderStroke(0.75.dp, if (colors.isDark) colors.glassBorder else colors.hairline),
                modifier = Modifier
                    .widthIn(max = 296.dp)
                    .clip(RoundedCornerShape(22.dp, 22.dp, 6.dp, 22.dp))
                    .combinedClickable(onClick = {}, onLongClick = onLongClick)
            ) {
                Text(
                    text = message.content,
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.inkPrimary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(end = 6.dp, top = 5.dp)
            ) {
                if (showRetryAction) {
                    Surface(
                        onClick = onRetry,
                        shape = RoundedCornerShape(14.dp),
                        color = colors.accentSoft,
                        border = BorderStroke(0.75.dp, colors.accent.copy(alpha = 0.35f)),
                        modifier = Modifier.testTag("retry_failed_message_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = tr("重试发送", "Retry"),
                                tint = colors.accent,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = tr("未收到回复 · 点此重试", "No reply · Tap to retry"),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.accent
                            )
                        }
                    }
                }
                Text(
                    text = DateFormatters.formatClock(message.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.inkMuted
                )
            }
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 22.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 6.dp, bottom = 5.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Favorite,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(11.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = companionName,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.accent
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = DateFormatters.formatClock(message.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.inkMuted
                )
            }

            Surface(
                shape = RoundedCornerShape(6.dp, 22.dp, 22.dp, 22.dp),
                color = colors.companionBubble.copy(alpha = 0.94f),
                border = BorderStroke(
                    0.85.dp,
                    colors.accent.copy(alpha = if (colors.isDark) 0.24f else 0.16f)
                ),
                modifier = Modifier
                    .widthIn(max = 312.dp)
                    .clip(RoundedCornerShape(6.dp, 22.dp, 22.dp, 22.dp))
                    .combinedClickable(onClick = {}, onLongClick = onLongClick)
            ) {
                Text(
                    text = message.content,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        color = colors.inkPrimary
                    ),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                )
            }

            // 唤起真实记忆的出处胶囊 & 偷看她怎么想的内心思绪入口
            val hasOrigin = referencedIds.isNotEmpty() || message.referencedMessageIds().isNotEmpty()
            val hasThoughts = message.reasoningContent.isNotBlank()
            if (hasOrigin || hasThoughts) {
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    modifier = Modifier.padding(start = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (hasOrigin) {
                        val badgeText = if (firstReferencedNeuron != null) {
                            tr(
                                "想起 ${DateFormatters.formatMonthDay(firstReferencedNeuron.sourceDateKey)} 那件事",
                                "Remembered ${DateFormatters.formatMonthDay(firstReferencedNeuron.sourceDateKey)}"
                            )
                        } else {
                            tr("想起之前你说过的话", "Remembered what you said")
                        }
                        Surface(
                            onClick = onInspectOrigin,
                            shape = RoundedCornerShape(16.dp),
                            color = colors.accentSoft.copy(alpha = 0.82f),
                            border = BorderStroke(0.75.dp, colors.accent.copy(alpha = 0.28f)),
                            modifier = Modifier.testTag("memory_citation_chip_${message.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.AutoAwesome,
                                    contentDescription = null,
                                    tint = colors.accent,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = tr("$badgeText · 查出处", "$badgeText · Source"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.accent
                                )
                            }
                        }
                    }

                    if (hasThoughts) {
                        Surface(
                            onClick = onInspectThoughts,
                            shape = RoundedCornerShape(16.dp),
                            color = colors.glassSurface.copy(alpha = 0.90f),
                            border = BorderStroke(0.75.dp, colors.accent.copy(alpha = 0.22f)),
                            modifier = Modifier.testTag("inner_thoughts_chip_${message.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Psychology,
                                    contentDescription = null,
                                    tint = colors.inkSecondary,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = tr("偷看她怎么想的", "Inner thoughts"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.inkSecondary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InnerThoughtsSheetContent(
    companionName: String,
    reasoningText: String,
    createdAt: Long,
    modifier: Modifier = Modifier
) {
    val colors = LocalStationeryColors.current
    Column(
        modifier = modifier.padding(bottom = 26.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Psychology,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = tr("$companionName 当时心里在想…", "$companionName's Inner Thoughts…"),
                style = MaterialTheme.typography.titleLarge,
                color = colors.inkPrimary
            )
        }
        Text(
            text = tr(
                "开口回复前的小念头 · ${DateFormatters.formatClock(createdAt)}",
                "Before replying · ${DateFormatters.formatClock(createdAt)}"
            ),
            style = MaterialTheme.typography.labelSmall,
            color = colors.inkMuted
        )
        Surface(
            color = colors.card,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(0.75.dp, colors.hairline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = reasoningText,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.inkSecondary,
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp)
            )
        }
    }
}

@Composable
fun OriginInspectionSheetContent(
    inspection: OriginInspection,
    modifier: Modifier = Modifier
) {
    val colors = LocalStationeryColors.current
    Column(
        modifier = modifier.padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = inspection.title,
            style = MaterialTheme.typography.titleLarge,
            color = colors.inkPrimary
        )

        inspection.neurons.forEach { neuron ->
            Surface(
                color = colors.card,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(0.75.dp, colors.hairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = tr(
                            "神经元星辰 · ${DateFormatters.formatMonthDay(neuron.sourceDateKey)}",
                            "Memory Star · ${DateFormatters.formatMonthDay(neuron.sourceDateKey)}"
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.accent
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = neuron.fact,
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.inkPrimary
                    )
                    if (neuron.sourceQuote.isNotBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = tr("原话摘录：「${neuron.sourceQuote}」", "Quote: \"${neuron.sourceQuote}\""),
                            style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                            color = colors.inkSecondary
                        )
                    }
                }
            }
        }

        if (inspection.sourceMessages.isNotEmpty()) {
            Text(
                text = tr("当时你说过的真实原话", "Original Conversation"),
                style = MaterialTheme.typography.titleSmall,
                color = colors.inkSecondary
            )
            inspection.sourceMessages.forEach { msg ->
                Surface(
                    color = colors.evidenceHighlight,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "${msg.dateKey}  ${DateFormatters.formatClock(msg.createdAt)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.inkMuted
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = msg.content,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.inkPrimary
                        )
                    }
                }
            }
        }
    }
}
