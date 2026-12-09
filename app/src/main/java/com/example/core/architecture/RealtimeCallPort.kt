package com.example.core.architecture

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 实时音视频通话模式（预留：语音陪伴 / 手机视频通话 / 智能眼镜第一视角看世界）。
 */
enum class RealtimeCallMode(val displayName: String) {
    VOICE_ONLY("实时语音陪伴"),
    VIDEO_CALL("面对面视频通话"),
    GLASSES_POV("智能眼镜第一视角")
}

data class RealtimeCallConfig(
    val mode: RealtimeCallMode,
    val endpointUrl: String,
    val authToken: String,
    val systemPersonaPrompt: String,
    val sampleRateHz: Int = 16_000,
    val enableLocalCamera: Boolean = mode != RealtimeCallMode.VOICE_ONLY
)

sealed interface RealtimeCallState {
    data object Idle : RealtimeCallState
    data class Connecting(val mode: RealtimeCallMode) : RealtimeCallState
    data class Active(
        val mode: RealtimeCallMode,
        val startedAtMillis: Long,
        val isMuted: Boolean = false,
        val isCameraEnabled: Boolean = false,
        val companionSpeaking: Boolean = false,
        val liveCaption: String = ""
    ) : RealtimeCallState
    data class Reconnecting(val reason: String) : RealtimeCallState
    data class Ended(val durationMs: Long, val reason: String = "normal") : RealtimeCallState
}

/**
 * 下行实时多模态事件（适配 WebRTC / LiveKit / Pipecat / OpenAI Realtime / Gemini Live）。
 */
sealed interface RealtimeInboundEvent {
    data class UserTranscript(val text: String, val isFinal: Boolean) : RealtimeInboundEvent
    data class CompanionTextDelta(val delta: String, val isFinal: Boolean) : RealtimeInboundEvent
    data class CompanionAudioPcm(val pcmBytes: ByteArray, val sampleRateHz: Int) : RealtimeInboundEvent
    data class AvatarDrivingFrame(
        val mouthOpen: Float,
        val audioAmplitude: Float,
        val visemeId: Int = 0,
        val moodHint: String = "温柔"
    ) : RealtimeInboundEvent
    data class SessionError(val message: String) : RealtimeInboundEvent
}

data class CallTranscriptTurn(
    val role: String, // "USER" | "COMPANION"
    val text: String,
    val timestampMillis: Long
)

/**
 * 通话结束后交回 CompanionCore 大脑的完整实录：
 * 核心引擎会将其自动沉淀到「情景真相表」「记忆神经元」与「晚间真实日记」，
 * 让视频通话与文字聊天共享同一段完整记忆。
 */
data class CallSessionTranscript(
    val mode: RealtimeCallMode,
    val startedAtMillis: Long,
    val endedAtMillis: Long,
    val turns: List<CallTranscriptTurn>,
    val visualSceneHighlights: List<String> = emptyList()
)

/**
 * 实时音视频通话端口协议（Hexagonal Realtime Call Port）：
 * 未来接入 LiveKit / Pipecat / OpenAI Realtime / 豆包实时语音视频时，
 * 只需新增 1 个实现本接口的传输适配器并注册进 [RealtimeCallRegistry]，底层记忆与形象自动联动。
 */
interface RealtimeCallSessionPort {
    val id: String
    val providerName: String
    val supportedModes: Set<RealtimeCallMode>
    val state: StateFlow<RealtimeCallState>
    val inboundEvents: SharedFlow<RealtimeInboundEvent>
    val avatarSignals: StateFlow<AvatarSignal>

    suspend fun startSession(config: RealtimeCallConfig): Result<Unit>
    suspend fun sendAudioChunk(pcmBytes: ByteArray)
    suspend fun sendVideoFrame(jpegBytes: ByteArray, sceneCaption: String = "")
    suspend fun setMuted(muted: Boolean)
    suspend fun setCameraEnabled(enabled: Boolean)
    suspend fun endSession(): CallSessionTranscript?
}

/**
 * 实时通话适配器注册中心（当前为轻量化待命槽位，未来即插即用）。
 */
class RealtimeCallRegistry {
    private val providers = LinkedHashMap<String, RealtimeCallSessionPort>()
    private val _activeProviderId = MutableStateFlow<String?>(null)
    val activeProviderId: StateFlow<String?> = _activeProviderId.asStateFlow()

    private val _callEndedTranscripts = MutableSharedFlow<CallSessionTranscript>(extraBufferCapacity = 4)
    val callEndedTranscripts: SharedFlow<CallSessionTranscript> = _callEndedTranscripts.asSharedFlow()

    fun register(port: RealtimeCallSessionPort) {
        providers[port.id] = port
        if (_activeProviderId.value == null) {
            _activeProviderId.value = port.id
        }
    }

    fun activeProvider(): RealtimeCallSessionPort? = _activeProviderId.value?.let { providers[it] }

    fun allProviders(): List<RealtimeCallSessionPort> = providers.values.toList()

    fun hasVideoCallProvider(): Boolean = providers.values.any {
        RealtimeCallMode.VIDEO_CALL in it.supportedModes
    }

    suspend fun emitCompletedTranscript(transcript: CallSessionTranscript) {
        _callEndedTranscripts.emit(transcript)
    }
}
