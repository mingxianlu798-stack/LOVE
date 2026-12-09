package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.core.architecture.AvatarActivityState
import com.example.core.architecture.AvatarKind
import com.example.core.architecture.AvatarRegistry
import com.example.core.architecture.AvatarRenderer
import com.example.core.architecture.AvatarSignal
import com.example.ui.theme.LocalStationeryColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 统一形象宿主插槽（AvatarSlot）：
 * 全应用所有需要展示「拾月」的位置统一通过本组件渲染，
 * 未来切换 2D 精灵、动态立绘、Live2D、3D VRM 或实时视频化身时，业务页面零改动。
 */
@Composable
fun AvatarSlot(
    registry: AvatarRegistry,
    avatarId: String,
    signal: AvatarSignal = AvatarSignal(),
    size: Dp = 116.dp,
    modifier: Modifier = Modifier
) {
    val renderer = registry.resolve(avatarId)
    renderer.Render(
        signal = signal,
        size = size,
        modifier = modifier
    )
}

/**
 * 内存级立绘缓存 + 自动纯白背景边缘抠图（保留衣服/高光内部纯白，只抠除连通四边的纯白背景）。
 */
private object Live2DAvatarBitmapCache {
    private val cache = ConcurrentHashMap<String, ImageBitmap>()

    suspend fun load(context: Context, assetFileName: String): ImageBitmap? {
        cache[assetFileName]?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                context.assets.open("avatars/$assetFileName").use { stream ->
                    val opts = BitmapFactory.Options().apply {
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    }
                    val decoded = BitmapFactory.decodeStream(stream, null, opts) ?: return@runCatching null
                    val processed = keyOutWhiteBorderBackground(decoded)
                    val img = processed.asImageBitmap()
                    cache[assetFileName] = img
                    img
                }
            }.getOrNull()
        }
    }

    private fun keyOutWhiteBorderBackground(src: Bitmap): Bitmap {
        val w = src.width
        val h = src.height
        if (w <= 4 || h <= 4) return src

        val mutable = if (src.isMutable && src.config == Bitmap.Config.ARGB_8888) {
            src
        } else {
            src.copy(Bitmap.Config.ARGB_8888, true)
        }
        val pixels = IntArray(w * h)
        mutable.getPixels(pixels, 0, w, 0, 0, w, h)

        // 如果四角已经是透明图，直接返回原图
        val corners = intArrayOf(
            pixels[0],
            pixels[w - 1],
            pixels[(h - 1) * w],
            pixels[h * w - 1]
        )
        val hasTransparentCorner = corners.any { ((it ushr 24) and 0xFF) < 200 }
        if (hasTransparentCorner) return mutable

        fun isNearWhiteBg(argb: Int): Boolean {
            val a = (argb ushr 24) and 0xFF
            if (a < 200) return true
            val r = (argb ushr 16) and 0xFF
            val g = (argb ushr 8) and 0xFF
            val b = argb and 0xFF
            val maxC = maxOf(r, g, b)
            val minC = minOf(r, g, b)
            return minC >= 245 && (maxC - minC) <= 10
        }

        val visited = BooleanArray(w * h)
        val queue = IntArray(w * h)
        var head = 0
        var tail = 0

        fun enqueueIfWhite(x: Int, y: Int) {
            val idx = y * w + x
            if (!visited[idx] && isNearWhiteBg(pixels[idx])) {
                visited[idx] = true
                queue[tail++] = idx
            }
        }

        for (x in 0 until w) {
            enqueueIfWhite(x, 0)
            enqueueIfWhite(x, h - 1)
        }
        for (y in 1 until h - 1) {
            enqueueIfWhite(0, y)
            enqueueIfWhite(w - 1, y)
        }

        while (head < tail) {
            val idx = queue[head++]
            pixels[idx] = pixels[idx] and 0x00FFFFFF
            val x = idx % w
            val y = idx / w
            if (x > 0) enqueueIfWhite(x - 1, y)
            if (x < w - 1) enqueueIfWhite(x + 1, y)
            if (y > 0) enqueueIfWhite(x, y - 1)
            if (y < h - 1) enqueueIfWhite(x, y + 1)
        }

        // 1 像素柔和羽化边缘，消除白边锯齿
        for (y in 1 until h - 1) {
            for (x in 1 until w - 1) {
                val idx = y * w + x
                if (visited[idx]) continue
                val touchesBg = visited[idx - 1] || visited[idx + 1] || visited[idx - w] || visited[idx + w]
                if (!touchesBg) continue
                val argb = pixels[idx]
                val r = (argb ushr 16) and 0xFF
                val g = (argb ushr 8) and 0xFF
                val b = argb and 0xFF
                val luma = (r * 299 + g * 587 + b * 114) / 1000
                if (luma >= 228) {
                    val softAlpha = ((255 - luma) * 7).coerceIn(28, 200)
                    pixels[idx] = (softAlpha shl 24) or (argb and 0x00FFFFFF)
                }
            }
        }

        mutable.setPixels(pixels, 0, w, 0, 0, w, h)
        return mutable
    }
}

