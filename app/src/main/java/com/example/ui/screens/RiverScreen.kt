package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.architecture.AvatarActivityState
import com.example.core.architecture.AvatarRegistry
import com.example.core.architecture.AvatarSignal
import com.example.core.brain.CompanionCore
import com.example.core.brain.DateFormatters
import com.example.data.local.DiaryEntryEntity
import com.example.data.local.EpisodeMessageEntity
import com.example.ui.components.AvatarSlot
import com.example.ui.i18n.tr
import com.example.ui.theme.LocalStationeryColors

@Composable
fun RiverScreen(
    diaries: List<DiaryEntryEntity>,
    activeDateKeys: List<String>,
    allMessages: List<EpisodeMessageEntity>,
    companionName: String,
    avatarRegistry: AvatarRegistry,
    avatarId: String,
    selectedDiaryDateKey: String?,
    isWritingDiary: Boolean,
    onSelectDiaryDate: (String) -> Unit,
    onCloseDiaryDetail: () -> Unit,
    onWriteDiaryForDate: (String) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (selectedDiaryDateKey != null) {
        BackHandler(onBack = onCloseDiaryDetail)
        val diary = diaries.firstOrNull { it.dateKey == selectedDiaryDateKey }
        val dayMessages = remember(allMessages, selectedDiaryDateKey) {
            allMessages.filter { it.dateKey == selectedDiaryDateKey }
        }
        DiaryDetailScreen(
            dateKey = selectedDiaryDateKey,
            diary = diary,
            dayMessages = dayMessages,
            companionName = companionName,
            isWritingDiary = isWritingDiary,
            onBack = onCloseDiaryDetail,
            onRegenerateDiary = { onWriteDiaryForDate(selectedDiaryDateKey) },
            modifier = modifier
        )
        return
    }

    val colors = LocalStationeryColors.current
    val diaryMap = remember(diaries) { diaries.associateBy { it.dateKey } }
    val allDates = remember(diaries, activeDateKeys) {
        (diaries.map { it.dateKey } + activeDateKeys).distinct().sortedDescending()
    }
    val todayKey = DateFormatters.todayKey()
    val hasMessagesToday = remember(activeDateKeys, todayKey) { todayKey in activeDateKeys }
    val hasDiaryToday = diaryMap.containsKey(todayKey)

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .testTag("river_timeline_list"),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // 杂志感大标题抬头（参考 Apple Journal × Stoic）
        item(key = "river_masthead") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tr("时间长河", "Time River"),
                        style = MaterialTheme.typography.headlineMedium,
                        color = colors.inkPrimary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (isWritingDiary) {
                            tr(
                                "$companionName 正在把真实发生过的今天落笔成篇…",
                                "$companionName is writing today's diary…"
                            )
                        } else {
                            tr(
                                "真实留存 ${allDates.size} 天 · ${diaries.size} 篇她的日记",
                                "${allDates.size} days · ${diaries.size} diary entries"
                            )
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isWritingDiary) colors.accent else colors.inkSecondary
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (hasMessagesToday) {
                        Surface(
                            onClick = { onWriteDiaryForDate(todayKey) },
                            enabled = !isWritingDiary,
                            shape = RoundedCornerShape(20.dp),
                            color = colors.accentSoft,
                            border = BorderStroke(0.75.dp, colors.accent.copy(alpha = 0.3f)),
                            modifier = Modifier.testTag("write_today_diary_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (isWritingDiary) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(14.dp),
                                        strokeWidth = 2.dp,
                                        color = colors.accent
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Outlined.EditNote,
                                        contentDescription = null,
                                        tint = colors.accent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = if (hasDiaryToday) tr("重写今日", "Rewrite") else tr("写今日", "Write Today"),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.accent
                                )
                            }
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
                                .testTag("river_open_settings_button")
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

        if (allDates.isEmpty()) {
            item(key = "river_empty") {
                Surface(
                    color = colors.glassSurface,
                    shape = RoundedCornerShape(28.dp),
                    border = BorderStroke(0.75.dp, if (colors.isDark) colors.glassBorder else colors.hairline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 24.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 48.dp, horizontal = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        AvatarSlot(
                            registry = avatarRegistry,
                            avatarId = avatarId,
                            signal = AvatarSignal(activity = AvatarActivityState.IDLE, showFace = true),
                            size = 82.dp
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = tr("长河还静静空着", "Your river is still quiet"),
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.inkPrimary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = tr(
                                "回到「此刻」跟 $companionName 随口聊几句吧。到晚上你设定的时间打开应用，她就会把真实发生过的今天写成第一页手账。",
                                "Chat with $companionName in Now. When you open the app at your evening diary hour, she will turn today's real moments into your first entry."
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.inkSecondary
                        )
                    }
                }
            }
        } else {
            items(items = allDates, key = { it }) { dateKey ->
                val diary = diaryMap[dateKey]
                val msgCount = allMessages.count { it.dateKey == dateKey && it.role == CompanionCore.ROLE_USER }
                if (diary != null) {
                    CinematicDiaryCard(
                        diary = diary,
                        companionName = companionName,
                        onClick = { onSelectDiaryDate(dateKey) }
                    )
                } else {
                    UnwrittenDayCard(
                        dateKey = dateKey,
                        userMessageCount = msgCount,
                        isWritingDiary = isWritingDiary,
                        onOpenMessages = { onSelectDiaryDate(dateKey) },
                        onWriteNow = { onWriteDiaryForDate(dateKey) }
                    )
                }
            }
        }
    }
}

@Composable
private fun CinematicDiaryCard(
    diary: DiaryEntryEntity,
    companionName: String,
    onClick: () -> Unit
) {
    val colors = LocalStationeryColors.current
    val evidenceCount = diary.evidenceMessageIds().size
    val moodGlowColor = when {
        diary.moodTone.contains("倦") || diary.moodTone.contains("疼") || diary.moodTone.contains("静") -> colors.starViolet
        diary.moodTone.contains("快") || diary.moodTone.contains("晴") || diary.moodTone.contains("喜") -> colors.starGold
        diary.moodTone.contains("安") || diary.moodTone.contains("淡") -> colors.starSage
        else -> colors.starRose
    }

    Surface(
        onClick = onClick,
        color = colors.glassSurface,
        shape = RoundedCornerShape(28.dp),
        border = BorderStroke(0.75.dp, if (colors.isDark) colors.glassBorder else colors.hairline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("diary_card_${diary.dateKey}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    if (size.width <= 2f || size.height <= 2f) return@drawBehind
                    val glowRadius = (size.width * 0.55f).coerceAtLeast(1f)
                    val glowCenter = Offset(size.width * 0.88f, size.height * 0.12f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                moodGlowColor.copy(alpha = if (colors.isDark) 0.16f else 0.14f),
                                moodGlowColor.copy(alpha = 0f)
                            ),
                            center = glowCenter,
                            radius = glowRadius
                        ),
                        center = glowCenter,
                        radius = glowRadius
                    )
                }
        ) {
            Column(modifier = Modifier.padding(22.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = DateFormatters.formatDayNumber(diary.dateKey),
                            style = MaterialTheme.typography.displayLarge,
                            color = colors.accent
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.padding(bottom = 6.dp)) {
                            Text(
                                text = DateFormatters.formatYearMonthChinese(diary.dateKey),
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.inkSecondary
                            )
                            Text(
                                text = DateFormatters.formatWeekdayChinese(diary.dateKey),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.inkMuted
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = moodGlowColor.copy(alpha = if (colors.isDark) 0.20f else 0.14f)
                    ) {
                        Text(
                            text = diary.moodTone,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.inkPrimary,
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = diary.title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.inkPrimary
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = diary.content,
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.inkPrimary.copy(alpha = 0.88f),
                    maxLines = 5
                )

                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider(thickness = 0.75.dp, color = colors.hairline.copy(alpha = 0.7f))
                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.CheckCircle,
                            contentDescription = null,
                            tint = colors.sageAccent,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = tr("已锚定 $evidenceCount 句当天真实原话", "Grounded in $evidenceCount real messages"),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.sageAccent
                        )
                    }
                    Text(
                        text = tr("$companionName 记 · 翻开核对", "By $companionName · Inspect"),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.accent
                    )
                }
            }
        }
    }
}

