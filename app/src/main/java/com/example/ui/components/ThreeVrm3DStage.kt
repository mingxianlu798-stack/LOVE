package com.example.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color as AndroidColor
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.core.architecture.AvatarActivityState
import com.example.core.architecture.AvatarKind
import com.example.core.architecture.AvatarRenderer
import com.example.core.architecture.AvatarSignal
import com.example.data.hub.CreativeHubRepository
import com.example.data.local.Avatar3DRepository
import com.example.ui.theme.LocalStationeryColors
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.util.Locale

private const val VIRTUAL_HOST = "appassets.androidplatform.net"
private const val STAGE_ENTRY_URL = "https://$VIRTUAL_HOST/stage/index.html"

enum class ModelAssetOrigin(val routePrefix: String, val badgeLabel: String) {
    BUILTIN_ASSET("builtin", "内置"),
    USER_IMPORTED("user", "已导入"),
    HUB_CACHE("hub", "中台云同步")
}

fun buildHubVirtualModelUrl(localFileName: String): String =
    "https://$VIRTUAL_HOST/${ModelAssetOrigin.HUB_CACHE.routePrefix}/$localFileName"

/**
 * 100% 离线 3D 二次元实时渲染器（Three.js + @pixiv/three-vrm v3）：
 * - 大舞台尺寸（>= 96.dp）：挂载硬件加速透明 WebGL2 舞台，实时渲染 VRM 0.x/1.0 与 GLB 模型，
 *   驱动自然眨眼、呼吸、SpringBone 发丝物理、拖拽视线追随、摸头/轻触互动、情绪 BlendShape、说话口型与配件骨骼挂载；
 * - 小尺寸图标位（< 96.dp，如顶栏与设置页列表）：呈现轻量樱光 3D 徽章，避免多 WebGL 上下文抢占显存。
 */
class ThreeVrm3DAvatarRenderer(
    override val id: String,
    override val displayName: String,
    override val tagline: String,
    val modelFileName: String,
    val isUserImported: Boolean = false,
    val assetOrigin: ModelAssetOrigin = if (isUserImported) ModelAssetOrigin.USER_IMPORTED else ModelAssetOrigin.BUILTIN_ASSET
) : AvatarRenderer {

    override val kind: AvatarKind = AvatarKind.VRM_3D

    val formatBadge: String
        get() = if (modelFileName.lowercase(Locale.ROOT).endsWith(".glb")) "GLB" else "VRM"

    fun virtualModelUrl(): String {
        return "https://$VIRTUAL_HOST/${assetOrigin.routePrefix}/$modelFileName"
    }

    @Composable
    override fun Render(
        signal: AvatarSignal,
        size: Dp,
        modifier: Modifier
    ) {
        if (size < 96.dp) {
            Compact3DAvatarBadge(
                formatBadge = formatBadge,
                activity = signal.activity,
                size = size,
                modifier = modifier
            )
            return
        }

        ThreeVrm3DWebViewStage(
            modelUrl = virtualModelUrl(),
            signal = signal,
            modifier = modifier
        )
    }
}

