package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.example.R
import com.example.ui.theme.LocalStationeryColors
import kotlin.math.PI
import kotlin.math.sin

/**
 * 樱花粉白 / 玫瑰丝绒云朵呼吸背景：
 * - 底层采用高清手绘水彩粉白云幕（白天：草莓奶白 + 柔雾樱花云朵与飘瓣；夜晚：玫瑰梅子夜幕 + 香槟星云）；
 * - 叠层仅保留极轻盈的微光星点缓慢呼吸闪烁，彻底告别色块发灰与渐变断层，中央留白通透护眼。
 */
@Composable
fun AmbientAuraBackground(
    modifier: Modifier = Modifier,
    intensity: Float = 1f,
    content: @Composable BoxScope.() -> Unit
) {
    val colors = LocalStationeryColors.current
    val transition = rememberInfiniteTransition(label = "ambient_sparkles")
    val phaseState = transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 9000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sparkle_phase"
    )

    // 分布在顶部与底角云层附近的轻盈星芒（中央保持干净留白）
    val sparkles = remember {
        listOf(
            SparkleSeed(0.14f, 0.11f, 3.6f, 0.0f),
            SparkleSeed(0.84f, 0.09f, 4.2f, 1.3f),
            SparkleSeed(0.28f, 0.19f, 2.4f, 2.5f),
            SparkleSeed(0.76f, 0.22f, 2.8f, 3.8f),
            SparkleSeed(0.12f, 0.87f, 3.2f, 4.9f),
            SparkleSeed(0.88f, 0.85f, 3.8f, 5.6f)
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvas)
    ) {
        Image(
            painter = painterResource(
                id = if (colors.isDark) R.drawable.img_bg_rose_night else R.drawable.img_bg_sakura_day
            ),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        // 极轻度柔光纱幕，确保正文与对话气泡始终清晰通透
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    colors.canvas.copy(alpha = if (colors.isDark) 0.18f else 0.08f)
                )
        )

        // 轻盈呼吸微星点缀（只在 DrawScope 读取动画值，零额外重组）
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (w <= 2f || h <= 2f) return@Canvas

            val phase = phaseState.value
            val boost = intensity.coerceIn(0.6f, 1.3f)
            val baseColor = if (colors.isDark) Color(0xFFFFE4EC) else Color(0xFFFF9DB9)

            sparkles.forEach { s ->
                val wave = 0.5f + 0.5f * sin(phase + s.offset)
                val alpha = ((if (colors.isDark) 0.22f else 0.26f) + wave * 0.34f) * boost
                val cx = w * s.nx
                val cy = h * s.ny + sin(phase * 0.5f + s.offset) * 5f
                val arm = s.radius * (0.85f + 0.3f * wave) * density
                val stroke = (1.1f * density).coerceAtLeast(1.4f)
                val drawColor = baseColor.copy(alpha = alpha.coerceIn(0f, 0.78f))

                drawLine(
                    color = drawColor,
                    start = Offset(cx - arm, cy),
                    end = Offset(cx + arm, cy),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = drawColor,
                    start = Offset(cx, cy - arm),
                    end = Offset(cx, cy + arm),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
            }
        }

        content()
    }
}

private data class SparkleSeed(
    val nx: Float,
    val ny: Float,
    val radius: Float,
    val offset: Float
)
