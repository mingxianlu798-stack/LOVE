package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.hub.HubAssetRecord
import com.example.data.hub.HubGachaMode
import com.example.data.hub.HubGachaUiState
import com.example.data.hub.HubJobCandidate
import com.example.ui.i18n.tr
import com.example.ui.theme.LocalStationeryColors

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CreativeHubGachaSheet(
    state: HubGachaUiState,
    hubAssets: List<HubAssetRecord>,
    isSyncingHub: Boolean,
    onDismiss: () -> Unit,
    onModeChange: (HubGachaMode) -> Unit,
    onTemplateChange: (String) -> Unit,
    onReskinModeChange: (String) -> Unit,
    onAttachBoneChange: (String) -> Unit,
    onAspectRatioChange: (String) -> Unit,
    onPromptChange: (String) -> Unit,
    onNegativePromptChange: (String) -> Unit,
    onAssetNameChange: (String) -> Unit,
    onStartJob: () -> Unit,
    onSelectCandidate: (Int) -> Unit,
    onCommitSelection: () -> Unit,
    onCancelJob: () -> Unit,
    onResetJob: () -> Unit,
    onRefreshManifest: () -> Unit,
    loadPreviewBitmap: suspend (String) -> ImageBitmap?
) {
    val colors = LocalStationeryColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = colors.accent,
        unfocusedBorderColor = colors.hairline,
        focusedTextColor = colors.inkPrimary,
        unfocusedTextColor = colors.inkPrimary,
        focusedLabelColor = colors.accent,
        unfocusedLabelColor = colors.inkSecondary,
        cursorColor = colors.accent
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.canvas,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 6.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 标题栏
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(colors.accentSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AutoFixHigh,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = tr("三选一生图 / 换装工坊", "Creative Studio (Pick 1 of 3)"),
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.inkPrimary
                        )
                        Text(
                            text = tr("AI 创作中台 v2.0 · 拍板入库即时同步清单", "AI Creative Hub v2.0 · Commit & instant catalog sync"),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.inkMuted
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("gacha_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = tr("关闭抽卡工坊", "Close studio"),
                        tint = colors.inkSecondary
                    )
                }
            }

            // 模式切换胶囊（默认「三选一生图」在首位）
            val activeJob = state.activeJob
            val isRunningJob = activeJob != null &&
                activeJob.status in setOf("QUEUED", "GENERATING_CANDIDATES", "RUNNING", "COMMITTING")
            val isAwaitingSelection = activeJob != null &&
                activeJob.status == "AWAITING_SELECTION" &&
                activeJob.candidates.isNotEmpty()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HubGachaMode.entries.forEach { mode ->
                    val selected = state.mode == mode
                    Surface(
                        onClick = { if (!isRunningJob && !state.isSubmitting) onModeChange(mode) },
                        shape = RoundedCornerShape(16.dp),
                        color = if (selected) colors.accentSoft else colors.card,
                        border = BorderStroke(
                            width = if (selected) 1.dp else 0.75.dp,
                            color = if (selected) colors.accent else colors.hairline
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("gacha_mode_${mode.name.lowercase()}")
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 11.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            val modeLabel = when (mode) {
                                HubGachaMode.IMAGE_DRAW -> tr("三选一生图", "Image Draw")
                                HubGachaMode.VRM_RESKIN -> tr("VRM 换装", "VRM Reskin")
                                HubGachaMode.GLB_ACCESSORY -> tr("3D 配件", "3D Accessory")
                            }
                            Text(
                                text = modeLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) colors.accent else colors.inkSecondary
                            )
                        }
                    }
                }
            }

            val modeHint = when (state.mode) {
                HubGachaMode.IMAGE_DRAW -> tr(
                    "调用 ComfyUI 生成 3 张预览图，点选满意的一张拍板入库并即时刷新资产清单。",
                    "Generates 3 preview candidates via ComfyUI; pick your favorite to commit and sync to catalog."
                )
                HubGachaMode.VRM_RESKIN -> tr(
                    "基于 VRM 素体生成 3 套换装预览，确认后自动打包新 VRM 并热切换。",
                    "Generates 3 outfit previews on a VRM template; commits a new VRM and hot-swaps it."
                )
                HubGachaMode.GLB_ACCESSORY -> tr(
                    "生成 3D 挂件并自动按骨骼挂载到 3D 伴侣身上。",
                    "Generates a 3D GLB accessory and attaches it to the selected VRM bone."
                )
            }
            Text(
                text = modeHint,
                style = MaterialTheme.typography.bodySmall,
                color = colors.inkSecondary
            )

            // 模式专属参数区
            when (state.mode) {
                HubGachaMode.IMAGE_DRAW -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = tr(
                                "画幅比例（preset: illustrious_anime · steps: 26 · cfg: 6.0）",
                                "Aspect Ratio (illustrious_anime · steps: 26 · cfg: 6.0)"
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.inkSecondary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("9:16", "3:4", "1:1", "16:9").forEach { ratio ->
                                val selected = state.aspectRatio == ratio
                                Surface(
                                    onClick = { onAspectRatioChange(ratio) },
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (selected) colors.accentSoft else colors.card,
                                    border = BorderStroke(
                                        0.75.dp,
                                        if (selected) colors.accent else colors.hairline
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("gacha_ratio_${ratio.replace(':', '_')}")
                                ) {
                                    Box(
                                        modifier = Modifier.padding(vertical = 9.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = ratio,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (selected) colors.accent else colors.inkSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                HubGachaMode.VRM_RESKIN -> {
                    val templateIds = if (state.templates.isNotEmpty()) {
                        state.templates.map { it.templateId }
                    } else {
                        listOf(HubGachaUiState.DEFAULT_VRM_TEMPLATE_ID)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "VRM 母版素体",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.inkSecondary
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            templateIds.forEach { tid ->
                                val selected = state.selectedTemplateId == tid
                                val info = state.templates.firstOrNull { it.templateId == tid }
                                Surface(
                                    onClick = { onTemplateChange(tid) },
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (selected) colors.accentSoft else colors.card,
                                    border = BorderStroke(
                                        0.75.dp,
                                        if (selected) colors.accent else colors.hairline
                                    )
                                ) {
                                    Text(
                                        text = if (info != null && !info.ready) "$tid (待就绪)" else tid,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) colors.accent else colors.inkSecondary,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                "uv_fast" to "极速贴图重绘 (uv_fast)",
                                "multiview_pro" to "多视角精绘 (multiview_pro)"
                            ).forEach { (modeKey, label) ->
                                val selected = state.reskinMode == modeKey
                                Surface(
                                    onClick = { onReskinModeChange(modeKey) },
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (selected) colors.accentSoft else colors.card,
                                    border = BorderStroke(
                                        0.75.dp,
                                        if (selected) colors.accent else colors.hairline
                                    ),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier.padding(vertical = 9.dp, horizontal = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (selected) colors.accent else colors.inkSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                HubGachaMode.GLB_ACCESSORY -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "配件挂载骨骼（attach_bone）",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.inkSecondary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                "head" to "头顶 head",
                                "chest" to "胸口 chest",
                                "rightHand" to "右手",
                                "leftHand" to "左手"
                            ).forEach { (boneKey, label) ->
                                val selected = state.attachBone == boneKey
                                Surface(
                                    onClick = { onAttachBoneChange(boneKey) },
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (selected) colors.accentSoft else colors.card,
                                    border = BorderStroke(
                                        0.75.dp,
                                        if (selected) colors.accent else colors.hairline
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("gacha_bone_$boneKey")
                                ) {
                                    Box(
                                        modifier = Modifier.padding(vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (selected) colors.accent else colors.inkSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 提示词输入 + 快捷灵感预设
            OutlinedTextField(
                value = state.prompt,
                onValueChange = onPromptChange,
                label = {
                    Text(
                        when (state.mode) {
                            HubGachaMode.IMAGE_DRAW -> tr(
                                "画面提示词 prompt（英文 Danbooru 标签或自然描述均可）",
                                "Prompt (Danbooru tags or natural description)"
                            )
                            HubGachaMode.VRM_RESKIN -> tr(
                                "换装风格描述（如：樱花和服、月夜学院风、浅金长发白裙）",
                                "Outfit style prompt (e.g., sakura kimono, pastel cardigan)"
                            )
                            HubGachaMode.GLB_ACCESSORY -> tr(
                                "3D 配件描述（如：淡粉猫耳发箍、银月发卡、毛绒小熊挂件）",
                                "3D accessory prompt (e.g., pastel cat ears, crescent hairpin)"
                            )
                        }
                    )
                },
                minLines = 2,
                maxLines = 4,
                shape = RoundedCornerShape(16.dp),
                colors = fieldColors,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("gacha_prompt_input")
            )

            if (state.mode == HubGachaMode.IMAGE_DRAW) {
                OutlinedTextField(
                    value = state.negativePrompt,
                    onValueChange = onNegativePromptChange,
                    label = { Text(tr("反向提示词 negative_prompt（可选）", "Negative Prompt (Optional)")) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("gacha_negative_prompt_input")
                )
            }

            val quickPrompts = when (state.mode) {
                HubGachaMode.IMAGE_DRAW -> listOf(
                    "1girl, solo, silver hair, cherry blossoms, gentle smile, soft pink lighting, anime portrait, masterpiece",
                    "1girl, solo, moonlight window, cozy cream cardigan, warm eyes, anime illustration, best quality",
                    "1girl, solo, pastel kimono, sakura petals, dreamy bokeh, detailed eyes, highres"
                )
                HubGachaMode.VRM_RESKIN -> listOf(
                    "粉白樱花学院风毛衣与百褶裙，温柔治愈质感",
                    "星河蓝夜空洛丽塔礼裙，银色月牙丝带"
                )
                HubGachaMode.GLB_ACCESSORY -> listOf(
                    "粉色毛绒猫耳发箍，带金色铃铛",
                    "珍珠樱花发卡，精致二次元风格"
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                quickPrompts.forEach { preset ->
                    Surface(
                        onClick = { onPromptChange(preset) },
                        shape = RoundedCornerShape(14.dp),
                        color = colors.glassSurface,
                        border = BorderStroke(0.65.dp, colors.accent.copy(alpha = 0.25f))
                    ) {
                        Text(
                            text = preset,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.inkSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            // 错误提示条
            if (!state.errorMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.accentSoft,
                    border = BorderStroke(0.75.dp, colors.accent.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = state.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.accent,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            // 刚拍板入库成功提示条
            val committed = state.lastCommittedAsset
            if (committed != null && !isRunningJob && !isAwaitingSelection) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.elevated,
                    border = BorderStroke(0.85.dp, colors.sageAccent.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = colors.sageAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = tr(
                                "已入库「${committed.name}」(${committed.format.uppercase()})，并同步至下方资产库",
                                "Committed \"${committed.name}\" (${committed.format.uppercase()}) and refreshed catalog"
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.inkPrimary
                        )
                    }
                }
            }

            // === 状态 1：每 2 秒轮询生成中 ===
            if (isRunningJob && activeJob != null) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = colors.glassSurface,
                    border = BorderStroke(0.85.dp, colors.accent.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = colors.accent
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = when (activeJob.status) {
                                        "QUEUED" -> tr("中台排队中…", "Queued on Hub…")
                                        "GENERATING_CANDIDATES" -> tr("ComfyUI 正在绘制 3 张候选图…", "ComfyUI generating 3 candidates…")
                                        "COMMITTING" -> tr("正在拍板入库并更新清单…", "Committing & updating catalog…")
                                        else -> tr("正在生成候选方案…", "Generating candidates…")
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.inkPrimary
                                )
                            }
                            Text(
                                text = "${(activeJob.progress * 100).toInt()}%",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.accent
                            )
                        }

                        if (activeJob.progress > 0f) {
                            LinearProgressIndicator(
                                progress = { activeJob.progress.coerceIn(0f, 1f) },
                                color = colors.accent,
                                trackColor = colors.accentSoft,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )
                        } else {
                            LinearProgressIndicator(
                                color = colors.accent,
                                trackColor = colors.accentSoft,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )
                        }

                        if (activeJob.message.isNotBlank()) {
                            Text(
                                text = activeJob.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.inkSecondary
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            OutlinedButton(
                                onClick = onCancelJob,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(0.75.dp, colors.hairline),
                                modifier = Modifier.testTag("gacha_cancel_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = null,
                                    tint = colors.inkSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(tr("取消废稿", "Cancel Job"), color = colors.inkSecondary)
                            }
                        }
                    }
                }
            }

            // === 状态 2：三选一候选图预览（AWAITING_SELECTION） ===
            if (isAwaitingSelection && activeJob != null) {
                val cardRatio = when (state.aspectRatio) {
                    "9:16" -> 0.58f
                    "16:9" -> 1.35f
                    "1:1" -> 1f
                    else -> 0.75f
                }
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = tr("三选一候选预览（点选拍板）", "Pick 1 of 3 Candidates"),
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.inkPrimary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Surface(
                                onClick = onCancelJob,
                                shape = RoundedCornerShape(12.dp),
                                color = colors.card,
                                border = BorderStroke(0.75.dp, colors.hairline)
                            ) {
                                Text(
                                    text = tr("废弃", "Discard"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.inkMuted,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                            Surface(
                                onClick = onResetJob,
                                shape = RoundedCornerShape(12.dp),
                                color = colors.card,
                                border = BorderStroke(0.75.dp, colors.hairline)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Refresh,
                                        contentDescription = tr("重新抽卡", "Retry"),
                                        tint = colors.inkSecondary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = tr("重抽", "Redraw"),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.inkSecondary
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        activeJob.candidates.take(3).forEach { candidate ->
                            CandidatePreviewCard(
                                candidate = candidate,
                                previewAspectRatio = if (state.mode == HubGachaMode.IMAGE_DRAW) cardRatio else 0.78f,
                                isSelected = state.selectedCandidateIndex == candidate.index,
                                onSelect = { onSelectCandidate(candidate.index) },
                                loadPreviewBitmap = loadPreviewBitmap,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    OutlinedTextField(
                        value = state.assetName,
                        onValueChange = onAssetNameChange,
                        label = { Text(tr("入库资产名称 asset_name（可选）", "Asset Name (Optional)")) },
                        placeholder = { Text(tr("例如：樱花树下拾月", "e.g., Sakura Portrait")) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("gacha_asset_name_input")
                    )

                    Button(
                        onClick = onCommitSelection,
                        enabled = !state.isCommitting && state.selectedCandidateIndex != null,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accent,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("gacha_commit_button")
                    ) {
                        if (state.isCommitting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(tr("正在拍板入库并刷新清单…", "Committing & syncing catalog…"))
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                when (state.mode) {
                                    HubGachaMode.IMAGE_DRAW -> tr("拍板入库并刷新资产库", "Commit & Sync to Catalog")
                                    HubGachaMode.VRM_RESKIN -> tr("确认定稿并热切换新造型", "Commit & Hot-Swap VRM")
                                    HubGachaMode.GLB_ACCESSORY -> tr("确认定稿并自动挂载配件", "Commit & Equip Accessory")
                                }
                            )
                        }
                    }
                }
            }

            // === 状态 0：初始发起抽卡按钮 ===
            if (!isRunningJob && !isAwaitingSelection) {
                Button(
                    onClick = onStartJob,
                    enabled = !state.isSubmitting && state.prompt.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("gacha_start_button")
                ) {
                    if (state.isSubmitting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(tr("正在提交到 AI 创作中台…", "Submitting to Creative Hub…"))
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.AutoFixHigh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            if (state.mode == HubGachaMode.IMAGE_DRAW) tr("开始三选一生图", "Generate 3 Candidates")
                            else tr("开始三选一抽卡生成", "Start 3-Option Generation")
                        )
                    }
                }
            }

            // === 已入库资产库（来自 GET /v1/catalog/manifest.json） ===
            HorizontalDivider(thickness = 0.75.dp, color = colors.hairline)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = tr("已入库资产清单（${hubAssets.size}）", "Catalog Assets (${hubAssets.size})"),
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.inkPrimary
                )
                Surface(
                    onClick = { if (!isSyncingHub) onRefreshManifest() },
                    shape = RoundedCornerShape(12.dp),
                    color = colors.card,
                    border = BorderStroke(0.75.dp, colors.hairline),
                    modifier = Modifier.testTag("gacha_refresh_manifest_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isSyncingHub) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(13.dp),
                                strokeWidth = 1.8.dp,
                                color = colors.accent
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.Sync,
                                contentDescription = tr("刷新资产清单", "Refresh catalog"),
                                tint = colors.accent,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isSyncingHub) tr("刷新中…", "Refreshing…") else tr("刷新清单", "Refresh"),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.accent
                        )
                    }
                }
            }

            if (hubAssets.isEmpty()) {
                Text(
                    text = tr(
                        "资产库暂无作品，生成并拍板入库后会实时出现在这里。",
                        "No catalog assets yet. Committed generations will appear here."
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkMuted
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    hubAssets.reversed().take(12).forEach { asset ->
                        ManifestAssetThumbCard(
                            asset = asset,
                            loadPreviewBitmap = loadPreviewBitmap
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CandidatePreviewCard(
    candidate: HubJobCandidate,
    previewAspectRatio: Float,
    isSelected: Boolean,
    onSelect: () -> Unit,
    loadPreviewBitmap: suspend (String) -> ImageBitmap?,
    modifier: Modifier = Modifier
) {
    val colors = LocalStationeryColors.current
    val bitmap by produceState<ImageBitmap?>(initialValue = null, key1 = candidate.previewUrl) {
        value = loadPreviewBitmap(candidate.previewUrl)
    }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(if (isSelected) colors.accentSoft else colors.card)
            .border(
                width = if (isSelected) 2.dp else 0.75.dp,
                color = if (isSelected) colors.accent else colors.hairline,
                shape = RoundedCornerShape(18.dp)
            )
            .clickable(onClick = onSelect)
            .testTag("gacha_candidate_${candidate.index}")
            .padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(previewAspectRatio)
                .clip(RoundedCornerShape(13.dp))
                .background(colors.elevated),
            contentAlignment = Alignment.Center
        ) {
            val loaded = bitmap
            if (loaded != null) {
                Image(
                    bitmap = loaded,
                    contentDescription = candidate.label,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = colors.accent
                )
            }
            if (isSelected) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = "已选中",
                    tint = colors.accent,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(22.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = candidate.label.ifBlank { "方案 ${candidate.index + 1}" },
            style = MaterialTheme.typography.labelSmall,
            color = if (isSelected) colors.accent else colors.inkSecondary,
            maxLines = 1
        )
        if (candidate.width > 0 && candidate.height > 0) {
            Text(
                text = "${candidate.width}×${candidate.height}",
                style = MaterialTheme.typography.labelSmall,
                color = colors.inkMuted,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ManifestAssetThumbCard(
    asset: HubAssetRecord,
    loadPreviewBitmap: suspend (String) -> ImageBitmap?
) {
    val colors = LocalStationeryColors.current
    val previewUrl = asset.displayPreviewUrl
    val bitmap by produceState<ImageBitmap?>(initialValue = null, key1 = previewUrl) {
        value = if (!previewUrl.isNullOrBlank()) loadPreviewBitmap(previewUrl) else null
    }

    Column(
        modifier = Modifier
            .width(96.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(colors.card)
            .border(0.75.dp, colors.hairline, RoundedCornerShape(16.dp))
            .padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(112.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(colors.elevated),
            contentAlignment = Alignment.Center
        ) {
            val img = bitmap
            if (img != null) {
                Image(
                    bitmap = img,
                    contentDescription = asset.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Text(
                    text = asset.format.uppercase().ifBlank { "ASSET" },
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.accent
                )
            }
        }
        Spacer(modifier = Modifier.height(5.dp))
        Text(
            text = asset.name,
            style = MaterialTheme.typography.labelSmall,
            color = colors.inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