/**
 * 类 Live2D 动态立绘渲染器（从 app/src/main/assets/avatars/ 加载）：
 * - 自带呼吸起伏（锚定脚底自然呼吸）、轻盈微倾摆动、思考/倾听樱花微光；
 * - 支持点击互动：轻触时俏皮弹跳微歪头 + 飘出温柔小爱心与星芒；
 * - 小尺寸自动切换柔光半身头像框，大尺寸呈现完整透明抠图动态立绘。
 */
class AssetLive2DAvatarRenderer(
    override val id: String,
    override val displayName: String,
    override val tagline: String,
    val assetFileName: String
) : AvatarRenderer {
    override val kind: AvatarKind = AvatarKind.ILLUSTRATION

    @Composable
    override fun Render(
        signal: AvatarSignal,
        size: Dp,
        modifier: Modifier
    ) {
        val context = LocalContext.current
        val colors = LocalStationeryColors.current
        val haptic = LocalHapticFeedback.current

        val imageBitmap by produceState<ImageBitmap?>(initialValue = null, assetFileName) {
            value = Live2DAvatarBitmapCache.load(context, assetFileName)
        }

        val transition = rememberInfiniteTransition(label = "live2d_$id")
        val breathScaleY by transition.animateFloat(
            initialValue = 0.986f,
            targetValue = 1.020f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3400, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "live2d_breath"
        )
        val swayAngle by transition.animateFloat(
            initialValue = -1.6f,
            targetValue = 1.6f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 5200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "live2d_sway"
        )
        val floatPhaseState = transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 4800, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "live2d_float_phase"
        )

        val energy by animateFloatAsState(
            targetValue = when (signal.activity) {
                AvatarActivityState.IDLE -> 0.35f
                AvatarActivityState.LISTENING -> 0.70f
                AvatarActivityState.THINKING -> 1.0f
                AvatarActivityState.SPEAKING -> (0.80f + signal.audioAmplitude * 0.2f).coerceIn(0.8f, 1f)
            },
            animationSpec = tween(durationMillis = 360),
            label = "live2d_energy"
        )

        // 点击互动状态（弹跳 + 俏皮歪头 + 飘出温柔星芒）
        var tapCount by remember { mutableIntStateOf(0) }
        val tapScale = remember { Animatable(1f) }
        val tapTilt = remember { Animatable(0f) }
        val sparkProgress = remember { Animatable(1f) }

        LaunchedEffect(tapCount) {
            if (tapCount == 0) return@LaunchedEffect
            val dir = if (tapCount % 2 == 0) 1f else -1f
            tapScale.snapTo(1.09f)
            tapTilt.snapTo(dir * 5.2f)
            sparkProgress.snapTo(0f)
            tapScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
        LaunchedEffect(tapCount) {
            if (tapCount == 0) return@LaunchedEffect
            tapTilt.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessLow
                )
            )
        }
        LaunchedEffect(tapCount) {
            if (tapCount == 0) return@LaunchedEffect
            sparkProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 950, easing = FastOutSlowInEasing)
            )
        }

        val isCompactBadge = size < 92.dp
        val interactiveModifier = if (size >= 44.dp) {
            modifier
                .size(size)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    tapCount++
                }
        } else {
            modifier.size(size)
        }

        Box(
            modifier = interactiveModifier,
            contentAlignment = Alignment.Center
        ) {
            // 柔和樱花背景呼吸光晕
            Canvas(modifier = Modifier.fillMaxSize()) {
                val minDim = this.size.minDimension
                if (minDim <= 2f) return@Canvas
                val radius = (minDim * (0.48f + 0.03f * energy)).coerceAtLeast(2f)
                val center = Offset(this.size.width / 2f, this.size.height * 0.52f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFFFB6CE).copy(alpha = if (colors.isDark) 0.34f else 0.28f),
                            Color(0xFFFFDCE8).copy(alpha = if (colors.isDark) 0.10f else 0.14f),
                            Color(0xFFFFDCE8).copy(alpha = 0f)
                        ),
                        center = center,
                        radius = radius
                    ),
                    center = center,
                    radius = radius
                )
            }

            val bmp = imageBitmap
            if (bmp == null) {
                // 异步解码前的瞬间回退为柔和呼吸球，零闪烁
                BreathingFluidOrb(
                    state = if (signal.activity == AvatarActivityState.THINKING) OrbState.THINKING else OrbState.IDLE,
                    size = size,
                    showCuteFace = signal.showFace && size >= 44.dp
                )
            } else if (isCompactBadge) {
                // 小尺寸（顶栏 / 设置预览 / 思考小徽章）：柔光圆形半身像，清晰露出五官
                Box(
                    modifier = Modifier
                        .size(size * 0.92f)
                        .graphicsLayer {
                            scaleX = tapScale.value
                            scaleY = breathScaleY * tapScale.value
                            rotationZ = swayAngle * 0.65f + tapTilt.value
                            transformOrigin = TransformOrigin(0.5f, 0.85f)
                        }
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    Color(0xFFFFF3F7),
                                    Color(0xFFFFDCE8)
                                )
                            )
                        ),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Image(
                        bitmap = bmp,
                        contentDescription = displayName,
                        contentScale = ContentScale.Crop,
                        alignment = Alignment.TopCenter,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            } else {
                // 大尺寸舞台（欢迎页 / 主舞台）：完整透明抠图动态立绘，支持呼吸起伏与微倾
                Image(
                    bitmap = bmp,
                    contentDescription = displayName,
                    contentScale = ContentScale.Fit,
                    alignment = Alignment.BottomCenter,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val activeSway = swayAngle * (0.85f + energy * 0.45f)
                            scaleX = (1f + (breathScaleY - 1f) * 0.35f) * tapScale.value
                            scaleY = breathScaleY * tapScale.value
                            rotationZ = activeSway + tapTilt.value
                            translationY = sin(floatPhaseState.value) * 3.5f
                            transformOrigin = TransformOrigin(0.5f, 0.92f)
                        }
                )
            }

            // 点击互动时飘起的樱粉星芒与小圆光点
            if (tapCount > 0 && sparkProgress.value < 0.99f) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val minDim = this.size.minDimension
                    if (minDim <= 2f) return@Canvas
                    val p = sparkProgress.value
                    val fade = (1f - p).coerceIn(0f, 1f)
                    val cx = this.size.width / 2f
                    val cy = this.size.height * 0.38f
                    val sparkSpots = listOf(
                        Offset(cx - minDim * 0.28f, cy - p * minDim * 0.22f),
                        Offset(cx + minDim * 0.30f, cy - minDim * 0.08f - p * minDim * 0.26f),
                        Offset(cx + minDim * 0.06f, cy - minDim * 0.24f - p * minDim * 0.20f)
                    )
                    sparkSpots.forEachIndexed { i, pt ->
                        val r = (minDim * (0.045f - i * 0.006f)).coerceAtLeast(2f)
                        val color = if (i % 2 == 0) Color(0xFFFF7AA6).copy(alpha = fade * 0.92f)
                        else Color(0xFFFFD384).copy(alpha = fade * 0.92f)
                        drawLine(
                            color = color,
                            start = Offset(pt.x - r, pt.y),
                            end = Offset(pt.x + r, pt.y),
                            strokeWidth = 2.4f,
                            cap = StrokeCap.Round
                        )
                        drawLine(
                            color = color,
                            start = Offset(pt.x, pt.y - r),
                            end = Offset(pt.x, pt.y + r),
                            strokeWidth = 2.4f,
                            cap = StrokeCap.Round
                        )
                    }
                }
            }
        }
    }
}

