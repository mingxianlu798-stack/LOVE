package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.architecture.AvatarRegistry
import com.example.core.brain.DateFormatters
import com.example.data.local.MemoryNeuronEntity
import com.example.data.local.RelationshipTraitEntity
import com.example.data.local.SynapseEdgeEntity
import com.example.ui.OriginInspection
import com.example.ui.components.ConstellationGraphCanvas
import com.example.ui.i18n.tr
import com.example.ui.theme.LocalStationeryColors

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MemoryScreen(
    companionName: String,
    avatarRegistry: AvatarRegistry,
    avatarId: String,
    neurons: List<MemoryNeuronEntity>,
    edges: List<SynapseEdgeEntity>,
    traits: List<RelationshipTraitEntity>,
    originInspection: OriginInspection?,
    computeRetention: (MemoryNeuronEntity) -> Float,
    onTogglePin: (MemoryNeuronEntity) -> Unit,
    onEditNeuron: (Long, String) -> Unit,
    onDeleteNeuron: (Long) -> Unit,
    onInspectNeuron: (MemoryNeuronEntity) -> Unit,
    onDismissOrigin: () -> Unit,
    onDeleteTrait: (Long) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalStationeryColors.current
    var isGraphMode by remember { mutableStateOf(true) }
    var showSuperseded by remember { mutableStateOf(false) }
    var selectedStarId by remember { mutableStateOf<Long?>(null) }
    var showTraitsSheet by remember { mutableStateOf(false) }
    var editingNeuron by remember { mutableStateOf<MemoryNeuronEntity?>(null) }
    var editDraft by remember { mutableStateOf("") }

    val activeNeurons = remember(neurons) {
        neurons.filter { it.status == MemoryNeuronEntity.STATUS_ACTIVE }
    }
    val supersededNeurons = remember(neurons) {
        neurons.filter { it.status != MemoryNeuronEntity.STATUS_ACTIVE }
    }
    val neuronsById = remember(neurons) { neurons.associateBy { it.id } }
    val displayList = if (showSuperseded) supersededNeurons else activeNeurons
    val selectedNeuron = selectedStarId?.let { neuronsById[it] }

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 18.dp)
    ) {
        // 顶部抬头 + 星图/清单切换 + 设置
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = tr("记忆星海", "Memory Sea"),
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.inkPrimary
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = tr(
                        "${activeNeurons.size} 颗活跃星辰 · ${edges.size} 条联想突触",
                        "${activeNeurons.size} active stars · ${edges.size} synapse links"
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkSecondary
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = colors.glassSurface,
                    border = BorderStroke(0.75.dp, if (colors.isDark) colors.glassBorder else colors.hairline)
                ) {
                    Row(modifier = Modifier.padding(3.dp)) {
                        ViewModeToggleChip(
                            icon = Icons.Outlined.Hub,
                            label = tr("星图", "Graph"),
                            selected = isGraphMode,
                            onClick = { isGraphMode = true },
                            testTag = "memory_mode_graph"
                        )
                        ViewModeToggleChip(
                            icon = Icons.Outlined.FormatListBulleted,
                            label = tr("清单", "List"),
                            selected = !isGraphMode,
                            onClick = { isGraphMode = false },
                            testTag = "memory_mode_list"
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
                            .size(44.dp)
                            .testTag("memory_open_settings_button")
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

        // 第二行轻量胶囊：双层人格锚点入口 + 活跃/已翻篇切换
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                onClick = { showTraitsSheet = true },
                shape = RoundedCornerShape(16.dp),
                color = colors.glassSurface,
                border = BorderStroke(0.75.dp, colors.sageAccent.copy(alpha = 0.4f)),
                modifier = Modifier.testTag("open_persona_traits_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = colors.sageAccent,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = tr("锚点已锁 · ${traits.size} 条默契", "Anchored · ${traits.size} traits"),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.sageAccent
                    )
                }
            }

            FilterChipButton(
                label = tr("活跃 (${activeNeurons.size})", "Active (${activeNeurons.size})"),
                selected = !showSuperseded,
                onClick = {
                    showSuperseded = false
                    selectedStarId = null
                },
                testTag = "filter_active_neurons"
            )
            FilterChipButton(
                label = tr("已翻篇 (${supersededNeurons.size})", "Archived (${supersededNeurons.size})"),
                selected = showSuperseded,
                onClick = {
                    showSuperseded = true
                    selectedStarId = null
                },
                testTag = "filter_superseded_neurons"
            )
        }

        // 主内容区：交互式星空图谱 或 清单模式
        if (isGraphMode) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 86.dp)
            ) {
                ConstellationGraphCanvas(
                    neurons = displayList,
                    edges = edges,
                    avatarRegistry = avatarRegistry,
                    avatarId = avatarId,
                    selectedNeuronId = selectedStarId,
                    computeRetention = computeRetention,
                    onSelectNeuron = { selectedStarId = it },
                    modifier = Modifier.fillMaxSize()
                )

                // 点选某颗星辰后底部优雅滑出的磨砂详情浮卡
                androidx.compose.animation.AnimatedVisibility(
                    visible = selectedNeuron != null,
                    enter = slideInVertically { it / 2 } + fadeIn(),
                    exit = slideOutVertically { it / 2 } + fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(12.dp)
                ) {
                    if (selectedNeuron != null) {
                        val linkedStars = remember(edges, neuronsById, selectedNeuron.id) {
                            edges.mapNotNull { edge ->
                                when (selectedNeuron.id) {
                                    edge.fromNeuronId -> neuronsById[edge.toNeuronId]
                                    edge.toNeuronId -> neuronsById[edge.fromNeuronId]
                                    else -> null
                                }
                            }.distinctBy { it.id }.take(4)
                        }
                        StarDetailFloatingCard(
                            neuron = selectedNeuron,
                            retention = computeRetention(selectedNeuron),
                            connectedNeurons = linkedStars,
                            onJumpToStar = { targetId -> selectedStarId = targetId },
                            onTogglePin = { onTogglePin(selectedNeuron) },
                            onEdit = {
                                editingNeuron = selectedNeuron
                                editDraft = selectedNeuron.fact
                            },
                            onInspectOrigin = { onInspectNeuron(selectedNeuron) },
                            onDelete = {
                                onDeleteNeuron(selectedNeuron.id)
                                selectedStarId = null
                            },
                            onClose = { selectedStarId = null }
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("memory_neuron_list"),
                contentPadding = PaddingValues(top = 4.dp, bottom = 108.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (displayList.isEmpty()) {
                    item(key = "list_empty") {
                        Surface(
                            color = colors.glassSurface,
                            shape = RoundedCornerShape(22.dp),
                            border = BorderStroke(0.75.dp, colors.hairline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = if (showSuperseded) {
                                        tr("还没有已翻篇的历史记忆", "No archived memories yet")
                                    } else {
                                        tr("她的记忆库正等着第一颗星", "Waiting for your first memory star")
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.inkPrimary
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = tr(
                                        "在「此刻」多和 $companionName 聊聊你的日常与喜好，这里会自动生长出互相连线的记忆神经元。",
                                        "Chat with $companionName in Now about your daily life and preferences, and connected memory stars will grow here automatically."
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.inkSecondary
                                )
                            }
                        }
                    }
                } else {
                    items(items = displayList, key = { it.id }) { neuron ->
                        val linked = remember(edges, neuronsById, neuron.id) {
                            edges.mapNotNull { edge ->
                                when (neuron.id) {
                                    edge.fromNeuronId -> neuronsById[edge.toNeuronId]
                                    edge.toNeuronId -> neuronsById[edge.fromNeuronId]
                                    else -> null
                                }
                            }.distinctBy { it.id }.take(3)
                        }
                        NeuronListCard(
                            neuron = neuron,
                            retention = computeRetention(neuron),
                            connectedNeurons = linked,
                            onTogglePin = { onTogglePin(neuron) },
                            onEdit = {
                                editingNeuron = neuron
                                editDraft = neuron.fact
                            },
                            onDelete = { onDeleteNeuron(neuron.id) },
                            onInspect = { onInspectNeuron(neuron) }
                        )
                    }
                }
            }
        }
    }

    // 双层人格锚点 & 相处默契抽屉
    if (showTraitsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showTraitsSheet = false },
            containerColor = colors.canvas
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 22.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = colors.sageAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = tr("双层人格防偏移 · 底色已锁定", "Dual-Layer Persona Anchor"),
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.inkPrimary
                    )
                }
                Text(
                    text = tr(
                        "$companionName 的伴侣温暖底色与“日记绝不编造”原则被锁在不可变核心锚点里；下面是每晚睡眠整理慢慢长出的相处默契（最多 8 条），随时可手动移除。",
                        "$companionName's core warmth and strict fact-grounded diary rules are locked in an immutable anchor. Below are up to 8 organic relationship traits learned over time."
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkSecondary
                )
                if (traits.isEmpty()) {
                    Text(
                        text = tr(
                            "相处默契池还是空的，聊几天并写过晚间日记后，她会悄悄记下最懂你的小规律。",
                            "No learned traits yet. After a few chats and evening diaries, she will gently note what helps you feel understood."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.inkMuted,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(bottom = 18.dp)
                    ) {
                        traits.forEach { trait ->
                            Surface(
                                color = colors.card,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(0.75.dp, colors.hairline)
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = trait.observation,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.inkPrimary,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    IconButton(
                                        onClick = { onDeleteTrait(trait.id) },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Close,
                                            contentDescription = "移除默契",
                                            tint = colors.inkMuted,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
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

    val activeEdit = editingNeuron
    if (activeEdit != null) {
        AlertDialog(
            onDismissRequest = { editingNeuron = null },
            containerColor = colors.card,
            title = {
                Text(
                    text = tr("润色这颗回忆星辰", "Edit Memory Star"),
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.inkPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = tr(
                            "改成你更喜欢的措辞，不会影响原本的聊天出处与星图连线。",
                            "Refine the wording without losing its original chat source or synapse links."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.inkSecondary
                    )
                    OutlinedTextField(
                        value = editDraft,
                        onValueChange = { editDraft = it },
                        minLines = 2,
                        maxLines = 4,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.accent,
                            unfocusedBorderColor = colors.hairline,
                            focusedTextColor = colors.inkPrimary,
                            unfocusedTextColor = colors.inkPrimary,
                            cursorColor = colors.accent
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("edit_neuron_fact_input")
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = editDraft.trim().length >= 2,
                    onClick = {
                        onEditNeuron(activeEdit.id, editDraft)
                        editingNeuron = null
                    },
                    modifier = Modifier.testTag("save_neuron_fact_button")
                ) {
                    Text(tr("保存修改", "Save"), color = colors.accent)
                }
            },
            dismissButton = {
                TextButton(onClick = { editingNeuron = null }) {
                    Text(tr("取消", "Cancel"), color = colors.inkSecondary)
                }
            }
        )
    }
}

@Composable
private fun ViewModeToggleChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val colors = LocalStationeryColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (selected) colors.accentSoft else androidx.compose.ui.graphics.Color.Transparent,
        modifier = Modifier.testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) colors.accent else colors.inkMuted,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) colors.accent else colors.inkSecondary
            )
        }
    }
}

@Composable
private fun FilterChipButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val colors = LocalStationeryColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (selected) colors.accentSoft else colors.glassSurface,
        border = BorderStroke(0.75.dp, if (selected) colors.accent.copy(alpha = 0.4f) else colors.hairline),
        modifier = Modifier.testTag(testTag)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) colors.accent else colors.inkSecondary,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StarDetailFloatingCard(
    neuron: MemoryNeuronEntity,
    retention: Float,
    connectedNeurons: List<MemoryNeuronEntity>,
    onJumpToStar: (Long) -> Unit,
    onTogglePin: () -> Unit,
    onEdit: () -> Unit,
    onInspectOrigin: () -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit
) {
    val colors = LocalStationeryColors.current
    Surface(
        color = colors.glassSurface,
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, if (colors.isDark) colors.glassBorder else colors.accent.copy(alpha = 0.25f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("star_detail_floating_card")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = colors.accentSoft,
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = categoryLocalizedLabel(neuron.category),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.accent,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Text(
                        text = tr(
                            "${DateFormatters.formatMonthDay(neuron.sourceDateKey)} · 唤起 ${neuron.activationCount} 次",
                            "${DateFormatters.formatMonthDay(neuron.sourceDateKey)} · recalled ${neuron.activationCount}×"
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.inkMuted
                    )
                }

                IconButton(
                    onClick = onClose,
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = tr("关闭星辰卡片", "Close card"),
                        tint = colors.inkMuted,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = neuron.fact,
                style = MaterialTheme.typography.bodyLarge,
                color = colors.inkPrimary
            )

            if (neuron.status == MemoryNeuronEntity.STATUS_ACTIVE) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = if (neuron.pinned) tr("常驻星环", "Pinned") else tr("星光留存", "Retention"),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.inkMuted
                    )
                    LinearProgressIndicator(
                        progress = { retention.coerceIn(0.1f, 1f) },
                        modifier = Modifier
                            .weight(1f)
                            .height(4.dp)
                            .clip(CircleShape),
                        color = if (neuron.pinned) colors.accent else colors.starGold,
                        trackColor = colors.elevated
                    )
                }
            }

            if (connectedNeurons.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    connectedNeurons.forEach { linked ->
                        Surface(
                            onClick = { onJumpToStar(linked.id) },
                            color = colors.card,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(0.5.dp, colors.hairline)
                        ) {
                            Text(
                                text = "✦ ${linked.fact.take(12)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.inkSecondary,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(thickness = 0.75.dp, color = colors.hairline)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onInspectOrigin) {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(tr("查当年原话", "View Source"), color = colors.accent)
                }

                Row {
                    if (neuron.status == MemoryNeuronEntity.STATUS_ACTIVE) {
                        TextButton(onClick = onTogglePin) {
                            Icon(
                                imageVector = if (neuron.pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                                contentDescription = null,
                                tint = if (neuron.pinned) colors.accent else colors.inkSecondary,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (neuron.pinned) tr("已加深", "Pinned") else tr("加深记住", "Pin"),
                                color = if (neuron.pinned) colors.accent else colors.inkSecondary
                            )
                        }
                    }
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("star_edit_neuron_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = tr("编辑这条回忆", "Edit memory"),
                            tint = colors.inkSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(40.dp)) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = tr("删除记忆节点", "Delete memory"),
                            tint = colors.inkMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NeuronListCard(
    neuron: MemoryNeuronEntity,
    retention: Float,
    connectedNeurons: List<MemoryNeuronEntity>,
    onTogglePin: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onInspect: () -> Unit
) {
    val colors = LocalStationeryColors.current
    Surface(
        color = colors.glassSurface,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(
            width = if (neuron.pinned) 1.dp else 0.75.dp,
            color = if (neuron.pinned) colors.accent.copy(alpha = 0.45f) else colors.hairline
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onInspect)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(color = colors.accentSoft, shape = RoundedCornerShape(10.dp)) {
                        Text(
                            text = categoryLocalizedLabel(neuron.category),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.accent,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Text(
                        text = tr(
                            "${DateFormatters.formatMonthDay(neuron.sourceDateKey)} · 唤起 ${neuron.activationCount} 次",
                            "${DateFormatters.formatMonthDay(neuron.sourceDateKey)} · recalled ${neuron.activationCount}×"
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.inkMuted
                    )
                }
                Row {
                    if (neuron.status == MemoryNeuronEntity.STATUS_ACTIVE) {
                        IconButton(onClick = onTogglePin, modifier = Modifier.size(34.dp)) {
                            Icon(
                                imageVector = if (neuron.pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                                contentDescription = tr("加深记住", "Pin memory"),
                                tint = if (neuron.pinned) colors.accent else colors.inkMuted,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("list_edit_neuron_button_${neuron.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = tr("编辑这条回忆", "Edit memory"),
                            tint = colors.inkSecondary,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = tr("删除记忆", "Delete memory"),
                            tint = colors.inkMuted,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(text = neuron.fact, style = MaterialTheme.typography.bodyLarge, color = colors.inkPrimary)
            if (neuron.sourceQuote.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = tr("出处：「${neuron.sourceQuote}」", "Quote: \"${neuron.sourceQuote}\""),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkSecondary,
                    maxLines = 2
                )
            }
            if (neuron.status == MemoryNeuronEntity.STATUS_ACTIVE) {
                Spacer(modifier = Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { retention.coerceIn(0.08f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape),
                    color = if (neuron.pinned) colors.accent else colors.sageAccent,
                    trackColor = colors.elevated
                )
            }
            if (connectedNeurons.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    connectedNeurons.forEach { linked ->
                        Surface(
                            color = colors.card,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(0.5.dp, colors.hairline)
                        ) {
                            Text(
                                text = "↔ ${linked.fact.take(14)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.inkSecondary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun categoryLocalizedLabel(category: String): String = when (category) {
    "PERSON" -> tr("人物", "Person")
    "PREFERENCE" -> tr("喜好", "Preference")
    "EVENT" -> tr("经历", "Event")
    "PROMISE" -> tr("共同约定", "Promise")
    "COMPANION" -> tr("拾月心声", "Companion")
    "SHARED" -> tr("我们一起", "Shared")
    "EMOTION" -> tr("情绪点", "Emotion")
    "HABIT" -> tr("习惯", "Habit")
    "WORLD" -> tr("共见世界", "World")
    else -> tr("记忆", "Memory")
}
