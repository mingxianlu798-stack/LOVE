package com.example.core.architecture

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * 显现出口形态（“身体”抽象层）：
 * 全屏 App 只是她的第一具形态；未来桌面小组件、悬浮桌宠、智能眼镜播报都实现同一协议，
 * 共享同一个大脑与同一条时间长河。
 */
enum class PresenceSurfaceType(
    val displayName: String,
    val description: String,
    val isBuiltInNow: Boolean
) {
    IN_APP_CHAT(
        displayName = "全屏陪伴主界面",
        description = "打开即见的暖纸/柔暗对话与长河空间",
        isBuiltInNow = true
    ),
    HOME_WIDGET(
        displayName = "手机桌面小组件",
        description = "预留通道：解锁手机即可看到她的一句挂念与近况",
        isBuiltInNow = false
    ),
    FLOATING_OVERLAY(
        displayName = "桌面悬浮伴侣",
        description = "预留通道：走出软件来到桌面，随时轻触唤起陪伴",
        isBuiltInNow = false
    ),
    WEARABLE_HUD(
        displayName = "智能眼镜 / 耳机播报",
        description = "预留通道：边看世界边轻声互动，共享同一记忆图谱",
        isBuiltInNow = false
    )
}

/**
 * 伴侣发出的标准化表达载荷，任何显现出口都可直接渲染或播报。
 */
data class CompanionUtterance(
    val messageId: Long,
    val text: String,
    val moodHint: String = "",
    val referencedNeuronIds: List<Long> = emptyList(),
    val targetSurface: PresenceSurfaceType = PresenceSurfaceType.IN_APP_CHAT,
    val timestamp: Long = System.currentTimeMillis()
)

/**
 * 显现出口协议：未来编写桌面小组件或悬浮窗时只需实现本接口并注册到 [EmbodimentRegistry]。
 */
interface PresenceSurface {
    val surfaceType: PresenceSurfaceType
    val isActive: Boolean
    suspend fun present(utterance: CompanionUtterance)
}

/**
 * 显现出口注册表：统一管理所有已接入和预留的“身体”。
 */
class EmbodimentRegistry {
    private val surfaces = LinkedHashMap<PresenceSurfaceType, PresenceSurface>()
    private val _utterances = MutableSharedFlow<CompanionUtterance>(extraBufferCapacity = 16)
    val utterances: SharedFlow<CompanionUtterance> = _utterances.asSharedFlow()

    fun registerSurface(surface: PresenceSurface) {
        surfaces[surface.surfaceType] = surface
    }

    fun unregisterSurface(type: PresenceSurfaceType) {
        surfaces.remove(type)
    }

    fun isSurfaceRegistered(type: PresenceSurfaceType): Boolean = surfaces.containsKey(type)

    suspend fun dispatch(utterance: CompanionUtterance) {
        _utterances.emit(utterance)
        surfaces.values.filter { it.isActive }.forEach { surface ->
            surface.present(utterance)
        }
    }
}