// BEGIN AUTO-REGISTERED 3D AVATARS
val autoRegistered3DAvatars: List<AvatarRenderer> = listOf(
    ThreeVrm3DAvatarRenderer(
        id = "shiyue_vrm_default",
        displayName = "拾月·3D原身",
        tagline = "开源 VRM 1.0 二次元 3D 实时骨骼，支持眨眼、发丝物理与情绪表情",
        modelFileName = "shiyue_vrm_default.vrm",
        isUserImported = false
    )
)
// END AUTO-REGISTERED 3D AVATARS

// BEGIN AUTO-REGISTERED LIVE2D AVATARS
val autoRegisteredLive2DAvatars: List<AvatarRenderer> = listOf(
    AssetLive2DAvatarRenderer(
        id = "shiyue_sakura_live2d",
        displayName = "樱雪拾月",
        tagline = "樱花粉白 Live2D 动态立绘，呼吸微倾可轻触互动",
        assetFileName = "shiyue_sakura_live2d.png"
    )
)
// END AUTO-REGISTERED LIVE2D AVATARS

/**
 * 内置形象 1：草莓奶油呼吸精灵球（经典默认形象）。
 */
object StrawberryOrbAvatarRenderer : AvatarRenderer {
    override val id: String = AvatarRegistry.DEFAULT_AVATAR_ID
    override val displayName: String = "草莓奶油球"
    override val tagline: String = "软糯粉白流体呼吸精灵，温暖治愈"
    override val kind: AvatarKind = AvatarKind.PROCEDURAL_2D

