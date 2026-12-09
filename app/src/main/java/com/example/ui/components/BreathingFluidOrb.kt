package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalStationeryColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class OrbState {
    IDLE,       // 静待：奶甜慢呼吸 + 自然眨眼
    LISTENING,  // 倾听：眼睛微亮靠近你，腮红更粉嫩
    THINKING    // 思考：小星芒流转，柔粉光波加速律动
}

/**
 * 可爱有生命感的「粉白草莓奶油呼吸精灵球」：
 * - 软糯粉白流体球体 + 柔光樱花外晕 + 顶部奶白高光；
 * - 尺寸足够大时呈现极温柔的弯弯笑眼、自然眨眼与淡粉害羞腮红，自带甜暖伴侣呼吸感！
 */
@Composable
fun BreathingFluidOrb(
    state: OrbState,
    size: Dp = 116.dp,
    showCuteFace: Boolean = size >= 44.dp,
    modifier: Modifier = Modifier
) {
    val colors = LocalStationeryColors.current
    val transition = rememberInfiniteTransition(label = "fluid_orb")

    val phaseState = transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orb_phase"
    )

    val fastPhaseState = transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orb_fast_phase"
    )

    val breathState = transition.animateFloat(
        initialValue = 0.95f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_breath"
    )

    // 每 4.2 秒自然眨一次眼
    val blinkCycleState = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orb_blink"
    )

    val energyState = animateFloatAsState(
        targetValue = when (state) {
            OrbState.IDLE -> 0.30f
            OrbState.LISTENING -> 0.65f
            OrbState.THINKING -> 1.0f
        },
        animationSpec = tween(durationMillis = 450),
        label = "orb_energy"
    )

    Canvas(modifier = modifier.size(size)) {
        val minDim = this.size.minDimension
        if (minDim <= 2f) return@Canvas

        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        val breath = breathState.value
        val energy = energyState.value
        val activePhase = phaseState.value + fastPhaseState.value * energy * 0.55f
        val floatY = sin(phaseState.value) * minDim * 0.025f
        val orbCy = cy + floatY
        val baseRadius = (minDim * 0.34f * breath).coerceAtLeast(2f)

        // 1. 棉花糖樱花粉外晕（同色系零透明收边，杜绝灰黑杂边）
        val haloRadius = (minDim * (0.49f + 0.03f * energy) * breath).coerceAtLeast(2f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFFFFA8C2).copy(alpha = if (colors.isDark) 0.42f else 0.32f),
                    Color(0xFFFFD8E6).copy(alpha = if (colors.isDark) 0.14f else 0.18f),
                    Color(0xFFFFD8E6).copy(alpha = 0f)
                ),
                center = Offset(cx, orbCy),
                radius = haloRadius
            ),
            center = Offset(cx, orbCy),
            radius = haloRadius
        )

        // 2. 柔雾蜜桃粉外层流体瓣
        val secondaryBlob = buildPlushBlobPath(
            cx = cx + cos(activePhase) * minDim * 0.02f,
            cy = orbCy + sin(activePhase) * minDim * 0.02f,
            baseRadius = baseRadius * 1.07f,
            phase = -activePhase * 1.05f,
            wobble = 0.035f + 0.04f * energy
        )
        drawPath(
            path = secondaryBlob,
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFFFFD7E4).copy(alpha = 0.78f),
                    Color(0xFFFFB2C8).copy(alpha = 0.40f),
                    Color(0xFFFFB2C8).copy(alpha = 0f)
                ),
                center = Offset(cx - baseRadius * 0.15f, orbCy - baseRadius * 0.18f),
                radius = (baseRadius * 1.35f).coerceAtLeast(2f)
            )
        )

        // 3. 主体：草莓牛奶软糯流体球
        val mainBlob = buildPlushBlobPath(
            cx = cx,
            cy = orbCy,
            baseRadius = baseRadius,
            phase = activePhase,
            wobble = 0.030f + 0.042f * energy
        )
        val highlightCenter = Offset(
            x = cx - baseRadius * 0.26f + cos(activePhase) * baseRadius * 0.08f,
            y = orbCy - baseRadius * 0.30f + sin(activePhase) * baseRadius * 0.08f
        )
        drawPath(
            path = mainBlob,
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFFFFFFFF),
                    Color(0xFFFFEBF1),
                    Color(0xFFFFBFD2),
                    Color(0xFFF38CA8)
                ),
                center = highlightCenter,
                radius = (baseRadius * 1.48f).coerceAtLeast(2f)
            )
        )

        // 4. 顶部果冻光泽高光
        val jellyOffset = Offset(cx - baseRadius * 0.26f, orbCy - baseRadius * 0.32f)
        val jellyRadius = (baseRadius * 0.42f).coerceAtLeast(1f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.90f),
                    Color.White.copy(alpha = 0.12f),
                    Color.White.copy(alpha = 0f)
                ),
                center = jellyOffset,
                radius = jellyRadius
            ),
            center = jellyOffset,
            radius = jellyRadius
        )

        // 5. 可爱治愈小表情（软萌腮红 + 自然眨眼/温柔弯眼）
        if (showCuteFace) {
            val eyeColor = Color(0xFF5A3743)
            val blushColor = Color(0xFFFF7AA2).copy(alpha = if (state == OrbState.LISTENING) 0.42f else 0.28f)
            val blushFade = Color(0xFFFF7AA2).copy(alpha = 0f)
            val eyeSpacing = baseRadius * 0.30f
            val eyeY = orbCy + baseRadius * 0.02f
            val blushY = orbCy + baseRadius * 0.16f
            val blushRadius = (baseRadius * 0.17f).coerceAtLeast(1f)

            // 左右害羞小腮红
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(blushColor, blushFade),
                    center = Offset(cx - eyeSpacing * 1.32f, blushY),
                    radius = blushRadius
                ),
                center = Offset(cx - eyeSpacing * 1.32f, blushY),
                radius = blushRadius
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(blushColor, blushFade),
                    center = Offset(cx + eyeSpacing * 1.32f, blushY),
                    radius = blushRadius
                ),
                center = Offset(cx + eyeSpacing * 1.32f, blushY),
                radius = blushRadius
            )

            val isBlinking = blinkCycleState.value in 0.92f..0.97f
            val strokeW = (baseRadius * 0.085f).coerceAtLeast(1.6f)

            if (isBlinking || state == OrbState.THINKING) {
                // 温柔弯弯月牙笑眼（眨眼或思考回味时）
                val arcW = baseRadius * 0.22f
                val arcH = baseRadius * 0.16f
                listOf(-eyeSpacing, eyeSpacing).forEach { dx ->
                    drawArc(
                        color = eyeColor,
                        startAngle = 200f,
                        sweepAngle = 140f,
                        useCenter = false,
                        topLeft = Offset(cx + dx - arcW / 2f, eyeY - arcH / 2f),
                        size = Size(arcW, arcH),
                        style = Stroke(width = strokeW, cap = StrokeCap.Round)
                    )
                }
            } else {
                // 水灵灵圆润小黑豆眼 + 白色高光点
                val eyeR = (baseRadius * 0.095f).coerceAtLeast(1.8f)
                listOf(-eyeSpacing, eyeSpacing).forEach { dx ->
                    val ex = cx + dx
                    drawCircle(color = eyeColor, radius = eyeR, center = Offset(ex, eyeY))
                    drawCircle(
                        color = Color.White.copy(alpha = 0.92f),
                        radius = (eyeR * 0.36f).coerceAtLeast(0.8f),
                        center = Offset(ex - eyeR * 0.28f, eyeY - eyeR * 0.28f)
                    )
                }
            }

            // 极浅温柔微笑小弧线
            val smileW = baseRadius * 0.20f
            val smileH = baseRadius * 0.12f
            drawArc(
                color = eyeColor.copy(alpha = 0.78f),
                startAngle = 20f,
                sweepAngle = 140f,
                useCenter = false,
                topLeft = Offset(cx - smileW / 2f, orbCy + baseRadius * 0.13f),
                size = Size(smileW, smileH),
                style = Stroke(width = (strokeW * 0.85f).coerceAtLeast(1.3f), cap = StrokeCap.Round)
            )
        }

        // 6. 右上方一颗缓慢闪烁的甜金小星芒，点亮浪漫氛围
        if (minDim >= 96f) {
            val sparkAlpha = 0.50f + 0.45f * sin(phaseState.value * 2f)
            val sx = cx + baseRadius * 0.92f
            val sy = orbCy - baseRadius * 0.72f
            val sr = baseRadius * 0.13f
            val sparkColor = Color(0xFFFFD18A).copy(alpha = sparkAlpha)
            drawLine(
                color = sparkColor,
                start = Offset(sx - sr, sy),
                end = Offset(sx + sr, sy),
                strokeWidth = 2.4f,
                cap = StrokeCap.Round
            )
            drawLine(
                color = sparkColor,
                start = Offset(sx, sy - sr),
                end = Offset(sx, sy + sr),
                strokeWidth = 2.4f,
                cap = StrokeCap.Round
            )
        }
    }
}

private fun buildPlushBlobPath(
    cx: Float,
    cy: Float,
    baseRadius: Float,
    phase: Float,
    wobble: Float
): Path {
    val steps = 48
    val points = Array(steps) { i ->
        val angle = (i.toFloat() / steps) * (2.0 * PI).toFloat()
        val modulation =
            1f +
                wobble * sin(angle * 3f + phase) +
                (wobble * 0.55f) * cos(angle * 2f - phase * 1.2f)
        val r = baseRadius * modulation
        Offset(cx + cos(angle) * r, cy + sin(angle) * r)
    }

    return Path().apply {
        val firstMid = Offset(
            (points.last().x + points.first().x) / 2f,
            (points.last().y + points.first().y) / 2f
        )
        moveTo(firstMid.x, firstMid.y)
        for (i in points.indices) {
            val current = points[i]
            val next = points[(i + 1) % points.size]
            val mid = Offset((current.x + next.x) / 2f, (current.y + next.y) / 2f)
            quadraticTo(current.x, current.y, mid.x, mid.y)
        }
        close()
    }
}
