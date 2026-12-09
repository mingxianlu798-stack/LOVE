package com.example.core.brain

import com.example.data.local.MemoryNeuronDao
import com.example.data.local.MemoryNeuronEntity
import com.example.data.local.SynapseEdgeDao
import com.example.data.local.SynapseEdgeEntity
import kotlin.math.exp
import kotlin.math.min

data class ActivatedMemory(
    val neuron: MemoryNeuronEntity,
    val score: Double,
    val viaSynapse: Boolean,
    val bridgedFromFact: String? = null
)

/**
 * 本地类脑神经元联想记忆引擎（纯本地离线毫秒级运行）：
 * 融合 HippoRAG 突触多跳联想 + Mem0 新旧事实冲突覆盖 + 艾宾浩斯遗忘强化曲线 + 赫布共同激活强化。
 */
class SynapticMemoryEngine(
    private val neuronDao: MemoryNeuronDao,
    private val edgeDao: SynapseEdgeDao
) {

    /**
     * 1. 根据当前输入激活最相关的记忆神经元（先直接命中种子节点，再沿突触边 1 跳联想扩散）。
     */
    suspend fun activateRelevantMemories(
        queryText: String,
        recentContextText: String = "",
        maxResults: Int = 5,
        nowMillis: Long = System.currentTimeMillis()
    ): List<ActivatedMemory> {
        val activeNeurons = neuronDao.getActiveNeurons()
        if (activeNeurons.isEmpty()) return emptyList()

        val queryTokens = tokenizeChineseAndLatin("$queryText $recentContextText")
        val directSeedTokens = tokenizeChineseAndLatin(queryText)

        // Step A: 计算直接激活分（词法重合 + 艾宾浩斯留存率 + 重要度 + 置顶加成）
        val scoredSeeds = activeNeurons.map { neuron ->
            val neuronTokens = tokenizeNeuron(neuron)
            val directOverlap = jaccardAndContainmentScore(directSeedTokens, neuronTokens)
            val contextOverlap = jaccardAndContainmentScore(queryTokens, neuronTokens)
            val retention = computeEbbinghausRetention(neuron, nowMillis)
            val pinBonus = if (neuron.pinned) 0.25 else 0.0
            val importanceBoost = neuron.importance * 0.20

            val lexicalSignal = directOverlap * 0.72 + contextOverlap * 0.28
            val totalScore = if (lexicalSignal > 0.02) {
                lexicalSignal * 0.70 + retention * 0.15 + importanceBoost + pinBonus
            } else {
                // 没有词法重合时，仅高权重置顶核心记忆保留极低底分
                if (neuron.pinned) 0.16 * retention else 0.0
            }
            neuron to totalScore
        }.filter { it.second > 0.12 }
            .sortedByDescending { it.second }

        val topSeeds = scoredSeeds.take(3)
        val resultMap = LinkedHashMap<Long, ActivatedMemory>()
        topSeeds.forEach { (neuron, score) ->
            resultMap[neuron.id] = ActivatedMemory(
                neuron = neuron,
                score = score,
                viaSynapse = false
            )
        }

        // Step B: HippoRAG 风格的 1 跳突触联想扩散（无需关键词完全重合也能联想到关联记忆）
        if (topSeeds.isNotEmpty()) {
            val seedIds = topSeeds.map { it.first.id }
            val activeById = activeNeurons.associateBy { it.id }
            val connectedEdges = edgeDao.getEdgesConnectedTo(seedIds)

            for (edge in connectedEdges) {
                val (seedId, targetId) = when {
                    edge.fromNeuronId in seedIds -> edge.fromNeuronId to edge.toNeuronId
                    edge.toNeuronId in seedIds -> edge.toNeuronId to edge.fromNeuronId
                    else -> continue
                }
                if (targetId in resultMap) continue
                val targetNeuron = activeById[targetId] ?: continue
                val seedEntry = resultMap[seedId] ?: continue

                val edgeStrength = (edge.weight / 5.0).coerceIn(0.2, 1.0)
                val targetRetention = computeEbbinghausRetention(targetNeuron, nowMillis)
                val propagatedScore = seedEntry.score * 0.62 * edgeStrength + targetRetention * 0.14

                if (propagatedScore > 0.12) {
                    val existing = resultMap[targetId]
                    if (existing == null || propagatedScore > existing.score) {
                        resultMap[targetId] = ActivatedMemory(
                            neuron = targetNeuron,
                            score = propagatedScore,
                            viaSynapse = true,
                            bridgedFromFact = seedEntry.neuron.fact
                        )
                    }
                }
            }
        }

        val finalActivated = resultMap.values
            .sortedByDescending { it.score }
            .take(maxResults)

        // Step C: 艾宾浩斯强化 + 赫布共同激活强化（一起被想起来的神经元突触变粗）
        if (finalActivated.isNotEmpty()) {
            reinforceCoActivated(finalActivated.map { it.neuron }, nowMillis)
        }

        return finalActivated
    }

    /**
     * 2. 写入新提炼出的记忆神经元，自动执行：
     *    - Mem0 风格冲突覆盖（新事实替代旧事实，旧节点标记 SUPERSEDED 不删除历史留痕）
     *    - 自动建立突触连线（显式关联 + 关键词自然重叠关联）
     */
    suspend fun integrateNewNeuron(
        category: String,
        fact: String,
        sourceMessageId: Long,
        sourceDateKey: String,
        sourceQuote: String,
        keywords: List<String>,
        importance: Float,
        supersedesNeuronId: Long?,
        explicitRelatedIds: List<Long>,
        nowMillis: Long = System.currentTimeMillis()
    ): Long? {
        val cleanFact = polishRoboticFactText(fact)
        if (cleanFact.length < 4) return null

        val activeNeurons = neuronDao.getActiveNeurons()
        val newTokens = tokenizeChineseAndLatin("$cleanFact ${keywords.joinToString(" ")}")

        // 去重保护：避免同一句事实反复生成重复神经元，改为直接强化旧神经元
        val duplicate = activeNeurons.firstOrNull { existing ->
            existing.id != supersedesNeuronId &&
                jaccardSimilarity(newTokens, tokenizeNeuron(existing)) >= 0.72
        }
        if (duplicate != null) {
            neuronDao.update(
                duplicate.copy(
                    activationCount = duplicate.activationCount + 1,
                    lastActivatedAt = nowMillis,
                    importance = min(1.0f, maxOf(duplicate.importance, importance))
                )
            )
            return duplicate.id
        }

        val cleanQuote = sourceQuote.trim().take(80)
        val cleanKeywords = keywords.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(8)
        val newId = neuronDao.insert(
            MemoryNeuronEntity(
                category = normalizeCategory(category),
                fact = cleanFact,
                sourceMessageId = sourceMessageId,
                sourceDateKey = sourceDateKey,
                sourceQuote = cleanQuote,
                keywordsCsv = cleanKeywords.joinToString(","),
                importance = importance.coerceIn(0.2f, 1.0f),
                activationCount = 1,
                lastActivatedAt = nowMillis,
                createdAt = nowMillis,
                status = MemoryNeuronEntity.STATUS_ACTIVE
            )
        )

        // 执行冲突覆盖：旧节点标为“已翻篇”，指向新神经元，杜绝记忆打架
        if (supersedesNeuronId != null && supersedesNeuronId != newId) {
            val oldNeuron = neuronDao.getNeuronById(supersedesNeuronId)
            if (oldNeuron != null && oldNeuron.status == MemoryNeuronEntity.STATUS_ACTIVE) {
                neuronDao.markSuperseded(
                    id = oldNeuron.id,
                    status = MemoryNeuronEntity.STATUS_SUPERSEDED,
                    supersededById = newId
                )
            }
        }

        // 建立显式突触连线
        val activeIdSet = activeNeurons.map { it.id }.toSet()
        val linkedTargets = LinkedHashSet<Long>()
        explicitRelatedIds.filter { it in activeIdSet && it != newId && it != supersedesNeuronId }
            .take(3)
            .forEach { targetId ->
                connectOrStrengthenSynapse(newId, targetId, "深度联想", 1.4f, nowMillis)
                linkedTargets.add(targetId)
            }

        // 自动发现语义关键词重叠的突触连线（让图谱自然长密）
        activeNeurons
            .filter { it.id != newId && it.id != supersedesNeuronId && it.id !in linkedTargets }
            .map { existing -> existing to jaccardSimilarity(newTokens, tokenizeNeuron(existing)) }
            .filter { it.second >= 0.18 }
            .sortedByDescending { it.second }
            .take(2)
            .forEach { (target, _) ->
                connectOrStrengthenSynapse(newId, target.id, "话题相连", 1.0f, nowMillis)
            }

        return newId
    }

    /**
     * 静默润色手机上已有的旧星星称呼（将生硬的“用户…”转为温柔的“你…”），
     * 完整保留原话出处、突触连线与置顶状态，绝不丢失历史数据。
     */
    suspend fun polishLegacyRoboticNeurons(companionName: String = "拾月"): Int {
        val all = neuronDao.getAllNeurons()
        var updatedCount = 0
        all.forEach { neuron ->
            val polished = polishRoboticFactText(neuron.fact, companionName)
            if (polished.isNotBlank() && polished != neuron.fact) {
                neuronDao.update(neuron.copy(fact = polished))
                updatedCount++
            }
        }
        return updatedCount
    }

    /**
     * 手动编辑某颗记忆星辰的正文，同时保留其原话溯源与突触连接。
     */
    suspend fun updateNeuronFact(neuronId: Long, rawFact: String): Boolean {
        val cleaned = rawFact.trim()
        if (cleaned.length < 2) return false
        val existing = neuronDao.getNeuronById(neuronId) ?: return false
        neuronDao.update(existing.copy(fact = cleaned))
        return true
    }

    /**
     * 艾宾浩斯遗忘强化留存分（0.05 ~ 1.0）：
     * 激活次数越多、重要度越高，半衰期越长；长期不提的琐事自然衰减。
     */
    fun computeEbbinghausRetention(
        neuron: MemoryNeuronEntity,
        nowMillis: Long = System.currentTimeMillis()
    ): Double {
        if (neuron.pinned) return 1.0
        val daysSince = ((nowMillis - neuron.lastActivatedAt).coerceAtLeast(0L)) / (1000.0 * 60 * 60 * 24)
        val stabilityDays = 7.0 * (1.0 + neuron.activationCount * 1.4 + neuron.importance * 3.2)
        return exp(-daysSince / stabilityDays).coerceIn(0.05, 1.0)
    }

    private suspend fun reinforceCoActivated(
        neurons: List<MemoryNeuronEntity>,
        nowMillis: Long
    ) {
        neurons.forEach { neuron ->
            neuronDao.update(
                neuron.copy(
                    activationCount = neuron.activationCount + 1,
                    lastActivatedAt = nowMillis
                )
            )
        }
        // 赫布定律：同时被唤醒的神经元之间强化突触连接
        if (neurons.size >= 2) {
            val topPair = neurons.take(3)
            for (i in 0 until topPair.size) {
                for (j in i + 1 until topPair.size) {
                    connectOrStrengthenSynapse(
                        fromId = topPair[i].id,
                        toId = topPair[j].id,
                        relationLabel = "共同唤起",
                        deltaWeight = 0.25f,
                        nowMillis = nowMillis
                    )
                }
            }
        }
    }

    private suspend fun connectOrStrengthenSynapse(
        fromId: Long,
        toId: Long,
        relationLabel: String,
        deltaWeight: Float,
        nowMillis: Long
    ) {
        val existing = edgeDao.findEdgeBetween(fromId, toId)
        if (existing != null) {
            edgeDao.update(
                existing.copy(
                    weight = (existing.weight + deltaWeight).coerceAtMost(5.0f),
                    lastReinforcedAt = nowMillis
                )
            )
        } else {
            edgeDao.insert(
                SynapseEdgeEntity(
                    fromNeuronId = fromId,
                    toNeuronId = toId,
                    relationLabel = relationLabel,
                    weight = deltaWeight.coerceIn(0.5f, 5.0f),
                    lastReinforcedAt = nowMillis
                )
            )
        }
    }

    private fun tokenizeNeuron(neuron: MemoryNeuronEntity): Set<String> {
        return tokenizeChineseAndLatin("${neuron.fact} ${neuron.keywordsCsv} ${neuron.sourceQuote}")
    }

    /**
     * 纯本地中英文分词器：提取英文词组 + 中文双字切词（Bigram）+ 过滤常见虚词，
     * 零第三方依赖即可实现极高的中文短句检索召回率。
     */
    internal fun tokenizeChineseAndLatin(text: String): Set<String> {
        val tokens = HashSet<String>()
        val lower = text.lowercase()

        // 英文和数字词
        Regex("[a-z0-9]{2,}").findAll(lower).forEach { tokens.add(it.value) }

        // 中文连续段切双字 Bigram（以及长度为 1 的重要汉字兜底）
        Regex("[\\u4e00-\\u9fa5]+").findAll(lower).forEach { match ->
            val seg = match.value
            if (seg.length == 1) {
                if (seg !in STOP_CHARS) tokens.add(seg)
            } else {
                for (i in 0 until seg.length - 1) {
                    val bigram = seg.substring(i, i + 2)
                    if (bigram !in STOP_BIGRAMS) {
                        tokens.add(bigram)
                    }
                }
            }
        }
        return tokens
    }

    private fun jaccardAndContainmentScore(query: Set<String>, target: Set<String>): Double {
        if (query.isEmpty() || target.isEmpty()) return 0.0
        var intersection = 0
        for (token in query) {
            if (token in target) intersection++
        }
        if (intersection == 0) return 0.0
        val containment = intersection.toDouble() / min(query.size, target.size).toDouble()
        val union = query.size + target.size - intersection
        val jaccard = intersection.toDouble() / union.toDouble()
        return containment * 0.65 + jaccard * 0.35
    }

    private fun jaccardSimilarity(a: Set<String>, b: Set<String>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        var intersection = 0
        for (token in a) {
            if (token in b) intersection++
        }
        val union = a.size + b.size - intersection
        return if (union == 0) 0.0 else intersection.toDouble() / union.toDouble()
    }

    private fun normalizeCategory(raw: String): String {
        return when (raw.trim().uppercase()) {
            "PERSON", "PREFERENCE", "EVENT", "PROMISE", "EMOTION", "HABIT", "WORLD",
            "COMPANION", "SHARED" -> raw.trim().uppercase()
            else -> "EVENT"
        }
    }

    companion object {
        private val STOP_CHARS = setOf("的", "了", "吗", "呢", "啊", "吧", "呀", "哦", "嗯", "哈", "我", "你", "他", "她")
        private val STOP_BIGRAMS = setOf("今天", "昨天", "明天", "觉得", "感觉", "有点", "一下", "什么", "怎么", "就是", "真的", "还是", "没有", "可以", "应该", "我们", "自己", "因为", "所以")
        private val DATE_PREFIX_REGEX = Regex("^(?:该?用户|主人)?(?:在|于)?20\\d{2}[-年/.]\\d{1,2}[-月/.]\\d{1,2}日?[，,、 ]*")
        private val YEAR_ONLY_PREFIX_REGEX = Regex("^(?:该?用户|主人)?(?:在|于)20\\d{2}年?(?:\\d{1,2}月)?(?:\\d{1,2}日)?[，,、 ]*")

        /**
         * 将冰冷第三人称日志体（如“用户今天又加班…”、“用户于2026年…”）润色为拾月视角的温柔第二/第一人称短句。
         */
        fun polishRoboticFactText(raw: String, companionName: String = "拾月"): String {
            var text = raw.trim()
            if (text.isEmpty()) return text

            // 1. 去掉生硬的“用户于2026年11月27日…”公文前缀
            val hadDatePrefix = DATE_PREFIX_REGEX.containsMatchIn(text) || YEAR_ONLY_PREFIX_REGEX.containsMatchIn(text)
            text = text
                .replace(DATE_PREFIX_REGEX, "那天你")
                .replace(YEAR_ONLY_PREFIX_REGEX, "那天你")

            // 2. 替换冰冷的“用户 / 该用户 / AI伴侣”称呼
            text = text
                .replace("该用户自己", "你自己")
                .replace("用户自己", "你自己")
                .replace("用户本人", "你")
                .replace("该用户", "你")
                .replace("用户", "你")
                .replace(Regex("^(?:AI伴侣|虚拟伴侣|伴侣|助手|AI)"), "我")
                .replace("AI伴侣", companionName.ifBlank { "我" })
                .replace("那天你你", "那天你")
                .replace("你你", "你")
                .trim()

            // 如果去掉日期前缀后句子意外丢失主语且很短，兜底保持可读
            if (hadDatePrefix && text.startsWith("那天你") && text.length <= 4) {
                return raw.trim().replace("该用户", "你").replace("用户", "你")
            }
            return text
        }
    }
}
