package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.architecture.AvatarRegistry
import com.example.core.architecture.ModelEndpointConfig
import com.example.core.architecture.OpenAiCompatibleModelGateway
import com.example.core.architecture.ReasoningEffort
import com.example.data.hub.CreativeHubRepository
import com.example.ui.i18n.AppLanguage
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "aiqing_shiji_prefs"
)

data class UserSettings(
    val companionName: String = "拾月",
    val userNickname: String = "",
    // 3 项轻度基调滑块（0f..1f）
    val warmthDetail: Float = 0.35f,      // 0 偏简短利落 ↔ 1 偏细腻多说两句
    val directness: Float = 0.45f,        // 0 偏柔软哄人 ↔ 1 偏直率打趣
    val opinionated: Float = 0.55f,       // 0 偏安静顺着聊 ↔ 1 偏爱发表自己看法
    // 主文字大模型配置（默认 DeepSeek，默认最高思考程度）
    val apiKey: String = "",
    val baseUrl: String = OpenAiCompatibleModelGateway.DEFAULT_DEEPSEEK_BASE_URL,
    val modelName: String = OpenAiCompatibleModelGateway.DEFAULT_DEEPSEEK_MODEL,
    val reasoningEffort: ReasoningEffort = ReasoningEffort.HIGH,
    // 预留：未来智能眼镜 / 摄像头视觉模型槽位
    val visionApiKey: String = "",
    val visionBaseUrl: String = "",
    val visionModelName: String = "",
    // 晚间自动日记
    val autoDiaryEnabled: Boolean = true,
    val diaryHour: Int = 21,              // 默认晚上 21:00 后打开自动写
    // 外观模式（默认日夜自适应）、界面语言与拾月当前形象插槽 ID（默认呼吸光球）
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val appLanguage: AppLanguage = AppLanguage.SYSTEM,
    val avatarId: String = AvatarRegistry.DEFAULT_AVATAR_ID,
    // AI 创作中台全局配置（默认留空，用户在设置页自行填写私有服务地址与密钥）
    val hubBaseUrl: String = CreativeHubRepository.DEFAULT_HUB_BASE_URL,
    val hubApiKey: String = CreativeHubRepository.DEFAULT_HUB_API_KEY,
    // 当前挂载的 3D GLB 配件 ID（为空则不佩戴）
    val activeAccessoryId: String = ""
) {
    val hasApiKey: Boolean get() = apiKey.isNotBlank()
    val hasVisionModel: Boolean get() = visionBaseUrl.isNotBlank() && visionModelName.isNotBlank()
    val hasHubConfig: Boolean get() = hubBaseUrl.isNotBlank()

    fun primaryModelConfig(): ModelEndpointConfig = ModelEndpointConfig(
        baseUrl = baseUrl,
        apiKey = apiKey,
        modelName = modelName
    )
}

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val COMPANION_NAME = stringPreferencesKey("companion_name")
        val USER_NICKNAME = stringPreferencesKey("user_nickname")
        val WARMTH_DETAIL = floatPreferencesKey("warmth_detail")
        val DIRECTNESS = floatPreferencesKey("directness")
        val OPINIONATED = floatPreferencesKey("opinionated")
        val API_KEY = stringPreferencesKey("api_key")
        val BASE_URL = stringPreferencesKey("base_url")
        val MODEL_NAME = stringPreferencesKey("model_name")
        val REASONING_EFFORT = stringPreferencesKey("reasoning_effort")
        val VISION_API_KEY = stringPreferencesKey("vision_api_key")
        val VISION_BASE_URL = stringPreferencesKey("vision_base_url")
        val VISION_MODEL_NAME = stringPreferencesKey("vision_model_name")
        val AUTO_DIARY_ENABLED = booleanPreferencesKey("auto_diary_enabled")
        val DIARY_HOUR = intPreferencesKey("diary_hour")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val AVATAR_ID = stringPreferencesKey("avatar_id")
        val HUB_BASE_URL = stringPreferencesKey("hub_base_url")
        val HUB_API_KEY = stringPreferencesKey("hub_api_key")
        val ACTIVE_ACCESSORY_ID = stringPreferencesKey("active_accessory_id")
    }

    val settingsFlow: Flow<UserSettings> = context.settingsDataStore.data.map { prefs ->
        UserSettings(
            companionName = prefs[Keys.COMPANION_NAME] ?: "拾月",
            userNickname = prefs[Keys.USER_NICKNAME] ?: "",
            warmthDetail = prefs[Keys.WARMTH_DETAIL] ?: 0.35f,
            directness = prefs[Keys.DIRECTNESS] ?: 0.45f,
            opinionated = prefs[Keys.OPINIONATED] ?: 0.55f,
            apiKey = prefs[Keys.API_KEY] ?: "",
            baseUrl = prefs[Keys.BASE_URL] ?: OpenAiCompatibleModelGateway.DEFAULT_DEEPSEEK_BASE_URL,
            modelName = prefs[Keys.MODEL_NAME] ?: OpenAiCompatibleModelGateway.DEFAULT_DEEPSEEK_MODEL,
            reasoningEffort = prefs[Keys.REASONING_EFFORT]?.let { raw ->
                runCatching { ReasoningEffort.valueOf(raw) }.getOrDefault(ReasoningEffort.HIGH)
            } ?: ReasoningEffort.HIGH,
            visionApiKey = prefs[Keys.VISION_API_KEY] ?: "",
            visionBaseUrl = prefs[Keys.VISION_BASE_URL] ?: "",
            visionModelName = prefs[Keys.VISION_MODEL_NAME] ?: "",
            autoDiaryEnabled = prefs[Keys.AUTO_DIARY_ENABLED] ?: true,
            diaryHour = prefs[Keys.DIARY_HOUR] ?: 21,
            themeMode = prefs[Keys.THEME_MODE]?.let { raw ->
                runCatching { ThemeMode.valueOf(raw) }.getOrDefault(ThemeMode.SYSTEM)
            } ?: ThemeMode.SYSTEM,
            appLanguage = prefs[Keys.APP_LANGUAGE]?.let { raw ->
                runCatching { AppLanguage.valueOf(raw) }.getOrDefault(AppLanguage.SYSTEM)
            } ?: AppLanguage.SYSTEM,
            avatarId = prefs[Keys.AVATAR_ID]?.ifBlank { AvatarRegistry.DEFAULT_AVATAR_ID }
                ?: AvatarRegistry.DEFAULT_AVATAR_ID,
            hubBaseUrl = prefs[Keys.HUB_BASE_URL]?.trim()?.trimEnd('/')
                ?: CreativeHubRepository.DEFAULT_HUB_BASE_URL,
            hubApiKey = prefs[Keys.HUB_API_KEY]?.trim()
                ?: CreativeHubRepository.DEFAULT_HUB_API_KEY,
            activeAccessoryId = prefs[Keys.ACTIVE_ACCESSORY_ID] ?: ""
        )
    }

    suspend fun getSnapshot(): UserSettings = settingsFlow.first()

    suspend fun updateSettings(transform: (UserSettings) -> UserSettings) {
        context.settingsDataStore.edit { prefs ->
            val current = UserSettings(
                companionName = prefs[Keys.COMPANION_NAME] ?: "拾月",
                userNickname = prefs[Keys.USER_NICKNAME] ?: "",
                warmthDetail = prefs[Keys.WARMTH_DETAIL] ?: 0.35f,
                directness = prefs[Keys.DIRECTNESS] ?: 0.45f,
                opinionated = prefs[Keys.OPINIONATED] ?: 0.55f,
                apiKey = prefs[Keys.API_KEY] ?: "",
                baseUrl = prefs[Keys.BASE_URL] ?: OpenAiCompatibleModelGateway.DEFAULT_DEEPSEEK_BASE_URL,
                modelName = prefs[Keys.MODEL_NAME] ?: OpenAiCompatibleModelGateway.DEFAULT_DEEPSEEK_MODEL,
                reasoningEffort = prefs[Keys.REASONING_EFFORT]?.let { raw ->
                    runCatching { ReasoningEffort.valueOf(raw) }.getOrDefault(ReasoningEffort.HIGH)
                } ?: ReasoningEffort.HIGH,
                visionApiKey = prefs[Keys.VISION_API_KEY] ?: "",
                visionBaseUrl = prefs[Keys.VISION_BASE_URL] ?: "",
                visionModelName = prefs[Keys.VISION_MODEL_NAME] ?: "",
                autoDiaryEnabled = prefs[Keys.AUTO_DIARY_ENABLED] ?: true,
                diaryHour = prefs[Keys.DIARY_HOUR] ?: 21,
                themeMode = prefs[Keys.THEME_MODE]?.let { raw ->
                    runCatching { ThemeMode.valueOf(raw) }.getOrDefault(ThemeMode.SYSTEM)
                } ?: ThemeMode.SYSTEM,
                appLanguage = prefs[Keys.APP_LANGUAGE]?.let { raw ->
                    runCatching { AppLanguage.valueOf(raw) }.getOrDefault(AppLanguage.SYSTEM)
                } ?: AppLanguage.SYSTEM,
                avatarId = prefs[Keys.AVATAR_ID]?.ifBlank { AvatarRegistry.DEFAULT_AVATAR_ID }
                    ?: AvatarRegistry.DEFAULT_AVATAR_ID,
                hubBaseUrl = prefs[Keys.HUB_BASE_URL]?.trim()?.trimEnd('/')
                    ?: CreativeHubRepository.DEFAULT_HUB_BASE_URL,
                hubApiKey = prefs[Keys.HUB_API_KEY]?.trim()
                    ?: CreativeHubRepository.DEFAULT_HUB_API_KEY,
                activeAccessoryId = prefs[Keys.ACTIVE_ACCESSORY_ID] ?: ""
            )
            val updated = transform(current)
            prefs[Keys.COMPANION_NAME] = updated.companionName.trim().ifEmpty { "拾月" }
            prefs[Keys.USER_NICKNAME] = updated.userNickname.trim()
            prefs[Keys.WARMTH_DETAIL] = updated.warmthDetail.coerceIn(0f, 1f)
            prefs[Keys.DIRECTNESS] = updated.directness.coerceIn(0f, 1f)
            prefs[Keys.OPINIONATED] = updated.opinionated.coerceIn(0f, 1f)
            prefs[Keys.API_KEY] = updated.apiKey.trim()
            prefs[Keys.BASE_URL] = updated.baseUrl.trim()
                .ifEmpty { OpenAiCompatibleModelGateway.DEFAULT_DEEPSEEK_BASE_URL }
            prefs[Keys.MODEL_NAME] = updated.modelName.trim()
                .ifEmpty { OpenAiCompatibleModelGateway.DEFAULT_DEEPSEEK_MODEL }
            prefs[Keys.REASONING_EFFORT] = updated.reasoningEffort.name
            prefs[Keys.VISION_API_KEY] = updated.visionApiKey.trim()
            prefs[Keys.VISION_BASE_URL] = updated.visionBaseUrl.trim()
            prefs[Keys.VISION_MODEL_NAME] = updated.visionModelName.trim()
            prefs[Keys.AUTO_DIARY_ENABLED] = updated.autoDiaryEnabled
            prefs[Keys.DIARY_HOUR] = updated.diaryHour.coerceIn(18, 23)
            prefs[Keys.THEME_MODE] = updated.themeMode.name
            prefs[Keys.APP_LANGUAGE] = updated.appLanguage.name
            prefs[Keys.AVATAR_ID] = updated.avatarId.trim().ifEmpty { AvatarRegistry.DEFAULT_AVATAR_ID }
            prefs[Keys.HUB_BASE_URL] = updated.hubBaseUrl.trim().trimEnd('/')
            prefs[Keys.HUB_API_KEY] = updated.hubApiKey.trim()
            prefs[Keys.ACTIVE_ACCESSORY_ID] = updated.activeAccessoryId.trim()
        }
    }
}
