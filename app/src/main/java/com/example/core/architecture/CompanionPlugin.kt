package com.example.core.architecture

/**
 * 扩展能力插件接口：
 * 围绕伴侣核心的 4 个关键生命周期提供热插拔钩子，
 * 未来增加语音通话、纪念日提醒、眼镜场景解说时无需改动核心引擎。
 */
interface CompanionPlugin {
    val id: String
    val name: String
    val summary: String

    suspend fun onPerceptReceived(event: PerceptEvent) {}
    suspend fun onMemoriesActivated(activatedNeuronIds: List<Long>) {}
    suspend fun onReplyGenerated(utterance: CompanionUtterance) {}
    suspend fun onSleepConsolidation(dateKey: String) {}
}

/**
 * 面向设置页展示的架构扩展槽位状态描述。
 */
data class ExtensionSlotInfo(
    val id: String,
    val title: String,
    val busName: String,
    val statusLabel: String,
    val description: String,
    val isActive: Boolean
)

class CompanionPluginRegistry {
    private val plugins = LinkedHashMap<String, CompanionPlugin>()

    fun register(plugin: CompanionPlugin) {
        plugins[plugin.id] = plugin
    }

    fun allPlugins(): List<CompanionPlugin> = plugins.values.toList()

    suspend fun notifyPercept(event: PerceptEvent) {
        plugins.values.forEach { it.onPerceptReceived(event) }
    }

    suspend fun notifyMemoriesActivated(ids: List<Long>) {
        plugins.values.forEach { it.onMemoriesActivated(ids) }
    }

    suspend fun notifyReplyGenerated(utterance: CompanionUtterance) {
        plugins.values.forEach { it.onReplyGenerated(utterance) }
    }

    suspend fun notifySleepConsolidation(dateKey: String) {
        plugins.values.forEach { it.onSleepConsolidation(dateKey) }
    }

    fun getBuiltInExtensionSlots(hasVisionModel: Boolean): List<ExtensionSlotInfo> = listOf(
        ExtensionSlotInfo(
            id = "sensory_glasses",
            title = "摄像头 / 智能眼镜视觉总线",
            busName = "SensoryBus · VisualFrame",
            statusLabel = if (hasVisionModel) "模型槽就绪 · 待接设备" else "底层接口已就绪",
            description = "已预留视觉帧感知协议与真相表多模态字段，后续接通相机或眼镜流即可一起看世界并写进日记。",
            isActive = hasVisionModel
        ),
        ExtensionSlotInfo(
            id = "presence_desktop",
            title = "桌面走出（小组件 / 悬浮伴侣）",
            busName = "PresenceSurface · Embodiment",
            statusLabel = "显现协议已就绪",
            description = "已将界面与核心大脑解耦，未来接入桌面卡片或悬浮窗后共享同一记忆图谱与时间长河。",
            isActive = false
        ),
        ExtensionSlotInfo(
            id = "model_vision_router",
            title = "多模态模型路由网关",
            busName = "ModelGateway · Capability",
            statusLabel = if (hasVisionModel) "视觉槽位已配置" else "文字默认 DeepSeek",
            description = "支持按能力分流模型：日常聊天走 DeepSeek，视觉与语音可独立挂接任意兼容模型。",
            isActive = true
        ),
        ExtensionSlotInfo(
            id = "plugin_hooks",
            title = "能力插件生命周期钩子",
            busName = "CompanionPlugin · Hooks",
            statusLabel = "已挂载 ${plugins.size} 个核心钩子",
            description = "覆盖感知输入、神经唤醒、回复生成、夜间睡眠整理四段钩子，新能力热插拔接入。",
            isActive = true
        )
    )
}
