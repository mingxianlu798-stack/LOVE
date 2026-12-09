package com.example.core.architecture

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * 感知输入来源通道：
 * 当前 v1.0 启用 [APP_CHAT]，底层已为未来「手机桌面伴侣」「智能眼镜摄像头」「语音通话」预留统一通道标识。
 */
enum class SensoryChannel(val displayName: String) {
    APP_CHAT("应用内对话"),
    DESKTOP_OVERLAY("桌面悬浮伴侣"),
    GLASSES_VISION("智能眼镜视觉"),
    PHONE_CAMERA("手机摄像头"),
    VOICE_MIC("语音对话"),
    AMBIENT_SYSTEM("时间与情境触发")
}

/**
 * 感知模态类型：
 * 保持消息真相表天然兼容多模态，未来接入视觉帧与语音转写时无需修改数据库结构。
 */
enum class PerceptModality {
    TEXT,
    VISUAL_FRAME,
    VOICE_TRANSCRIPT,
    AMBIENT_SIGNAL
}

/**
 * 统一感知事件协议：所有感官输入（打字、未来眼镜画面帧、语音、环境信号）
 * 都必须封装为 [PerceptEvent] 进入 [SensoryBus]，再由 CompanionCore 统一消费。
 */
sealed interface PerceptEvent {
    val channel: SensoryChannel
    val modality: PerceptModality
    val timestamp: Long

    data class TextUtterance(
        val text: String,
        override val channel: SensoryChannel = SensoryChannel.APP_CHAT,
        override val timestamp: Long = System.currentTimeMillis()
    ) : PerceptEvent {
        override val modality: PerceptModality = PerceptModality.TEXT
    }

    /**
     * 预留：摄像头或智能眼镜传入的画面帧。
     * 未来接入眼镜时，视觉适配器只需将画面摘要或图像载荷发射到 SensoryBus。
     */
    data class VisualFrame(
        val captionOrPrompt: String,
        val imageBytes: ByteArray? = null,
        val mimeType: String = "image/jpeg",
        val sceneTag: String = "",
        override val channel: SensoryChannel = SensoryChannel.GLASSES_VISION,
        override val timestamp: Long = System.currentTimeMillis()
    ) : PerceptEvent {
        override val modality: PerceptModality = PerceptModality.VISUAL_FRAME
    }

    /**
     * 预留：麦克风 / 蓝牙眼镜语音输入。
     */
    data class VoiceUtterance(
        val transcript: String,
        val durationMs: Long = 0L,
        override val channel: SensoryChannel = SensoryChannel.VOICE_MIC,
        override val timestamp: Long = System.currentTimeMillis()
    ) : PerceptEvent {
        override val modality: PerceptModality = PerceptModality.VOICE_TRANSCRIPT
    }

    /**
     * 预留：外部环境与时间信号（如晚间到点、纪念日、位置场景切换）。
     */
    data class AmbientSignal(
        val signalType: String,
        val payload: Map<String, String> = emptyMap(),
        override val channel: SensoryChannel = SensoryChannel.AMBIENT_SYSTEM,
        override val timestamp: Long = System.currentTimeMillis()
    ) : PerceptEvent {
        override val modality: PerceptModality = PerceptModality.AMBIENT_SIGNAL
    }
}

/**
 * 未来外部感官适配器接口（例如 SmartGlassesCameraAdapter、VoiceMicAdapter）。
 */
interface SensoryAdapter {
    val id: String
    val channel: SensoryChannel
    val description: String
    val isAvailable: Boolean
    suspend fun start(bus: SensoryBus)
    suspend fun stop()
}

/**
 * 核心感知总线：将所有感官输入与 CompanionCore 大脑完全解耦。
 */
class SensoryBus {
    private val _events = MutableSharedFlow<PerceptEvent>(extraBufferCapacity = 32)
    val events: SharedFlow<PerceptEvent> = _events.asSharedFlow()

    private val adapters = LinkedHashMap<String, SensoryAdapter>()

    fun registerAdapter(adapter: SensoryAdapter) {
        adapters[adapter.id] = adapter
    }

    fun registeredAdapters(): List<SensoryAdapter> = adapters.values.toList()

    suspend fun emit(event: PerceptEvent) {
        _events.emit(event)
    }
}
