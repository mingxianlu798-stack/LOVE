package com.example.core.brain

import org.json.JSONArray
import org.json.JSONObject

data class ParsedChatReply(
    val reply: String,
    val referencedNeuronIds: List<Long>,
    val moodHint: String
)

data class ParsedNeuronCandidate(
    val category: String,
    val fact: String,
    val sourceQuote: String,
    val keywords: List<String>,
    val importance: Float,
    val supersedesNeuronId: Long?,
    val relatedNeuronIds: List<Long>,
    val sourceSpeaker: String = "USER"
)

data class ParsedDiaryResponse(
    val title: String,
    val content: String,
    val moodTone: String,
    val evidenceMessageIds: List<Long>,
    val newTrait: String?
)

/**
 * 容错 JSON 解析器：
 * 即使模型偶尔带了 ```json 包裹或纯文本回复，也能稳妥提取，绝不把原始代码吐给用户。
 */
object PromptJsonParser {

    fun parseChatReply(raw: String): ParsedChatReply {
        val json = extractJsonObject(raw)
        if (json != null) {
            val reply = json.optString("reply", "").trim()
            if (reply.isNotBlank()) {
                return ParsedChatReply(
                    reply = stripInlineTagNoise(reply),
                    referencedNeuronIds = parseLongArray(json.optJSONArray("referenced_neuron_ids")),
                    moodHint = json.optString("mood_hint", "温柔").trim().ifBlank { "温柔" }
                )
            }
        }

        val memIds = ArrayList<Long>()
        val memTagRegex = Regex("\\[\\[MEM:([^\\]]+)\\]\\]", RegexOption.IGNORE_CASE)
        memTagRegex.findAll(raw).forEach { match ->
            match.groupValues.getOrNull(1)?.split(",", "，", " ")?.forEach { token ->
                val id = token.trim().removePrefix("N").removePrefix("n").toLongOrNull()
                if (id != null && id > 0L) memIds.add(id)
            }
        }
        val cleaned = raw
            .replace(memTagRegex, "")
            .let { stripInlineTagNoise(it) }
            .trim()

        return ParsedChatReply(
            reply = cleaned,
            referencedNeuronIds = memIds.distinct(),
            moodHint = "温柔"
        )
    }

    fun parseMemoryExtraction(raw: String): List<ParsedNeuronCandidate> {
        val json = extractJsonObject(raw) ?: return emptyList()
        val array = json.optJSONArray("neurons") ?: return emptyList()
        val list = ArrayList<ParsedNeuronCandidate>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val fact = obj.optString("fact", "").trim()
            if (fact.length < 4) continue
            val keywordsArr = obj.optJSONArray("keywords")
            val keywords = ArrayList<String>()
            if (keywordsArr != null) {
                for (k in 0 until keywordsArr.length()) {
                    val kw = keywordsArr.optString(k, "").trim()
                    if (kw.isNotBlank()) keywords.add(kw)
                }
            }
            val supersedesRaw = obj.opt("supersedes_neuron_id")
            val supersedesId = when (supersedesRaw) {
                is Number -> supersedesRaw.toLong()
                is String -> supersedesRaw.removePrefix("N").removePrefix("n").toLongOrNull()
                else -> null
            }
            val speakerRaw = obj.optString("source_speaker", "USER").trim().uppercase()
            val normalizedSpeaker = if (speakerRaw == "COMPANION" || speakerRaw == "ASSISTANT") {
                "COMPANION"
            } else {
                "USER"
            }
            list.add(
                ParsedNeuronCandidate(
                    category = obj.optString("category", "EVENT"),
                    fact = fact,
                    sourceQuote = obj.optString("source_quote", "").trim(),
                    keywords = keywords,
                    importance = obj.optDouble("importance", 0.65).toFloat().coerceIn(0.2f, 1.0f),
                    supersedesNeuronId = supersedesId,
                    relatedNeuronIds = parseLongArray(obj.optJSONArray("related_neuron_ids")),
                    sourceSpeaker = normalizedSpeaker
                )
            )
        }
        return list
    }

    fun parseDiaryResponse(raw: String): ParsedDiaryResponse? {
        val json = extractJsonObject(raw) ?: return null
        val content = json.optString("content", "").trim()
        if (content.isBlank()) return null
        val title = json.optString("title", "今日拾记").trim().ifBlank { "今日拾记" }
        val moodTone = json.optString("mood_tone", "平淡温暖").trim().ifBlank { "平淡温暖" }
        val newTraitRaw = if (json.isNull("new_trait")) "" else json.optString("new_trait", "").trim()
        return ParsedDiaryResponse(
            title = title,
            content = stripInlineTagNoise(content),
            moodTone = moodTone,
            evidenceMessageIds = parseLongArray(json.optJSONArray("evidence_message_ids")),
            newTrait = newTraitRaw.takeIf { it.length in 4..48 && it.lowercase() != "null" }
        )
    }

    private fun extractJsonObject(raw: String): JSONObject? {
        val cleaned = raw
            .replace("```json", "", ignoreCase = true)
            .replace("```", "")
            .trim()
        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        return try {
            JSONObject(cleaned.substring(start, end + 1))
        } catch (_: Exception) {
            null
        }
    }

    private fun parseLongArray(array: JSONArray?): List<Long> {
        if (array == null) return emptyList()
        val result = ArrayList<Long>()
        for (i in 0 until array.length()) {
            val item = array.opt(i)
            val parsed = when (item) {
                is Number -> item.toLong()
                is String -> item.trim()
                    .removePrefix("N").removePrefix("n")
                    .removePrefix("MSG#").removePrefix("#")
                    .toLongOrNull()
                else -> null
            }
            if (parsed != null && parsed > 0L) result.add(parsed)
        }
        return result.distinct()
    }

    private fun stripInlineTagNoise(text: String): String {
        return text
            .replace(Regex("\\[(?:N|MSG#)\\d+]"), "")
            .trim()
    }
}