    @Composable
    override fun Render(
        signal: AvatarSignal,
        size: Dp,
        modifier: Modifier
    ) {
        val orbState = when (signal.activity) {
            AvatarActivityState.IDLE -> OrbState.IDLE
            AvatarActivityState.LISTENING -> OrbState.LISTENING
            AvatarActivityState.THINKING,
            AvatarActivityState.SPEAKING -> OrbState.THINKING
        }
        BreathingFluidOrb(
            state = orbState,
            size = size,
            showCuteFace = signal.showFace && size >= 44.dp,
            modifier = modifier
        )
    }
}

/**
 * 内置形象 2：月光樱花灵（演示「一核多肢」形象热插拔能力的第二套内置形象）。
 * 带有弯月星光头环、星眸眨眼与口型同步预留，后续 Live2D / 3D VRM 遵循完全一致的 [AvatarSignal] 接口。
 */
object MoonlightHaloAvatarRenderer : AvatarRenderer {
    override val id: String = AvatarRegistry.MOONLIGHT_HALO_ID
    override val displayName: String = "月光樱花灵"
    override val tagline: String = "月牙光环星眸小精灵，轻盈梦幻"
    override val kind: AvatarKind = AvatarKind.PROCEDURAL_2D

    @Composable
    override fun Render(
        signal: AvatarSignal,
        size: Dp,
        modifier: Modifier
    ) {
        val colors = LocalStationeryColors.current
        val transition = rememberInfiniteTransition(label = "moonlight_halo_avatar")

        val phaseState = transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 6200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "moon_phase"
        )
        val breathState = transition.animateFloat(
            initialValue = 0.96f,
            targetValue = 1.04f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "moon_breath"
        )
        val blinkState = transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 4600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "moon_blink"
        )
        val energyState = animateFloatAsState(
            targetValue = when (signal.activity) {
                AvatarActivityState.IDLE -> 0.25f
                AvatarActivityState.LISTENING -> 0.62f
                AvatarActivityState.THINKING -> 0.92f
                AvatarActivityState.SPEAKING -> (0.75f + signal.audioAmplitude * 0.25f).coerceIn(0.75f, 1f)
            },
            animationSpec = tween(durationMillis = 380),
            label = "moon_energy"
        )

        val showCuteFace = signal.showFace && size >= 44.dp

        Canvas(modifier = modifier.size(size)) {
            val minDim = this.size.minDimension
            if (minDim <= 2f) return@Canvas

            val phase = phaseState.value
            val breath = breathState.value
            val energy = energyState.value
            val cx = this.size.width / 2f
            val floatY = sin(phase) * minDim * 0.028f
            val cy = this.size.height * 0.54f + floatY
            val bodyR = (minDim * 0.31f * breath).coerceAtLeast(2f)

            // 1. 淡薰衣草樱粉月晕（同色系 alpha = 0f 收边，避免发灰）
            val auraR = (minDim * (0.48f + 0.03f * energy) * breath).coerceAtLeast(2f)
            val auraCenter = Offset(cx, cy - bodyR * 0.08f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFE5B8F4).copy(alpha = if (colors.isDark) 0.38f else 0.30f),
                        Color(0xFFFFCEE0).copy(alpha = if (colors.isDark) 0.16f else 0.20f),
                        Color(0xFFFFCEE0).copy(alpha = 0f)
                    ),
                    center = auraCenter,
                    radius = auraR
                ),
                center = auraCenter,
                radius = auraR
            )

            // 2. 悬浮暖金月牙头环（思考或说话时柔和闪耀）
            val haloY = cy - bodyR * 1.18f + sin(phase * 1.4f) * bodyR * 0.06f
            val haloW = (bodyR * 0.92f).coerceAtLeast(4f)
            val haloH = (bodyR * 0.28f).coerceAtLeast(2f)
            val haloGlowR = (bodyR * 0.55f).coerceAtLeast(2f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFFFE09E).copy(alpha = 0.28f + 0.22f * energy),
                        Color(0xFFFFE09E).copy(alpha = 0f)
                    ),
                    center = Offset(cx, haloY),
                    radius = haloGlowR
                ),
                center = Offset(cx, haloY),
                radius = haloGlowR
            )
            drawOval(
                color = Color(0xFFFFD480).copy(alpha = 0.85f + 0.15f * energy),
                topLeft = Offset(cx - haloW / 2f, haloY - haloH / 2f),
                size = Size(haloW, haloH),
                style = Stroke(width = (bodyR * 0.09f).coerceAtLeast(1.6f))
            )

            // 3. 左右轻盈樱花小缎带耳翼
            val wingSpread = bodyR * 0.86f
            val wingY = cy - bodyR * 0.28f
            val wingWobble = sin(phase * 1.6f) * bodyR * 0.08f
            listOf(-1f, 1f).forEach { dir ->
                val wingPath = Path().apply {
                    moveTo(cx + dir * bodyR * 0.62f, wingY)
                    quadraticTo(
                        cx + dir * (wingSpread + bodyR * 0.22f),
                        wingY - bodyR * 0.34f + wingWobble,
                        cx + dir * (wingSpread + bodyR * 0.04f),
                        wingY + bodyR * 0.26f + wingWobble
                    )
                    quadraticTo(
                        cx + dir * bodyR * 0.72f,
                        wingY + bodyR * 0.22f,
                        cx + dir * bodyR * 0.62f,
                        wingY
                    )
                    close()
                }
                drawPath(
                    path = wingPath,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color(0xFFFFDCEB).copy(alpha = 0.92f),
                            Color(0xFFD8B8F2).copy(alpha = 0.78f)
                        ),
                        start = Offset(cx, wingY - bodyR * 0.3f),
                        end = Offset(cx + dir * wingSpread, wingY + bodyR * 0.3f)
                    )
                )
            }

            // 4. 瓷白粉紫精灵主体（带顶部珍珠光泽）
            val bodyHighlight = Offset(cx - bodyR * 0.25f, cy - bodyR * 0.32f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFFFFFFF),
                        Color(0xFFFFF0F6),
                        Color(0xFFF3CAE6),
                        Color(0xFFD99ED6)
                    ),
                    center = bodyHighlight,
                    radius = (bodyR * 1.45f).coerceAtLeast(2f)
                ),
                center = Offset(cx, cy),
                radius = bodyR
            )

            // 顶部软光高光点
            val glossR = (bodyR * 0.34f).coerceAtLeast(1f)
            val glossCenter = Offset(cx - bodyR * 0.24f, cy - bodyR * 0.30f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.88f),
                        Color.White.copy(alpha = 0f)
                    ),
                    center = glossCenter,
                    radius = glossR
                ),
                center = glossCenter,
                radius = glossR
            )

            // 5. 星眸表情 + 害羞腮红 + 口型响应（为未来语音/视频通话预留口型同步）
            if (showCuteFace) {
                val eyeColor = Color(0xFF4F3450)
                val eyeSpacing = bodyR * 0.31f
                val eyeY = cy + bodyR * 0.02f + signal.gazeY.coerceIn(-1f, 1f) * bodyR * 0.04f
                val gazeShiftX = signal.gazeX.coerceIn(-1f, 1f) * bodyR * 0.05f
                val blushY = cy + bodyR * 0.17f
                val blushR = (bodyR * 0.17f).coerceAtLeast(1f)
                val blushMain = Color(0xFFFF82B2).copy(
                    alpha = if (signal.activity == AvatarActivityState.LISTENING) 0.44f else 0.30f
                )
                val blushFade = Color(0xFFFF82B2).copy(alpha = 0f)

                listOf(-1.30f, 1.30f).forEach { mul ->
                    val bx = cx + eyeSpacing * mul
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(blushMain, blushFade),
                            center = Offset(bx, blushY),
                            radius = blushR
                        ),
                        center = Offset(bx, blushY),
                        radius = blushR
                    )
                }

                val isBlinking = blinkState.value in 0.93f..0.97f
                val strokeW = (bodyR * 0.085f).coerceAtLeast(1.6f)
                if (isBlinking || signal.activity == AvatarActivityState.THINKING) {
                    val arcW = bodyR * 0.23f
                    val arcH = bodyR * 0.16f
                    listOf(-eyeSpacing, eyeSpacing).forEach { dx ->
                        drawArc(
                            color = eyeColor,
                            startAngle = 200f,
                            sweepAngle = 140f,
                            useCenter = false,
                            topLeft = Offset(cx + dx + gazeShiftX - arcW / 2f, eyeY - arcH / 2f),
                            size = Size(arcW, arcH),
                            style = Stroke(width = strokeW, cap = StrokeCap.Round)
                        )
                    }
                } else {
                    val eyeR = (bodyR * 0.10f).coerceAtLeast(1.8f)
                    listOf(-eyeSpacing, eyeSpacing).forEach { dx ->
                        val ex = cx + dx + gazeShiftX
                        drawCircle(color = eyeColor, radius = eyeR, center = Offset(ex, eyeY))
                        // 主星光高光
                        drawCircle(
                            color = Color.White.copy(alpha = 0.95f),
                            radius = (eyeR * 0.38f).coerceAtLeast(0.8f),
                            center = Offset(ex - eyeR * 0.26f, eyeY - eyeR * 0.26f)
                        )
                        // 底部极淡星点反光
                        drawCircle(
                            color = Color(0xFFFFE5F2).copy(alpha = 0.80f),
                            radius = (eyeR * 0.20f).coerceAtLeast(0.6f),
                            center = Offset(ex + eyeR * 0.25f, eyeY + eyeR * 0.28f)
                        )
                    }
                }

                val talkingOpen = if (signal.activity == AvatarActivityState.SPEAKING) {
                    signal.mouthOpen.coerceIn(0.25f, 1f)
                } else {
                    signal.mouthOpen.coerceIn(0f, 1f)
                }

                if (talkingOpen > 0.15f) {
                    val mw = (bodyR * 0.17f).coerceAtLeast(2f)
                    val mh = (bodyR * (0.09f + talkingOpen * 0.12f)).coerceAtLeast(2f)
                    drawOval(
                        color = Color(0xFFE06E96).copy(alpha = 0.85f),
                        topLeft = Offset(cx - mw / 2f, cy + bodyR * 0.15f),
                        size = Size(mw, mh)
                    )
                } else {
                    val smileW = bodyR * 0.20f
                    val smileH = bodyR * 0.11f
                    drawArc(
                        color = eyeColor.copy(alpha = 0.78f),
                        startAngle = 20f,
                        sweepAngle = 140f,
                        useCenter = false,
                        topLeft = Offset(cx - smileW / 2f, cy + bodyR * 0.14f),
                        size = Size(smileW, smileH),
                        style = Stroke(width = (strokeW * 0.85f).coerceAtLeast(1.3f), cap = StrokeCap.Round)
                    )
                }
            }

            // 6. 环绕小星芒（尺寸足够时渲染）
            if (minDim >= 90f) {
                val orbitX = cx + cos(phase) * bodyR * 1.12f
                val orbitY = cy - bodyR * 0.45f + sin(phase * 2f) * bodyR * 0.14f
                val starR = (bodyR * 0.12f).coerceAtLeast(1.5f)
                val starColor = Color(0xFFFFD78C).copy(alpha = 0.60f + 0.35f * sin(phase * 2f))
                drawLine(
                    color = starColor,
                    start = Offset(orbitX - starR, orbitY),
                    end = Offset(orbitX + starR, orbitY),
                    strokeWidth = 2.2f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = starColor,
                    start = Offset(orbitX, orbitY - starR),
                    end = Offset(orbitX, orbitY + starR),
                    strokeWidth = 2.2f,
                    cap = StrokeCap.Round
                )
            }
        }
    }
}
