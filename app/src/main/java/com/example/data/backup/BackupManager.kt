package com.example.data.backup

import androidx.room.withTransaction
import com.example.core.architecture.OpenAiCompatibleModelGateway
import com.example.core.architecture.ReasoningEffort
import com.example.data.local.AppDatabase
import com.example.data.local.DiaryEntryEntity
import com.example.data.local.EpisodeMessageEntity
import com.example.data.local.MemoryNeuronEntity
import com.example.data.local.PreferencesRepository
import com.example.data.local.RelationshipTraitEntity
import com.example.data.local.SynapseEdgeEntity
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class RestoreSummary(
    val messagesCount: Int,
    val neuronsCount: Int,
    val edgesCount: Int,
    val diariesCount: Int,
    val traitsCount: Int
)

/**
 * 一键全量备份与还原管家：
 * 打包全部 5 张本地数据库表 + 偏好设定为单一版本化 JSON 文件，
 * 换手机或重装后可完整复活同一个“她”与整条时间长河。
 */
class BackupManager(
    private val database: AppDatabase,
    private val preferencesRepository: PreferencesRepository
) {
    suspend fun exportToJsonString(includeApiKeys: Boolean): String = withContext(Dispatchers.IO) {
        val messages = database.episodeMessageDao().getAllMessages()
        val neurons = database.memoryNeuronDao().getAllNeurons()
        val edges = database.synapseEdgeDao().getAllEdges()
        val diaries = database.diaryEntryDao().getAllDiaries()
        val traits = database.relationshipTraitDao().getAllTraits()
        val settings = preferencesRepository.getSnapshot()

        val root = JSONObject().apply {
            put("app", "aiqing_shiji")
            put("schemaVersion", SCHEMA_VERSION)
            put("exportedAt", System.currentTimeMillis())

            put("settings", JSONObject().apply {
                put("companionName", settings.companionName)
                put("userNickname", settings.userNickname)
                put("warmthDetail", settings.warmthDetail.toDouble())
                put("directness", settings.directness.toDouble())
                put("opinionated", settings.opinionated.toDouble())
                put("baseUrl", settings.baseUrl)
                put("modelName", settings.modelName)
                put("reasoningEffort", settings.reasoningEffort.name)
                put("visionBaseUrl", settings.visionBaseUrl)
                put("visionModelName", settings.visionModelName)
                put("autoDiaryEnabled", settings.autoDiaryEnabled)
                put("diaryHour", settings.diaryHour)
                put("themeMode", settings.themeMode.name)
                put("avatarId", settings.avatarId)
                if (includeApiKeys) {
                    put("apiKey", settings.apiKey)
                    put("visionApiKey", settings.visionApiKey)
                }
            })

            put("episodeMessages", JSONArray().apply {
                messages.forEach { m ->
                    put(
                        JSONObject()
                            .put("id", m.id)
                            .put("dateKey", m.dateKey)
                            .put("role", m.role)
                            .put("content", m.content)
                            .put("channel", m.channel)
                            .put("modality", m.modality)
                            .put("attachmentMetaJson", m.attachmentMetaJson)
                            .put("referencedNeuronIdsCsv", m.referencedNeuronIdsCsv)
                            .put("referencedMessageIdsCsv", m.referencedMessageIdsCsv)
                            .put("reasoningContent", m.reasoningContent)
                            .put("createdAt", m.createdAt)
                    )
                }
            })

            put("memoryNeurons", JSONArray().apply {
                neurons.forEach { n ->
                    put(
                        JSONObject()
                            .put("id", n.id)
                            .put("category", n.category)
                            .put("fact", n.fact)
                            .put("sourceMessageId", n.sourceMessageId)
                            .put("sourceDateKey", n.sourceDateKey)
                            .put("sourceQuote", n.sourceQuote)
                            .put("keywordsCsv", n.keywordsCsv)
                            .put("importance", n.importance.toDouble())
                            .put("activationCount", n.activationCount)
                            .put("lastActivatedAt", n.lastActivatedAt)
                            .put("createdAt", n.createdAt)
                            .put("status", n.status)
                            .put("supersededById", n.supersededById ?: JSONObject.NULL)
                            .put("pinned", n.pinned)
                    )
                }
            })

            put("synapseEdges", JSONArray().apply {
                edges.forEach { e ->
                    put(
                        JSONObject()
                            .put("id", e.id)
                            .put("fromNeuronId", e.fromNeuronId)
                            .put("toNeuronId", e.toNeuronId)
                            .put("relationLabel", e.relationLabel)
                            .put("weight", e.weight.toDouble())
                            .put("lastReinforcedAt", e.lastReinforcedAt)
                    )
                }
            })

            put("diaryEntries", JSONArray().apply {
                diaries.forEach { d ->
                    put(
                        JSONObject()
                            .put("dateKey", d.dateKey)
                            .put("title", d.title)
                            .put("content", d.content)
                            .put("moodTone", d.moodTone)
                            .put("evidenceMessageIdsCsv", d.evidenceMessageIdsCsv)
                            .put("reasoningContent", d.reasoningContent)
                            .put("isAutoGenerated", d.isAutoGenerated)
                            .put("createdAt", d.createdAt)
                            .put("updatedAt", d.updatedAt)
                    )
                }
            })

            put("relationshipTraits", JSONArray().apply {
                traits.forEach { t ->
                    put(
                        JSONObject()
                            .put("id", t.id)
                            .put("observation", t.observation)
                            .put("category", t.category)
                            .put("sourceDateKey", t.sourceDateKey)
                            .put("createdAt", t.createdAt)
                            .put("updatedAt", t.updatedAt)
                    )
                }
            })
        }

        root.toString(2)
    }

    suspend fun importFromJsonString(rawJson: String): Result<RestoreSummary> =
        withContext(Dispatchers.IO) {
            runCatching {
                val root = JSONObject(rawJson)
                require(root.optString("app") == "aiqing_shiji") {
                    "这不是「爱情拾记」的备份文件"
                }

                val messages = parseMessages(root.optJSONArray("episodeMessages"))
                val neurons = parseNeurons(root.optJSONArray("memoryNeurons"))
                val edges = parseEdges(root.optJSONArray("synapseEdges"))
                val diaries = parseDiaries(root.optJSONArray("diaryEntries"))
                val traits = parseTraits(root.optJSONArray("relationshipTraits"))

                database.withTransaction {
                    database.episodeMessageDao().deleteAll()
                    database.memoryNeuronDao().deleteAll()
                    database.synapseEdgeDao().deleteAll()
                    database.diaryEntryDao().deleteAll()
                    database.relationshipTraitDao().deleteAll()

                    if (messages.isNotEmpty()) database.episodeMessageDao().insertAll(messages)
                    if (neurons.isNotEmpty()) database.memoryNeuronDao().insertAll(neurons)
                    if (edges.isNotEmpty()) database.synapseEdgeDao().insertAll(edges)
                    if (diaries.isNotEmpty()) database.diaryEntryDao().insertAll(diaries)
                    if (traits.isNotEmpty()) database.relationshipTraitDao().insertAll(traits)
                }

                val settingsJson = root.optJSONObject("settings")
                if (settingsJson != null) {
                    preferencesRepository.updateSettings { current ->
                        val importedKey = settingsJson.optString("apiKey", "")
                        val importedVisionKey = settingsJson.optString("visionApiKey", "")
                        current.copy(
                            companionName = settingsJson.optString("companionName", current.companionName),
                            userNickname = settingsJson.optString("userNickname", current.userNickname),
                            warmthDetail = settingsJson.optDouble("warmthDetail", current.warmthDetail.toDouble()).toFloat(),
                            directness = settingsJson.optDouble("directness", current.directness.toDouble()).toFloat(),
                            opinionated = settingsJson.optDouble("opinionated", current.opinionated.toDouble()).toFloat(),
                            baseUrl = settingsJson.optString("baseUrl", OpenAiCompatibleModelGateway.DEFAULT_DEEPSEEK_BASE_URL),
                            modelName = settingsJson.optString("modelName", OpenAiCompatibleModelGateway.DEFAULT_DEEPSEEK_MODEL),
                            reasoningEffort = runCatching {
                                ReasoningEffort.valueOf(settingsJson.optString("reasoningEffort", current.reasoningEffort.name))
                            }.getOrDefault(current.reasoningEffort),
                            visionBaseUrl = settingsJson.optString("visionBaseUrl", current.visionBaseUrl),
                            visionModelName = settingsJson.optString("visionModelName", current.visionModelName),
                            autoDiaryEnabled = settingsJson.optBoolean("autoDiaryEnabled", current.autoDiaryEnabled),
                            diaryHour = settingsJson.optInt("diaryHour", current.diaryHour),
                            themeMode = runCatching {
                                ThemeMode.valueOf(settingsJson.optString("themeMode", current.themeMode.name))
                            }.getOrDefault(current.themeMode),
                            avatarId = settingsJson.optString("avatarId", current.avatarId)
                                .ifBlank { current.avatarId },
                            apiKey = if (importedKey.isNotBlank()) importedKey else current.apiKey,
                            visionApiKey = if (importedVisionKey.isNotBlank()) importedVisionKey else current.visionApiKey
                        )
                    }
                }

                RestoreSummary(
                    messagesCount = messages.size,
                    neuronsCount = neurons.size,
                    edgesCount = edges.size,
                    diariesCount = diaries.size,
                    traitsCount = traits.size
                )
            }
        }

    private fun parseMessages(array: JSONArray?): List<EpisodeMessageEntity> {
        if (array == null) return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val o = array.optJSONObject(i) ?: continue
                add(
                    EpisodeMessageEntity(
                        id = o.optLong("id", 0L),
                        dateKey = o.optString("dateKey"),
                        role = o.optString("role", "USER"),
                        content = o.optString("content"),
                        channel = o.optString("channel", "APP_CHAT"),
                        modality = o.optString("modality", "TEXT"),
                        attachmentMetaJson = o.optString("attachmentMetaJson", ""),
                        referencedNeuronIdsCsv = o.optString("referencedNeuronIdsCsv", ""),
                        referencedMessageIdsCsv = o.optString("referencedMessageIdsCsv", ""),
                        reasoningContent = o.optString("reasoningContent", ""),
                        createdAt = o.optLong("createdAt", System.currentTimeMillis())
                    )
                )
            }
        }
    }

    private fun parseNeurons(array: JSONArray?): List<MemoryNeuronEntity> {
        if (array == null) return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val o = array.optJSONObject(i) ?: continue
                val sup = if (o.isNull("supersededById")) null else o.optLong("supersededById")
                add(
                    MemoryNeuronEntity(
                        id = o.optLong("id", 0L),
                        category = o.optString("category", "EVENT"),
                        fact = o.optString("fact"),
                        sourceMessageId = o.optLong("sourceMessageId", 0L),
                        sourceDateKey = o.optString("sourceDateKey"),
                        sourceQuote = o.optString("sourceQuote"),
                        keywordsCsv = o.optString("keywordsCsv"),
                        importance = o.optDouble("importance", 0.6).toFloat(),
                        activationCount = o.optInt("activationCount", 1),
                        lastActivatedAt = o.optLong("lastActivatedAt", System.currentTimeMillis()),
                        createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                        status = o.optString("status", MemoryNeuronEntity.STATUS_ACTIVE),
                        supersededById = sup,
                        pinned = o.optBoolean("pinned", false)
                    )
                )
            }
        }
    }

    private fun parseEdges(array: JSONArray?): List<SynapseEdgeEntity> {
        if (array == null) return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val o = array.optJSONObject(i) ?: continue
                add(
                    SynapseEdgeEntity(
                        id = o.optLong("id", 0L),
                        fromNeuronId = o.optLong("fromNeuronId"),
                        toNeuronId = o.optLong("toNeuronId"),
                        relationLabel = o.optString("relationLabel", "关联"),
                        weight = o.optDouble("weight", 1.0).toFloat(),
                        lastReinforcedAt = o.optLong("lastReinforcedAt", System.currentTimeMillis())
                    )
                )
            }
        }
    }

    private fun parseDiaries(array: JSONArray?): List<DiaryEntryEntity> {
        if (array == null) return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val o = array.optJSONObject(i) ?: continue
                add(
                    DiaryEntryEntity(
                        dateKey = o.optString("dateKey"),
                        title = o.optString("title"),
                        content = o.optString("content"),
                        moodTone = o.optString("moodTone", "平淡温暖"),
                        evidenceMessageIdsCsv = o.optString("evidenceMessageIdsCsv", ""),
                        reasoningContent = o.optString("reasoningContent", ""),
                        isAutoGenerated = o.optBoolean("isAutoGenerated", false),
                        createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                        updatedAt = o.optLong("updatedAt", System.currentTimeMillis())
                    )
                )
            }
        }
    }

    private fun parseTraits(array: JSONArray?): List<RelationshipTraitEntity> {
        if (array == null) return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val o = array.optJSONObject(i) ?: continue
                add(
                    RelationshipTraitEntity(
                        id = o.optLong("id", 0L),
                        observation = o.optString("observation"),
                        category = o.optString("category", "相处默契"),
                        sourceDateKey = o.optString("sourceDateKey"),
                        createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                        updatedAt = o.optLong("updatedAt", System.currentTimeMillis())
                    )
                )
            }
        }
    }

    companion object {
        const val SCHEMA_VERSION = 2
    }
}
