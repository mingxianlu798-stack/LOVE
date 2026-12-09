package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.architecture.AvatarActivityState
import com.example.core.architecture.AvatarRegistry
import com.example.core.architecture.AvatarRenderer
import com.example.core.architecture.AvatarSignal
import com.example.core.architecture.ExtensionSlotInfo
import com.example.core.architecture.ReasoningEffort
import com.example.data.hub.HubAssetRecord
import com.example.data.local.UserSettings
import com.example.ui.components.AvatarSlot
import com.example.ui.components.ThreeVrm3DAvatarRenderer
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.tr
import com.example.ui.theme.LocalStationeryColors
import com.example.ui.theme.ThemeMode

@Composable
fun SettingsScreen(
    settings: UserSettings,
    avatarRegistry: AvatarRegistry,
    registeredAvatars: List<AvatarRenderer>,
    extensionSlots: List<ExtensionSlotInfo>,
    hubAssets: List<HubAssetRecord>,
    messagesCount: Int,
    neuronsCount: Int,
    edgesCount: Int,
    diariesCount: Int,
    isTestingApi: Boolean,
    apiTestFeedback: String?,
    apiTestSuccess: Boolean?,
    isTestingHub: Boolean,
    hubTestFeedback: String?,
    hubTestSuccess: Boolean?,
    isSyncingHub: Boolean,
    isImporting3DModel: Boolean,
    includeApiKeysInBackup: Boolean,
    onBack: () -> Unit,
    onUpdateSettings: ((UserSettings) -> UserSettings) -> Unit,
    onApplyDeepSeekPreset: () -> Unit,
    onTestApiConnection: () -> Unit,
    onApplyHubDefaultPreset: () -> Unit,
    onTestHubConnection: () -> Unit,
    onSyncHubAssets: () -> Unit,
    onOpenGachaSheet: () -> Unit,
    onToggleAccessory: (String) -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onAppLanguageChange: (AppLanguage) -> Unit,
    onAvatarIdChange: (String) -> Unit,
    onImport3DModelClick: () -> Unit,
    onDeleteImported3DModel: (String) -> Unit,
    onIncludeApiKeysChange: (Boolean) -> Unit,
    onExportBackupClick: () -> Unit,
    onImportBackupClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val colors = LocalStationeryColors.current

    var companionName by remember(settings.companionName) { mutableStateOf(settings.companionName) }
    var userNickname by remember(settings.userNickname) { mutableStateOf(settings.userNickname) }
    var apiKey by remember(settings.apiKey) { mutableStateOf(settings.apiKey) }
    var baseUrl by remember(settings.baseUrl) { mutableStateOf(settings.baseUrl) }
    var modelName by remember(settings.modelName) { mutableStateOf(settings.modelName) }
    var showApiKey by remember { mutableStateOf(false) }
    var hubBaseUrl by remember(settings.hubBaseUrl) { mutableStateOf(settings.hubBaseUrl) }
    var hubApiKey by remember(settings.hubApiKey) { mutableStateOf(settings.hubApiKey) }
    var showHubApiKey by remember { mutableStateOf(false) }
    var showVisionSlot by remember { mutableStateOf(false) }
    var visionBaseUrl by remember(settings.visionBaseUrl) { mutableStateOf(settings.visionBaseUrl) }
    var visionModelName by remember(settings.visionModelName) { mutableStateOf(settings.visionModelName) }
    var visionApiKey by remember(settings.visionApiKey) { mutableStateOf(settings.visionApiKey) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = colors.accent,
        unfocusedBorderColor = colors.hairline,
        focusedTextColor = colors.inkPrimary,
        unfocusedTextColor = colors.inkPrimary,
        focusedLabelColor = colors.accent,
        unfocusedLabelColor = colors.inkSecondary,
        cursorColor = colors.accent
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = colors.glassSurface,
                border = BorderStroke(0.75.dp, if (colors.isDark) colors.glassBorder else colors.hairline)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("settings_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = tr("返回", "Back"),
                        tint = colors.inkPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = tr("温柔设置", "Settings"),
                style = MaterialTheme.typography.headlineSmall,
                color = colors.inkPrimary
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            item(key = "section_language") {
                SettingsGlassCard(title = tr("界面语言 / Language", "Language / 界面语言")) {
                    Text(
                        text = tr(
                            "即时切换简体中文与英文界面，无需重启，不会中断 3D 舞台与对话。",
                            "Switch instantly between Chinese and English without restarting or interrupting the 3D stage."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.inkSecondary
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            AppLanguage.SYSTEM to tr("跟随系统", "System"),
                            AppLanguage.ZH to "简体中文",
                            AppLanguage.EN to "English"
                        ).forEach { (lang, label) ->
                            val selected = settings.appLanguage == lang
                            Surface(
                                onClick = { onAppLanguageChange(lang) },
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) colors.accentSoft else colors.card,
                                border = BorderStroke(
                                    width = if (selected) 1.dp else 0.75.dp,
                                    color = if (selected) colors.accent else colors.hairline
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("language_option_${lang.name.lowercase()}")
                            ) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) colors.accent else colors.inkSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "section_llm") {
                SettingsGlassCard(title = tr("大模型连接（默认 DeepSeek）", "LLM Connection (Default: DeepSeek)")) {
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = {
                            apiKey = it
                            onUpdateSettings { s -> s.copy(apiKey = it) }
                        },
                        label = { Text(tr("API Key（只留在你手机本地）", "API Key (stored locally on device)")) },
                        placeholder = { Text("sk-...") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showApiKey = !showApiKey }) {
                                Icon(
                                    imageVector = if (showApiKey) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    contentDescription = if (showApiKey) tr("隐藏密钥", "Hide API key") else tr("显示密钥", "Show API key"),
                                    tint = colors.inkSecondary
                                )
                            }
                        },
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("api_key_input")
                    )

                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = baseUrl,
                        onValueChange = {
                            baseUrl = it
                            onUpdateSettings { s -> s.copy(baseUrl = it) }
                        },
                        label = { Text(tr("接口地址 Base URL", "Endpoint Base URL")) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = modelName,
                        onValueChange = {
                            modelName = it
                            onUpdateSettings { s -> s.copy(modelName = it) }
                        },
                        label = { Text(tr("模型名称", "Model Name")) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = tr("思考程度（对话与日记生效）", "Reasoning Effort (Chat & Diary)"),
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.inkPrimary
                        )
                        Text(
                            text = tr("默认最高", "Default: High"),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.accent
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ReasoningEffort.entries.forEach { effort ->
                            val selected = settings.reasoningEffort == effort
                            val effortLabel = when (effort) {
                                ReasoningEffort.OFF -> tr("关闭", "Off")
                                ReasoningEffort.LOW -> tr("轻思考", "Low")
                                ReasoningEffort.MEDIUM -> tr("均衡", "Medium")
                                ReasoningEffort.HIGH -> tr("深度思考", "High")
                            }
                            Surface(
                                onClick = { onUpdateSettings { s -> s.copy(reasoningEffort = effort) } },
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) colors.accentSoft else colors.card,
                                border = BorderStroke(
                                    width = if (selected) 1.dp else 0.75.dp,
                                    color = if (selected) colors.accent else colors.hairline
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("reasoning_effort_${effort.name.lowercase()}")
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = effortLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) colors.accent else colors.inkSecondary
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    val effortHint = when (settings.reasoningEffort) {
                        ReasoningEffort.OFF -> tr(
                            "直接快聊，不启用深度推理，响应最快。",
                            "Fast direct replies without extended reasoning."
                        )
                        ReasoningEffort.LOW -> tr(
                            "轻度思考，在速度与细腻共情间偏向快捷。",
                            "Light reasoning balancing speed and empathy."
                        )
                        ReasoningEffort.MEDIUM -> tr(
                            "适度思考后再开口，兼顾记忆准确与回复节奏。",
                            "Moderate reasoning for accurate recall and natural pace."
                        )
                        ReasoningEffort.HIGH -> tr(
                            "默认最高档：优先深度思考，共情、记忆关联与日记最走心，并可点开查看她的内心思绪。",
                            "Deepest reasoning for heartfelt empathy, memory links, and expandable inner thoughts."
                        )
                    }
                    Text(
                        text = effortHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.inkMuted
                    )

                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = onTestApiConnection,
                            enabled = !isTestingApi,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.accent,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("test_api_button")
                        ) {
                            if (isTestingApi) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            Text(
                                if (isTestingApi) tr("正在测试…", "Testing…")
                                else tr("测一下通不通", "Test Connection")
                            )
                        }

                        TextButton(onClick = onApplyDeepSeekPreset) {
                            Text(tr("恢复默认", "Reset"), color = colors.inkSecondary)
                        }
                    }

                    if (!apiTestFeedback.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            color = if (apiTestSuccess == true) colors.elevated else colors.accentSoft,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = apiTestFeedback,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (apiTestSuccess == true) colors.sageAccent else colors.accent,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(thickness = 0.75.dp, color = colors.hairline)
                    TextButton(
                        onClick = { showVisionSlot = !showVisionSlot },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = tr(
                                    "预留：多模态视觉模型槽位（未来接眼镜/相机）",
                                    "Reserved: Multimodal Vision Slot (Camera / Glasses)"
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.inkSecondary,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = if (showVisionSlot) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                contentDescription = null,
                                tint = colors.inkSecondary
                            )
                        }
                    }
                    AnimatedVisibility(visible = showVisionSlot) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = tr(
                                    "现在不用填。以后接入手机摄像头或智能眼镜一起看世界时，可在这里挂接支持看图的模型，文字陪伴继续走 DeepSeek。",
                                    "Optional for now. Attach a vision-capable model here when enabling camera or smart glasses later."
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.inkMuted
                            )
                            OutlinedTextField(
                                value = visionBaseUrl,
                                onValueChange = {
                                    visionBaseUrl = it
                                    onUpdateSettings { s -> s.copy(visionBaseUrl = it) }
                                },
                                label = { Text(tr("视觉接口 Base URL（可选）", "Vision Base URL (Optional)")) },
                                singleLine = true,
                                shape = RoundedCornerShape(16.dp),
                                colors = fieldColors,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = visionModelName,
                                onValueChange = {
                                    visionModelName = it
                                    onUpdateSettings { s -> s.copy(visionModelName = it) }
                                },
                                label = { Text(tr("视觉模型名称（如 qwen-vl / gpt-4o）", "Vision Model (e.g., qwen-vl / gpt-4o)")) },
                                singleLine = true,
                                shape = RoundedCornerShape(16.dp),
                                colors = fieldColors,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = visionApiKey,
                                onValueChange = {
                                    visionApiKey = it
                                    onUpdateSettings { s -> s.copy(visionApiKey = it) }
                                },
                                label = { Text(tr("视觉模型 Key（可选）", "Vision API Key (Optional)")) },
                                singleLine = true,
                                shape = RoundedCornerShape(16.dp),
                                visualTransformation = PasswordVisualTransformation(),
                                colors = fieldColors,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            item(key = "section_creative_hub") {
                val syncedImageCount = hubAssets.count { it.isImageAsset }
                val syncedVrmCount = hubAssets.count { it.isVrmCompanion }
                val syncedAccessories = hubAssets.filter { it.isAccessoryGlb }
                SettingsGlassCard(title = tr("AI 创作中台 v2.0（生图 · 3D 热加载）", "AI Creative Hub v2.0 (Image & 3D Sync)")) {
                    Text(
                        text = tr(
                            "可随时填写你自建的 AI 创作中台地址（自动去除末尾斜杠）与 Bearer Token；同步后的 3D 模型会自动离线缓存，生图作品可即时刷新展示。",
                            "Enter your self-hosted AI Creative Hub Base URL (trailing slash trimmed automatically) and Bearer Token. Synced 3D models are cached offline."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.inkSecondary
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = hubBaseUrl,
                        onValueChange = {
                            hubBaseUrl = it
                            onUpdateSettings { s -> s.copy(hubBaseUrl = it.trim().trimEnd('/')) }
                        },
                        label = { Text(tr("中台地址 BASE_URL", "Hub BASE_URL")) },
                        placeholder = { Text("https://your-hub-endpoint.example.com") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("hub_base_url_input")
                    )

                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = hubApiKey,
                        onValueChange = {
                            hubApiKey = it
                            onUpdateSettings { s -> s.copy(hubApiKey = it.trim()) }
                        },
                        label = { Text(tr("Bearer API_KEY", "Bearer API Token")) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        visualTransformation = if (showHubApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showHubApiKey = !showHubApiKey }) {
                                Icon(
                                    imageVector = if (showHubApiKey) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    contentDescription = if (showHubApiKey) tr("隐藏中台密钥", "Hide hub token") else tr("显示中台密钥", "Show hub token"),
                                    tint = colors.inkSecondary
                                )
                            }
                        },
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("hub_api_key_input")
                    )

                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = onSyncHubAssets,
                            enabled = !isSyncingHub,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.accent,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .weight(1.2f)
                                .height(48.dp)
                                .testTag("hub_sync_button")
                        ) {
                            if (isSyncingHub) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(tr("同步中…", "Syncing…"))
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.Sync,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(tr("同步资产", "Sync"))
                            }
                        }

                        OutlinedButton(
                            onClick = onTestHubConnection,
                            enabled = !isTestingHub,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("hub_test_button")
                        ) {
                            if (isTestingHub) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(15.dp),
                                    strokeWidth = 2.dp,
                                    color = colors.accent
                                )
                            } else {
                                Text(tr("测中台", "Health"), color = colors.accent)
                            }
                        }

                        TextButton(onClick = onApplyHubDefaultPreset) {
                            Text(tr("清空", "Clear"), color = colors.inkSecondary)
                        }
                    }

                    if (!hubTestFeedback.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            color = if (hubTestSuccess == true) colors.elevated else colors.accentSoft,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = hubTestFeedback,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (hubTestSuccess == true) colors.sageAccent else colors.accent,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onOpenGachaSheet,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, colors.accent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("open_gacha_from_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AutoFixHigh,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            tr("打开「三选一生图 / 换装」抽卡工坊", "Open Creative Studio (Pick-1-of-3)"),
                            color = colors.accent
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = tr(
                            "已同步中台清单：$syncedImageCount 张生图作品 · $syncedVrmCount 套 VRM 伴侣 · ${syncedAccessories.size} 个 3D 配件",
                            "Synced catalog: $syncedImageCount images · $syncedVrmCount VRM avatars · ${syncedAccessories.size} 3D accessories"
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.inkMuted
                    )

                    if (syncedAccessories.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        HorizontalDivider(thickness = 0.75.dp, color = colors.hairline)
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = tr("3D 骨骼配件挂载（accessory_glb）", "3D Bone Accessories (accessory_glb)"),
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.inkPrimary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            syncedAccessories.forEach { acc ->
                                val equipped = settings.activeAccessoryId == acc.id
                                val boneLabel = acc.renderHints.attachBone ?: "head"
                                Surface(
                                    onClick = { onToggleAccessory(acc.id) },
                                    shape = RoundedCornerShape(16.dp),
                                    color = if (equipped) colors.accentSoft else colors.card,
                                    border = BorderStroke(
                                        width = if (equipped) 1.dp else 0.75.dp,
                                        color = if (equipped) colors.accent else colors.hairline
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("accessory_item_${acc.id}")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = acc.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = if (equipped) colors.accent else colors.inkPrimary
                                            )
                                            Text(
                                                text = tr(
                                                    "挂载骨骼：$boneLabel · 离线 GLB",
                                                    "Attach bone: $boneLabel · Offline GLB"
                                                ),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.inkMuted
                                            )
                                        }
                                        Text(
                                            text = if (equipped) tr("佩戴中 · 点击卸下", "Equipped · Tap to remove")
                                            else tr("点击挂载", "Tap to equip"),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (equipped) colors.accent else colors.inkSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item(key = "section_persona") {
                SettingsGlassCard(title = tr("她的名字与轻度口吻", "Companion Name & Tone")) {
                    OutlinedTextField(
                        value = companionName,
                        onValueChange = {
                            companionName = it
                            onUpdateSettings { s -> s.copy(companionName = it) }
                        },
                        label = { Text(tr("她的名字", "Companion Name")) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("companion_name_input")
                    )

                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = userNickname,
                        onValueChange = {
                            userNickname = it
                            onUpdateSettings { s -> s.copy(userNickname = it) }
                        },
                        label = { Text(tr("你希望她怎么称呼你（可留空）", "Your Nickname (Optional)")) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(14.dp))
                    ToneSliderRow(
                        leftLabel = tr("简短利落", "Concise"),
                        rightLabel = tr("细腻多聊两句", "Warm & Detailed"),
                        value = settings.warmthDetail,
                        onValueChange = { v -> onUpdateSettings { it.copy(warmthDetail = v) } }
                    )
                    ToneSliderRow(
                        leftLabel = tr("柔软哄人", "Gentle & Soft"),
                        rightLabel = tr("直率爱打趣", "Playful & Candid"),
                        value = settings.directness,
                        onValueChange = { v -> onUpdateSettings { it.copy(directness = v) } }
                    )
                    ToneSliderRow(
                        leftLabel = tr("安静顺着聊", "Quiet Listener"),
                        rightLabel = tr("爱发表小看法", "Expressive"),
                        value = settings.opinionated,
                        onValueChange = { v -> onUpdateSettings { it.copy(opinionated = v) } }
                    )
                }
            }

            item(key = "section_diary_theme") {
                SettingsGlassCard(title = tr("晚间日记与光影氛围", "Evening Diary & Theme")) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tr("每晚到点打开自动写日记", "Auto-Write Evening Diary"),
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.inkPrimary
                            )
                            Text(
                                text = tr(
                                    "晚上 ${settings.diaryHour}:00 后打开应用自动整理今天",
                                    "Auto-summarize the day when opening after ${settings.diaryHour}:00"
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.inkSecondary
                            )
                        }
                        Switch(
                            checked = settings.autoDiaryEnabled,
                            onCheckedChange = { enabled ->
                                onUpdateSettings { it.copy(autoDiaryEnabled = enabled) }
                            }
                        )
                    }

                    if (settings.autoDiaryEnabled) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(20, 21, 22, 23).forEach { hour ->
                                val selected = settings.diaryHour == hour
                                Surface(
                                    onClick = { onUpdateSettings { it.copy(diaryHour = hour) } },
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (selected) colors.accentSoft else colors.card,
                                    border = BorderStroke(
                                        0.75.dp,
                                        if (selected) colors.accent else colors.hairline
                                    ),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier.padding(vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "${hour}:00",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (selected) colors.accent else colors.inkSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    HorizontalDivider(thickness = 0.75.dp, color = colors.hairline)
                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = tr("界面日夜光影", "Appearance"),
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.inkPrimary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            ThemeMode.SYSTEM to tr("日夜自适应", "System"),
                            ThemeMode.LIGHT to tr("樱花粉白", "Sakura Light"),
                            ThemeMode.DARK to tr("丝绒夜梅", "Velvet Dark")
                        ).forEach { (mode, label) ->
                            val selected = settings.themeMode == mode
                            Surface(
                                onClick = { onThemeModeChange(mode) },
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) colors.accentSoft else colors.card,
                                border = BorderStroke(
                                    0.75.dp,
                                    if (selected) colors.accent else colors.hairline
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) colors.accent else colors.inkSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "section_avatar_picker") {
                SettingsGlassCard(
                    title = tr(
                        "${settings.companionName}的 3D 与多形态形象（热插拔）",
                        "${settings.companionName}'s 3D & Avatar Forms"
                    )
                ) {
                    Text(
                        text = tr(
                            "已接入 100% 离线 3D 二次元实时渲染底座（Three.js + three-vrm），原生支持标准 .vrm 骨骼表情、发丝物理与通用 .glb 模型；你也可以随时导入自己的 .vrm / .glb 文件持久化换装。",
                            "Powered by a 100% offline 3D real-time engine (Three.js + three-vrm) with VRM expressions, SpringBone hair physics, and GLB support. Import your own .vrm / .glb files anytime."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.inkSecondary
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        registeredAvatars.chunked(2).forEach { rowRenderers ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                rowRenderers.forEach { renderer ->
                                    val selected = settings.avatarId == renderer.id
                                    val imported3D = renderer as? ThreeVrm3DAvatarRenderer
                                    val isRemovable = imported3D?.isUserImported == true
                                    Surface(
                                        onClick = { onAvatarIdChange(renderer.id) },
                                        shape = RoundedCornerShape(20.dp),
                                        color = if (selected) colors.accentSoft else colors.card,
                                        border = BorderStroke(
                                            width = if (selected) 1.25.dp else 0.75.dp,
                                            color = if (selected) colors.accent else colors.hairline
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("avatar_option_${renderer.id}")
                                    ) {
                                        Box(modifier = Modifier.fillMaxWidth()) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 10.dp, vertical = 12.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally
                                            ) {
                                                AvatarSlot(
                                                    registry = avatarRegistry,
                                                    avatarId = renderer.id,
                                                    signal = AvatarSignal(
                                                        activity = if (selected) AvatarActivityState.LISTENING else AvatarActivityState.IDLE,
                                                        showFace = true
                                                    ),
                                                    size = 68.dp
                                                )
                                                Spacer(modifier = Modifier.height(8.dp))
                                                Text(
                                                    text = renderer.displayName,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = if (selected) colors.accent else colors.inkPrimary,
                                                    maxLines = 1
                                                )
                                                Spacer(modifier = Modifier.height(2.dp))
                                                val subtitle = when {
                                                    selected -> tr("当前形象", "Active")
                                                    imported3D != null -> tr(
                                                        "3D ${imported3D.formatBadge} · ${imported3D.assetOrigin.badgeLabel}",
                                                        "3D ${imported3D.formatBadge}"
                                                    )
                                                    else -> tr(renderer.kind.displayName, renderer.kind.name)
                                                }
                                                Text(
                                                    text = subtitle,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (selected) colors.accent else colors.inkMuted,
                                                    maxLines = 1
                                                )
                                            }
                                            if (isRemovable) {
                                                IconButton(
                                                    onClick = { onDeleteImported3DModel(renderer.id) },
                                                    modifier = Modifier
                                                        .align(Alignment.TopEnd)
                                                        .size(40.dp)
                                                        .testTag("delete_avatar_${renderer.id}")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Outlined.DeleteOutline,
                                                        contentDescription = tr("移除导入的 3D 模型", "Remove imported 3D model"),
                                                        tint = colors.inkMuted,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                if (rowRenderers.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    OutlinedButton(
                        onClick = onImport3DModelClick,
                        enabled = !isImporting3DModel,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("import_3d_model_button")
                    ) {
                        if (isImporting3DModel) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = colors.accent,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                tr("正在校验并持久化导入 3D 模型…", "Validating & importing 3D model…"),
                                color = colors.accent
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.FileOpen,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                tr("导入外部 3D 模型（.vrm / .glb）", "Import 3D Model (.vrm / .glb)"),
                                color = colors.accent
                            )
                        }
                    }
                }
            }

            item(key = "section_extensions") {
                SettingsGlassCard(title = tr("一核多肢架构插槽（低成本扩展就绪）", "Modular Extension Slots")) {
                    Text(
                        text = tr(
                            "核心记忆大脑与形象渲染、界面导航、音视频通话、感官输入、桌面显现及大模型完全解耦，未来加界面、换形象或接视频通话像“长手脚”一样直接挂载即可。",
                            "The core memory engine is decoupled from avatar rendering, UI navigation, voice/video calls, sensors, and LLM providers for clean extensibility."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.inkSecondary
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        extensionSlots.forEach { slot ->
                            Surface(
                                color = colors.card.copy(alpha = 0.75f),
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(0.75.dp, colors.hairline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Box(
                                                modifier = Modifier
                                                    .size(7.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (slot.isActive) colors.sageAccent else colors.accent
                                                    )
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = slot.title,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = colors.inkPrimary
                                            )
                                        }
                                        Text(
                                            text = if (slot.isActive) tr(slot.statusLabel, "Active") else tr(slot.statusLabel, "Ready"),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (slot.isActive) colors.sageAccent else colors.accent
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = slot.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.inkSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "section_backup") {
                SettingsGlassCard(title = tr("本机数据与一键迁移（零账号 · 零云端）", "Local Data & Backup (100% On-Device)")) {
                    Text(
                        text = tr(
                            "当前本机共有 $messagesCount 条原话、$neuronsCount 颗记忆星辰、$edgesCount 条联想突触、$diariesCount 篇真实日记。全部数据只留在你的手机里。",
                            "Stored locally: $messagesCount messages · $neuronsCount memory stars · $edgesCount synapse links · $diariesCount diaries. All data stays on your device."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.inkSecondary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = tr("导出备份时包含 API Key（默认关闭更安全）", "Include API keys in backup export (off by default)"),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.inkPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = includeApiKeysInBackup,
                            onCheckedChange = onIncludeApiKeysChange
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onExportBackupClick,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.accent,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("export_backup_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CloudUpload,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(tr("一键导出", "Export"))
                        }

                        OutlinedButton(
                            onClick = onImportBackupClick,
                            border = BorderStroke(1.dp, colors.accent),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("import_backup_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CloudDownload,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(tr("导入还原", "Import"), color = colors.accent)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsGlassCard(
    title: String,
    content: @Composable () -> Unit
) {
    val colors = LocalStationeryColors.current
    Surface(
        color = colors.glassSurface,
        shape = RoundedCornerShape(26.dp),
        border = BorderStroke(0.75.dp, if (colors.isDark) colors.glassBorder else colors.hairline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = colors.inkPrimary
            )
            Spacer(modifier = Modifier.height(14.dp))
            content()
        }
    }
}

@Composable
private fun ToneSliderRow(
    leftLabel: String,
    rightLabel: String,
    value: Float,
    onValueChange: (Float) -> Unit
) {
    val colors = LocalStationeryColors.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = leftLabel, style = MaterialTheme.typography.labelSmall, color = colors.inkSecondary)
            Text(text = rightLabel, style = MaterialTheme.typography.labelSmall, color = colors.inkSecondary)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            colors = SliderDefaults.colors(
                thumbColor = colors.accent,
                activeTrackColor = colors.accent,
                inactiveTrackColor = colors.hairline
            )
        )
    }
}