@Composable
private fun Compact3DAvatarBadge(
    formatBadge: String,
    activity: AvatarActivityState,
    size: Dp,
    modifier: Modifier = Modifier
) {
    val colors = LocalStationeryColors.current
    val pulse by rememberInfiniteTransition(label = "compact_3d_pulse").animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (activity == AvatarActivityState.THINKING) 1100 else 2400,
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        colors.accentSoft,
                        colors.accent.copy(alpha = if (colors.isDark) 0.28f else 0.18f),
                        colors.glassSurface
                    )
                )
            )
            .border(
                width = 1.1.dp,
                brush = Brush.linearGradient(
                    listOf(colors.accent.copy(alpha = 0.65f), colors.sageAccent.copy(alpha = 0.45f))
                ),
                shape = CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(colors.accent.copy(alpha = 0.25f), Color.Transparent),
                    center = Offset(this.size.width * 0.5f, this.size.height * 0.44f),
                    radius = this.size.minDimension * 0.48f * pulse
                )
            )
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.AutoAwesome,
                contentDescription = "3D 模型徽标",
                tint = colors.accent,
                modifier = Modifier.size((size * 0.34f).coerceIn(14.dp, 24.dp))
            )
            if (size >= 48.dp) {
                Text(
                    text = "3D $formatBadge",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.inkPrimary
                )
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ThreeVrm3DWebViewStage(
    modelUrl: String,
    signal: AvatarSignal,
    modifier: Modifier = Modifier
) {
    val colors = LocalStationeryColors.current
    val haptic = LocalHapticFeedback.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var isStageReady by remember { mutableStateOf(false) }
    var isModelReady by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    val latestOnTouch by rememberUpdatedState(signal.onTouchZone)
    val latestIsDark by rememberUpdatedState(colors.isDark)

    val bridge = remember {
        object {
            @JavascriptInterface
            fun onStageReady() {
                mainHandler.post {
                    isStageReady = true
                }
            }

            @JavascriptInterface
            fun onModelReady(kind: String) {
                mainHandler.post {
                    errorText = null
                    isModelReady = true
                }
            }

            @JavascriptInterface
            fun onModelError(message: String) {
                mainHandler.post {
                    isModelReady = false
                    errorText = message.ifBlank { "3D 模型加载失败" }
                }
            }

            @JavascriptInterface
            fun onAvatarTapped(zone: String) {
                mainHandler.post {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    latestOnTouch?.invoke(zone)
                }
            }
        }
    }

    // 当舞台就绪或切换模型时加载对应 VRM/GLB
    LaunchedEffect(isStageReady, modelUrl) {
        if (!isStageReady) return@LaunchedEffect
        val view = webViewRef ?: return@LaunchedEffect
        isModelReady = false
        errorText = null
        val safeUrl = JSONObject.quote(modelUrl)
        view.evaluateJavascript(
            "window.ShiyueStage3D && window.ShiyueStage3D.setTheme(${latestIsDark});" +
                "window.ShiyueStage3D && window.ShiyueStage3D.loadModel($safeUrl);",
            null
        )
    }

    // 同步明暗主题光照
    LaunchedEffect(isStageReady, colors.isDark) {
        if (!isStageReady) return@LaunchedEffect
        webViewRef?.evaluateJavascript(
            "window.ShiyueStage3D && window.ShiyueStage3D.setTheme(${colors.isDark});",
            null
        )
    }

    // 实时同步活动状态、情绪 BlendShape 与说话口型触发令牌
    LaunchedEffect(isStageReady, isModelReady, signal.activity, signal.moodEnum, signal.speakingToken) {
        if (!isStageReady || !isModelReady) return@LaunchedEffect
        val act = JSONObject.quote(signal.activity.name)
        val mood = JSONObject.quote(signal.moodEnum.name)
        webViewRef?.evaluateJavascript(
            "window.ShiyueStage3D && window.ShiyueStage3D.setState($act, $mood, ${signal.speakingToken});",
            null
        )
    }

    // 实时同步 3D 配件（accessory_glb）挂载到对应 VRM 骨骼
    LaunchedEffect(
        isStageReady,
        isModelReady,
        signal.accessoryModelUrl,
        signal.accessoryAttachBone,
        signal.accessoryHintsJson
    ) {
        if (!isStageReady || !isModelReady) return@LaunchedEffect
        val safeUrl = JSONObject.quote(signal.accessoryModelUrl.orEmpty())
        val safeBone = JSONObject.quote(signal.accessoryAttachBone ?: "head")
        val safeHints = JSONObject.quote(signal.accessoryHintsJson ?: "{}")
        webViewRef?.evaluateJavascript(
            "window.ShiyueStage3D && window.ShiyueStage3D.setAccessory($safeUrl, $safeBone, $safeHints);",
            null
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.apply {
                stopLoading()
                removeJavascriptInterface("Android3DBridge")
                destroy()
            }
            webViewRef = null
        }
    }

    Box(modifier = modifier) {
        AndroidView(
            factory = { ctx ->
                createOffline3DWebView(ctx, bridge).also { wv ->
                    webViewRef = wv
                    wv.loadUrl(STAGE_ENTRY_URL)
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // 加载中温柔樱光过渡占位（模型就绪瞬间丝滑淡出）
        AnimatedVisibility(
            visible = !isModelReady && errorText == null,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(360)),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                BreathingFluidOrb(
                    state = OrbState.THINKING,
                    size = 76.dp,
                    showCuteFace = true
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "正在唤醒 3D 拾月…",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.inkMuted
                )
            }
        }

        // 错误兜底提示（如导入了损坏模型）
        if (errorText != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 24.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(colors.glassSurface)
                    .border(0.75.dp, colors.accent.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Text(
                    text = "3D 模型加载异常：${errorText}\n可在设置里切换回默认 3D 形象",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkSecondary
                )
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
private fun createOffline3DWebView(context: Context, jsBridge: Any): WebView {
    return WebView(context).apply {
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        setBackgroundColor(AndroidColor.TRANSPARENT)
        setLayerType(View.LAYER_TYPE_HARDWARE, null)
        overScrollMode = View.OVER_SCROLL_NEVER
        isHorizontalScrollBarEnabled = false
        isVerticalScrollBarEnabled = false

        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            cacheMode = WebSettings.LOAD_NO_CACHE
            mediaPlaybackRequiresUserGesture = false
        }

        addJavascriptInterface(jsBridge, "Android3DBridge")
        webViewClient = Offline3DAssetWebViewClient(context.applicationContext)
    }
}

/**
 * 离线虚拟 HTTPS 资源拦截器：
 * - /stage/...   -> APK assets/stage_3d/          (Three.js + three-vrm + index.html)
 * - /builtin/... -> APK assets/avatars_3d/        (内置与脚本自动注册的 .vrm / .glb)
 * - /user/...    -> filesDir/avatars_3d/          (用户通过 SAF 导入的持久化 .vrm / .glb)
 * - /hub/...     -> filesDir/hub_cache/models/    (AI 创作中台同步并离线缓存的 .vrm / .glb)
 * 全程 100% 本地离线响应，彻底规避 file:// CORS 限制，并严格防御路径穿越。
 */
private class Offline3DAssetWebViewClient(
    private val appContext: Context
) : WebViewClient() {

    private val userModelsDir: File = File(appContext.filesDir, Avatar3DRepository.DIR_NAME)
    private val hubModelsDir: File = File(
        File(appContext.filesDir, CreativeHubRepository.ROOT_DIR_NAME),
        CreativeHubRepository.MODELS_DIR_NAME
    )

    override fun shouldInterceptRequest(
        view: WebView,
        request: WebResourceRequest
    ): WebResourceResponse? {
        val uri = request.url
        if (!VIRTUAL_HOST.equals(uri.host, ignoreCase = true)) {
            // 严禁 3D 舞台向任何外网发请求，保障 100% 离线隐私与零外链风险
            return WebResourceResponse(
                "text/plain",
                "utf-8",
                403,
                "Offline Only",
                emptyMap(),
                ByteArrayInputStream(ByteArray(0))
            )
        }

        val rawPath = (uri.path ?: return null).trimStart('/')
        if (rawPath.contains("..") || rawPath.contains("\\")) {
            return notFoundResponse()
        }

        return when {
            rawPath.startsWith("stage/") -> serveAsset("stage_3d/${rawPath.removePrefix("stage/")}")
            rawPath.startsWith("builtin/") -> serveAsset("avatars_3d/${rawPath.removePrefix("builtin/")}")
            rawPath.startsWith("user/") -> servePrivateFile(userModelsDir, rawPath.removePrefix("user/"))
            rawPath.startsWith("hub/") -> servePrivateFile(hubModelsDir, rawPath.removePrefix("hub/"))
            else -> notFoundResponse()
        }
    }

    private fun serveAsset(assetPath: String): WebResourceResponse {
        return runCatching {
            val stream = appContext.assets.open(assetPath)
            val mime = guessMimeType(assetPath)
            WebResourceResponse(
                mime,
                if (mime.startsWith("text/") || mime.contains("javascript") || mime.contains("json")) "utf-8" else null,
                200,
                "OK",
                corsHeaders(),
                stream
            )
        }.getOrElse { notFoundResponse() }
    }

    private fun servePrivateFile(baseDir: File, relativePath: String): WebResourceResponse {
        return runCatching {
            val canonicalBase = baseDir.canonicalFile
            val target = File(canonicalBase, relativePath).canonicalFile
            if (!target.path.startsWith(canonicalBase.path + File.separator) || !target.isFile) {
                return notFoundResponse()
            }
            val mime = guessMimeType(target.name)
            WebResourceResponse(
                mime,
                null,
                200,
                "OK",
                corsHeaders(),
                FileInputStream(target)
            )
        }.getOrElse { notFoundResponse() }
    }

    private fun corsHeaders(): Map<String, String> = mapOf(
        "Access-Control-Allow-Origin" to "https://$VIRTUAL_HOST",
        "Cache-Control" to "no-store"
    )

    private fun notFoundResponse(): WebResourceResponse = WebResourceResponse(
        "text/plain",
        "utf-8",
        404,
        "Not Found",
        corsHeaders(),
        ByteArrayInputStream(ByteArray(0))
    )

    private fun guessMimeType(path: String): String {
        val lower = path.lowercase(Locale.ROOT)
        return when {
            lower.endsWith(".html") -> "text/html"
            lower.endsWith(".js") || lower.endsWith(".mjs") -> "application/javascript"
            lower.endsWith(".json") -> "application/json"
            lower.endsWith(".css") -> "text/css"
            lower.endsWith(".vrm") || lower.endsWith(".glb") -> "model/gltf-binary"
            lower.endsWith(".png") -> "image/png"
            lower.endsWith(".jpg") || lower.endsWith(".jpeg") -> "image/jpeg"
            lower.endsWith(".wasm") -> "application/wasm"
            else -> "application/octet-stream"
        }
    }
}