@Composable
private fun UnwrittenDayCard(
    dateKey: String,
    userMessageCount: Int,
    isWritingDiary: Boolean,
    onOpenMessages: () -> Unit,
    onWriteNow: () -> Unit
) {
    val colors = LocalStationeryColors.current
    Surface(
        color = colors.glassSurface.copy(alpha = 0.72f),
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(0.75.dp, colors.hairline),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenMessages)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = DateFormatters.formatFriendlyDateHeader(dateKey),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.inkPrimary
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = tr("那天聊过 $userMessageCount 句，日记还未落笔", "$userMessageCount messages · No diary yet"),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkMuted
                )
            }
            TextButton(
                onClick = onWriteNow,
                enabled = !isWritingDiary
            ) {
                Text(tr("现在写一篇", "Write Now"), color = colors.accent)
            }
        }
    }
}

@Composable
private fun DiaryDetailScreen(
    dateKey: String,
    diary: DiaryEntryEntity?,
    dayMessages: List<EpisodeMessageEntity>,
    companionName: String,
    isWritingDiary: Boolean,
    onBack: () -> Unit,
    onRegenerateDiary: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalStationeryColors.current
    var showOriginalMessages by remember { mutableStateOf(diary == null) }
    var showDiaryThoughts by remember { mutableStateOf(false) }
    val evidenceIdSet = remember(diary) { diary?.evidenceMessageIds()?.toSet() ?: emptySet() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = CircleShape,
                    color = colors.glassSurface,
                    border = BorderStroke(0.75.dp, colors.hairline)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("diary_detail_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back_content_desc),
                            tint = colors.inkPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = DateFormatters.formatFriendlyDateHeader(dateKey),
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.inkPrimary
                )
            }

            Surface(
                onClick = onRegenerateDiary,
                enabled = !isWritingDiary,
                shape = RoundedCornerShape(18.dp),
                color = colors.accentSoft
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (diary == null) tr("写这一天", "Write") else tr("重写", "Rewrite"),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.accent
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (diary != null) {
                item(key = "diary_paper") {
                    Surface(
                        color = colors.glassSurface,
                        shape = RoundedCornerShape(28.dp),
                        border = BorderStroke(0.75.dp, if (colors.isDark) colors.glassBorder else colors.hairline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(24.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(colors.accent)
                                )
                                Text(
                                    text = tr("$companionName 的手账 · ${diary.moodTone}", "$companionName's Journal · ${diary.moodTone}"),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.accent
                                )
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = diary.title,
                                style = MaterialTheme.typography.headlineMedium,
                                color = colors.inkPrimary
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = diary.content,
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.inkPrimary
                            )
                        }
                    }
                }

                if (diary.reasoningContent.isNotBlank()) {
                    item(key = "diary_thoughts_card") {
                        Surface(
                            onClick = { showDiaryThoughts = !showDiaryThoughts },
                            color = colors.glassSurface,
                            shape = RoundedCornerShape(20.dp),
                            border = BorderStroke(0.75.dp, colors.accent.copy(alpha = 0.22f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("toggle_diary_thoughts_button")
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Psychology,
                                            contentDescription = null,
                                            tint = colors.accent,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = tr("偷看 $companionName 写这篇日记时的思绪", "Peek at $companionName's thoughts"),
                                            style = MaterialTheme.typography.titleSmall,
                                            color = colors.inkPrimary
                                        )
                                    }
                                    Icon(
                                        imageVector = if (showDiaryThoughts) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                        contentDescription = null,
                                        tint = colors.inkSecondary
                                    )
                                }
                                if (showDiaryThoughts) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    HorizontalDivider(thickness = 0.75.dp, color = colors.hairline)
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        text = diary.reasoningContent,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.inkSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "verify_toggle") {
                Surface(
                    onClick = { showOriginalMessages = !showOriginalMessages },
                    color = colors.glassSurface,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(0.75.dp, colors.hairline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("toggle_diary_evidence_button")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tr("核对当天真实原话（共 ${dayMessages.size} 条）", "Verify Original Messages (${dayMessages.size})"),
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.inkPrimary
                            )
                            Text(
                                text = tr("暖光高亮的是她写日记直接依据的原话", "Highlighted messages directly grounded this entry"),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.inkSecondary
                            )
                        }
                        Icon(
                            imageVector = if (showOriginalMessages) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            contentDescription = null,
                            tint = colors.inkSecondary
                        )
                    }
                }
            }

            if (showOriginalMessages) {
                items(items = dayMessages, key = { it.id }) { msg ->
                    val isEvidence = msg.id in evidenceIdSet
                    val isUser = msg.role == CompanionCore.ROLE_USER
                    Surface(
                        color = if (isEvidence) colors.evidenceHighlight else colors.glassSurface,
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(
                            width = if (isEvidence) 1.dp else 0.75.dp,
                            color = if (isEvidence) colors.accent.copy(alpha = 0.45f) else colors.hairline
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isUser) tr("你", "You") else companionName,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isUser) colors.inkPrimary else colors.accent
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (isEvidence) {
                                        Text(
                                            text = tr("日记依据", "Cited"),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.accent,
                                            modifier = Modifier.padding(end = 8.dp)
                                        )
                                    }
                                    Text(
                                        text = DateFormatters.formatClock(msg.createdAt),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.inkMuted
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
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
}
