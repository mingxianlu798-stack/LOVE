package com.example.core.architecture

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 拾月当下活动状态（供所有形象渲染器统一驱动动画与微表情）。
 */
enum class AvatarActivityState {
    IDLE,       // 静待呼吸 + 自然眨眼
    LISTENING,  // 倾听用户输入 / 接收语音画面
    THINKING,   // 深度思考组织回复
    SPEAKING    // 正在回复或未来语音/视频通话发声
}

/**
 * 拾月当下情绪语义（直接驱动 3D VRM 面部 BlendShape 表情与舞台氛围徽标）。
 */
enum class AvatarMood(val displayLabel: String) {
    GENTLE("温柔静候"),
    HAPPY("眉眼弯弯"),
    SHY("微微脸红"),
    CARING("心疼抱抱"),
    THINKING("认真思索"),
    SURPRISED("眼前一亮"),
    PLAYFUL("俏皮打趣");

    companion object {
        /**
         * 轻量语义情绪推导：零额外 Token 成本，将拾月每次回复的自然情绪映射为 3D BlendShape 状态。
         */
        fun inferFromReply(text: String): AvatarMood {
            val s = text.trim()
            if (s.isEmpty()) return GENTLE
            return when {
                listOf("害羞", "脸红", "笨蛋", "讨厌啦", "心跳", "被你夸", "不好意思", "哼", "亲亲", "抱紧")
                    .any { s.contains(it) } -> SHY
                listOf("心疼", "委屈", "辛苦了", "抱抱你", "别难过", "累坏", "陪着你", "难受", "熬夜", "别怕")
                    .any { s.contains(it) } -> CARING
                listOf("哇", "真的吗", "竟然", "居然", "太惊喜", "天哪", "没想到", "厉害", "绝了")
                    .any { s.contains(it) } -> SURPRISED
                listOf("哈哈", "嘻嘻", "嘿嘿", "开心", "太好了", "好耶", "喜欢", "幸福", "期待", "真棒", "笑着")
                    .any { s.contains(it) } -> HAPPY
                listOf("猜猜", "逗你", "调皮", "坏家伙", "哼哼", "不告诉你", "小秘密")
                    .any { s.contains(it) } -> PLAYFUL
                listOf("我想想", "其实我觉得", "认真说", "仔细一想", "或许", "分析", "角度")
                    .any { s.contains(it) } -> THINKING
                else -> GENTLE
            }
        }
    }
}

/**
 * 形象渲染引擎类型：
 * 保持接口统一，支持 3D VRM/GLB、动态立绘、2D 呼吸精灵与未来实时视频流化身热插拔。
 */
enum class AvatarKind(val displayName: String) {
    PROCEDURAL_2D("2D 呼吸精灵"),
    ILLUSTRATION("2D 动态立绘"),
    LIVE2D("Live2D 骨骼（预留）"),
    VRM_3D("3D 骨骼模型"),
    VIDEO_STREAM("实时视频化身（预留）")
}

/**
 * 通用形象驱动信号（兼容 VRM BlendShape / Live2D / WebRTC 实时口型协议）：
 * - [activity] + [moodEnum] + [speakingToken] 实时驱动 3D 表情与多音素说话口型；
 * - [onTouchZone] 将 3D 舞台的摸头（"head"）与轻触（"body"）事件回传给聊天页呈现轻语互动。
 */
data class AvatarSignal(
    val activity: AvatarActivityState = AvatarActivityState.IDLE,
    val mood: String = "温柔",
    val moodEnum: AvatarMood = AvatarMood.GENTLE,
    val speakingToken: Long = 0L,
    val audioAmplitude: Float = 0f,
    val mouthOpen: Float = 0f,
    val visemeId: Int = 0,
    val gazeX: Float = 0f,
    val gazeY: Float = 0f,
    val showFace: Boolean = true,
    val accessoryModelUrl: String? = null,
    val accessoryAttachBone: String? = null,
    val accessoryHintsJson: String? = null,
    val onTouchZone: ((String) -> Unit)? = null
)

/**
 * 形象渲染器插件接口（Hexagonal Avatar Port）：
 * 任何 3D VRM/GLB、动态立绘、2D 精灵或视频流化身只需实现本接口并向 [AvatarRegistry] 注册，
 * 全应用聊天页、顶栏、星空图谱与设置页即刻同步换装。
 */
interface AvatarRenderer {
    val id: String
    val displayName: String
    val tagline: String
    val kind: AvatarKind

    @Composable
    fun Render(
        signal: AvatarSignal,
        size: Dp,
        modifier: Modifier
    )
}

/**
 * 形象引擎注册中心：支持热插拔、SAF 外部 3D 模型与 AI 创作中台云端资产动态注册/删除。
 */
class AvatarRegistry {
    private val renderers = LinkedHashMap<String, AvatarRenderer>()
    private var defaultId: String = DEFAULT_AVATAR_ID
    private val _renderersFlow = MutableStateFlow<List<AvatarRenderer>>(emptyList())
    val renderersFlow: StateFlow<List<AvatarRenderer>> = _renderersFlow.asStateFlow()

    @Synchronized
    fun register(renderer: AvatarRenderer, isDefault: Boolean = false) {
        renderers[renderer.id] = renderer
        if (isDefault || renderers.size == 1) {
            defaultId = renderer.id
        }
        _renderersFlow.value = renderers.values.toList()
    }

    @Synchronized
    fun unregister(avatarId: String) {
        if (renderers.remove(avatarId) != null) {
            if (defaultId == avatarId) {
                defaultId = renderers.keys.firstOrNull() ?: DEFAULT_AVATAR_ID
            }
            _renderersFlow.value = renderers.values.toList()
        }
    }

    @Synchronized
    fun resolve(avatarId: String): AvatarRenderer {
        return renderers[avatarId]
            ?: renderers[defaultId]
            ?: renderers.values.first()
    }

    @Synchronized
    fun allRenderers(): List<AvatarRenderer> = renderers.values.toList()

    companion object {
        const val DEFAULT_3D_VRM_ID = "shiyue_vrm_default"
        const val DEFAULT_AVATAR_ID = "strawberry_orb"
        const val MOONLIGHT_HALO_ID = "moonlight_halo"
        const val HUB_VRM_PREFIX = "hub_vrm_"
    }
}
