package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CenterFocusWeak
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.architecture.AvatarActivityState
import com.example.core.architecture.AvatarRegistry
import com.example.core.architecture.AvatarSignal
import com.example.data.local.MemoryNeuronEntity
import com.example.data.local.SynapseEdgeEntity
import com.example.ui.theme.LocalStationeryColors
import com.example.ui.theme.StationeryColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 交互式星空神经图谱（Interactive Constellation Neural Graph）：
 * - 每颗星辰对应一个真实 MemoryNeuron，星光大小与亮度随艾宾浩斯留存率变化；
 * - 发光星线对应 SynapseEdge 突触连接，点亮任意星辰立刻高亮其联想邻居星；
 * - 支持单指漫游拖拽、双指缩放、一键居中复位与轻震触觉点选。
 */
@Composable
fun ConstellationGraphCanvas(
    neurons: List<MemoryNeuronEntity>,
    edges: List<SynapseEdgeEntity>,
    avatarRegistry: AvatarRegistry,
    avatarId: String,
    selectedNeuronId: Long?,
    computeRetention: (MemoryNeuronEntity) -> Float,
    onSelectNeuron: (Long?) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalStationeryColors.current
    val haptic = LocalHapticFeedback.current
    val textMeasurer = rememberTextMeasurer()

    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    var zoom by remember { mutableFloatStateOf(1f) }

    val transition = rememberInfiniteTransition(label = "constellation_twinkle")
    val twinkleState = transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 8000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "twinkle_phase"
    )

    // 确定性黄金螺旋 + 轻度斥力布局，保证每次打开每颗星都在熟悉的位置
    val normalizedPositions = remember(neurons, edges) {
        computeConstellationLayout(neurons, edges)
    }

    // 预生成宁静背景微星尘
    val ambientDust = remember {
        List(38) { idx ->
            val angle = idx * 2.39996f
            val r = sqrt((idx + 1f) / 40f)
            Triple(
                0.5f + cos(angle) * r * 0.48f,
                0.5f + sin(angle) * r * 0.48f,
                (idx % 3) * 0.7f + 0.9f
            )
        }
    }

    val selectedNeighborIds = remember(selectedNeuronId, edges) {
        if (selectedNeuronId == null) emptySet()
        else edges.mapNotNull { edge ->
            when (selectedNeuronId) {
                edge.fromNeuronId -> edge.toNeuronId
                edge.toNeuronId -> edge.fromNeuronId
                else -> null
            }
        }.toSet()
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(28.dp))
            .background(colors.starfieldBg)
            .onSizeChanged { canvasSize = it }
            .testTag("constellation_graph_canvas")
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(neurons, normalizedPositions) {
                    detectTransformGestures { _, pan, gestureZoom, _ ->
                        val nextZoom = (zoom * gestureZoom).coerceIn(0.65f, 2.4f)
                        zoom = nextZoom
                        val maxPan = size.width * 0.55f * nextZoom
                        panOffset = Offset(
                            x = (panOffset.x + pan.x).coerceIn(-maxPan, maxPan),
                            y = (panOffset.y + pan.y).coerceIn(-maxPan, maxPan)
                        )
                    }
                }
                .pointerInput(neurons, normalizedPositions, panOffset, zoom, canvasSize) {
                    detectTapGestures { tapOffset ->
                        if (neurons.isEmpty() || canvasSize.width == 0) return@detectTapGestures
                        val center = Offset(canvasSize.width / 2f, canvasSize.height / 2f)
                        val spread = minOf(canvasSize.width, canvasSize.height) * 0.38f

                        var bestId: Long? = null
                        var bestDist = 72f // 宽松触控命中半径，单手点星很准
                        neurons.forEach { neuron ->
                            val norm = normalizedPositions[neuron.id] ?: return@forEach
                            val pos = Offset(
                                x = center.x + norm.x * spread * zoom + panOffset.x,
                                y = center.y + norm.y * spread * zoom + panOffset.y
                            )
                            val dist = hypot(tapOffset.x - pos.x, tapOffset.y - pos.y)
                            if (dist < bestDist) {
                                bestDist = dist
                                bestId = neuron.id
                            }
                        }
                        if (bestId != null) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onSelectNeuron(bestId)
                        } else {
                            onSelectNeuron(null)
                        }
                    }
                }
        ) {
            val w = size.width
            val h = size.height
            if (w <= 2f || h <= 2f) return@Canvas
            val twinkle = twinkleState.value
            val center = Offset(w / 2f, h / 2f)
            val spread = minOf(w, h) * 0.38f

            // 1. 深邃星云底晕
            val nebulaRadius = (minOf(w, h) * 0.65f).coerceAtLeast(1f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        colors.auraWarm.copy(alpha = if (colors.isDark) 0.22f else 0.26f),
                        colors.auraRose.copy(alpha = if (colors.isDark) 0.08f else 0.10f),
                        colors.auraRose.copy(alpha = 0f)
                    ),
                    center = Offset(center.x + panOffset.x * 0.15f, center.y + panOffset.y * 0.15f),
                    radius = nebulaRadius
                ),
                center = center,
                radius = nebulaRadius
            )

            // 极淡星象同心虚线圆环（增强星盘仪式感）
            val ringColor = colors.inkMuted.copy(alpha = if (colors.isDark) 0.12f else 0.18f)
            listOf(0.24f, 0.44f).forEach { factor ->
                drawCircle(
                    color = ringColor,
                    radius = minOf(w, h) * factor * zoom.coerceIn(0.8f, 1.5f),
                    center = Offset(center.x + panOffset.x * 0.4f, center.y + panOffset.y * 0.4f),
                    style = Stroke(
                        width = 1.2f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 12f))
                    )
                )
            }

            // 2. 微弱呼吸的背景星尘
            ambientDust.forEachIndexed { idx, (nx, ny, radius) ->
                val dustAlpha = (0.16f + 0.18f * (0.5f + 0.5f * sin(twinkle + idx * 0.9f)))
                drawCircle(
                    color = colors.inkSecondary.copy(alpha = dustAlpha),
                    radius = radius,
                    center = Offset(nx * w, ny * h)
                )
            }

            if (neurons.isEmpty()) return@Canvas

            val screenCoords = HashMap<Long, Offset>(neurons.size)
            neurons.forEach { neuron ->
                val norm = normalizedPositions[neuron.id] ?: Offset.Zero
                screenCoords[neuron.id] = Offset(
                    x = center.x + norm.x * spread * zoom + panOffset.x,
                    y = center.y + norm.y * spread * zoom + panOffset.y
                )
            }

            // 3. 突触星线（选中星辰时，相邻星线立刻点亮发光）
            edges.forEach { edge ->
                val start = screenCoords[edge.fromNeuronId] ?: return@forEach
                val end = screenCoords[edge.toNeuronId] ?: return@forEach
                val isHighlighted = selectedNeuronId != null &&
                    (edge.fromNeuronId == selectedNeuronId || edge.toNeuronId == selectedNeuronId)
                val dimmed = selectedNeuronId != null && !isHighlighted

                val lineAlpha = when {
                    isHighlighted -> 0.88f
                    dimmed -> 0.08f
                    else -> (0.24f + (edge.weight / 5f) * 0.30f).coerceIn(0.22f, 0.55f)
                }
                val strokeWidth = if (isHighlighted) 3.2f else (1.3f + edge.weight * 0.35f)
                val lineColor = if (isHighlighted) colors.accent else colors.starGold

                drawLine(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            lineColor.copy(alpha = lineAlpha),
                            colors.starRose.copy(alpha = lineAlpha * 0.85f)
                        ),
                        start = start,
                        end = end
                    ),
                    start = start,
                    end = end,
                    strokeWidth = strokeWidth,
                    cap = StrokeCap.Round
                )
            }

            // 4. 记忆神经元星辰节点（先画星体，再做智能避让标签排版，避免中央星标撞字）
            val labelQueue = mutableListOf<Triple<MemoryNeuronEntity, Offset, Float>>()
            neurons.forEachIndexed { idx, neuron ->
                val pos = screenCoords[neuron.id] ?: return@forEachIndexed
                val retention = computeRetention(neuron).coerceIn(0.18f, 1f)
                val isSelected = neuron.id == selectedNeuronId
                val isNeighbor = neuron.id in selectedNeighborIds
                val isDimmed = selectedNeuronId != null && !isSelected && !isNeighbor

                val starColor = categoryStarColor(neuron.category, colors)
                val pulse = 0.90f + 0.14f * sin(twinkle + idx * 1.15f)
                val coreRadius = ((7.5f + retention * 6.5f) * (if (isSelected) 1.35f else 1f)).coerceAtLeast(2f)
                val haloRadius = (coreRadius * (if (isSelected) 3.4f else 2.5f) * pulse).coerceAtLeast(3f)
                val nodeAlpha = if (isDimmed) 0.25f else 1f

                // 柔光外晕
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            starColor.copy(alpha = 0.52f * nodeAlpha),
                            starColor.copy(alpha = 0.14f * nodeAlpha),
                            starColor.copy(alpha = 0f)
                        ),
                        center = pos,
                        radius = haloRadius
                    ),
                    center = pos,
                    radius = haloRadius
                )

                // 置顶星辰或选中星辰的轨道星环
                if (neuron.pinned || isSelected) {
                    drawCircle(
                        color = (if (isSelected) colors.accent else colors.starGold).copy(alpha = 0.72f * nodeAlpha),
                        radius = coreRadius * 1.65f,
                        center = pos,
                        style = Stroke(width = if (isSelected) 2.2f else 1.4f)
                    )
                }

                // 星辰内核
                drawCircle(
                    color = starColor.copy(alpha = 0.95f * nodeAlpha),
                    radius = coreRadius,
                    center = pos
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.85f * nodeAlpha),
                    radius = coreRadius * 0.42f,
                    center = pos
                )

                val showLabel = isSelected || isNeighbor || neuron.pinned || neurons.size <= 14 || zoom >= 1.20f
                if (showLabel && !isDimmed) {
                    labelQueue.add(Triple(neuron, pos, coreRadius))
                }
            }

            // 5. 智能防叠字星标：选中星与置顶星优先，其余标签若在下方碰撞则自动优雅翻到星辰上方
            val drawnRects = mutableListOf<Rect>()
            val prioritizedLabels = labelQueue.sortedByDescending { (neuron, _, _) ->
                when {
                    neuron.id == selectedNeuronId -> 4
                    neuron.id in selectedNeighborIds -> 3
                    neuron.pinned -> 2
                    else -> 1
                }
            }
            prioritizedLabels.forEach { (neuron, pos, coreRadius) ->
                val isSelected = neuron.id == selectedNeuronId
                val shortTitle = formatStarLabel(neuron.fact)
                val layout = textMeasurer.measure(
                    text = shortTitle,
                    style = TextStyle(
                        color = colors.inkPrimary.copy(alpha = if (isSelected) 1f else 0.82f),
                        fontSize = if (isSelected) 12.sp else 10.5.sp
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val lw = layout.size.width.toFloat()
                val lh = layout.size.height.toFloat()
                val left = (pos.x - lw / 2f).coerceIn(8f, (w - lw - 8f).coerceAtLeast(8f))
                val belowTop = pos.y + coreRadius + 7f
                val aboveTop = pos.y - coreRadius - lh - 7f

                val belowRect = Rect(left - 4f, belowTop - 2f, left + lw + 4f, belowTop + lh + 2f)
                val aboveRect = Rect(left - 4f, aboveTop - 2f, left + lw + 4f, aboveTop + lh + 2f)

                val chosenTop = when {
                    drawnRects.none { it.overlaps(belowRect) } -> {
                        drawnRects.add(belowRect)
                        belowTop
                    }
                    aboveTop >= 8f && drawnRects.none { it.overlaps(aboveRect) } -> {
                        drawnRects.add(aboveRect)
                        aboveTop
                    }
                    isSelected -> {
                        drawnRects.add(belowRect)
                        belowTop
                    }
                    else -> null
                }

                if (chosenTop != null) {
                    drawText(
                        textLayoutResult = layout,
                        topLeft = Offset(x = left, y = chosenTop)
                    )
                }
            }
        }

        // 空星空诗意引导
        if (neurons.isEmpty()) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                AvatarSlot(
                    registry = avatarRegistry,
                    avatarId = avatarId,
                    signal = AvatarSignal(activity = AvatarActivityState.IDLE, showFace = true),
                    size = 76.dp
                )
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "这片星空正等着第一颗回忆亮起",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.inkPrimary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "回到「此刻」随口聊聊你的日常与喜好，它们会在这里化作互相连线的发光星辰。",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkSecondary
                )
            }
        } else {
            // 右上角一键居中复位按钮
            Surface(
                shape = CircleShape,
                color = colors.glassSurface,
                border = BorderStroke(0.75.dp, colors.hairline),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp)
            ) {
                IconButton(
                    onClick = {
                        panOffset = Offset.Zero
                        zoom = 1f
                    },
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CenterFocusWeak,
                        contentDescription = "居中复位星图",
                        tint = colors.inkSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // 左上角轻提示
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = colors.glassSurface,
                border = BorderStroke(0.75.dp, colors.hairline),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(12.dp)
            ) {
                Text(
                    text = "拖动漫游 · 点星看回忆",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.inkSecondary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }
}

private fun categoryStarColor(category: String, colors: StationeryColors): Color = when (category) {
    "PERSON" -> colors.starRose
    "PREFERENCE" -> colors.starGold
    "PROMISE" -> colors.accent
    "COMPANION" -> colors.accent
    "SHARED" -> colors.starViolet
    "EMOTION" -> colors.starViolet
    "HABIT" -> colors.starSage
    "WORLD" -> colors.starSky
    else -> colors.starGold
}

private fun formatStarLabel(fact: String): String {
    val clean = fact.trim()
    return if (clean.length <= 8) clean else clean.take(8) + "…"
}

/**
 * 确定性黄金螺旋 + 轻度突触引力/节点斥力松弛算法：
 * 保证有突触关联的记忆彼此靠近形成星座，同时星辰与文字标签之间保持舒展清晰的间距。
 */
private fun computeConstellationLayout(
    neurons: List<MemoryNeuronEntity>,
    edges: List<SynapseEdgeEntity>
): Map<Long, Offset> {
    if (neurons.isEmpty()) return emptyMap()
    if (neurons.size == 1) return mapOf(neurons.first().id to Offset.Zero)

    val positions = HashMap<Long, Offset>(neurons.size)
    val goldenAngle = 2.3999632f
    neurons.forEachIndexed { idx, neuron ->
        val radius = 0.28f + 0.68f * sqrt((idx + 0.5f) / neurons.size.toFloat())
        val angle = idx * goldenAngle + (neuron.id % 7) * 0.14f
        positions[neuron.id] = Offset(cos(angle) * radius, sin(angle) * radius)
    }

    // 22 轮轻量物理松弛：相连神经元轻度靠拢，所有节点保持清晰防撞字间距
    val ids = neurons.map { it.id }
    repeat(22) {
        val forces = HashMap<Long, Offset>(ids.size)
        ids.forEach { forces[it] = Offset.Zero }

        // 节点斥力（水平标签稍宽，适当加大最小舒展距离）
        for (i in ids.indices) {
            for (j in i + 1 until ids.size) {
                val a = ids[i]
                val b = ids[j]
                val pa = positions[a] ?: continue
                val pb = positions[b] ?: continue
                val dx = pa.x - pb.x
                val dy = pa.y - pb.y
                val dist = hypot(dx, dy).coerceAtLeast(0.08f)
                if (dist < 0.56f) {
                    val push = (0.56f - dist) * 0.14f
                    val fx = (dx / dist) * push
                    val fy = (dy / dist) * push * 1.15f
                    forces[a] = forces[a]!! + Offset(fx, fy)
                    forces[b] = forces[b]!! - Offset(fx, fy)
                }
            }
        }

        // 突触引力
        edges.forEach { edge ->
            val pa = positions[edge.fromNeuronId] ?: return@forEach
            val pb = positions[edge.toNeuronId] ?: return@forEach
            val dx = pb.x - pa.x
            val dy = pb.y - pa.y
            val dist = hypot(dx, dy).coerceAtLeast(0.05f)
            if (dist > 0.42f) {
                val pull = (dist - 0.42f) * 0.06f
                val fx = (dx / dist) * pull
                val fy = (dy / dist) * pull
                forces[edge.fromNeuronId] = forces[edge.fromNeuronId]!! + Offset(fx, fy)
                forces[edge.toNeuronId] = forces[edge.toNeuronId]!! - Offset(fx, fy)
            }
        }

        ids.forEach { id ->
            val p = positions[id]!! + forces[id]!!
            positions[id] = Offset(p.x.coerceIn(-0.96f, 0.96f), p.y.coerceIn(-0.96f, 0.96f))
        }
    }

    return positions
}
