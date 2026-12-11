/*
 * Emyth
 * 衍生自 RikkaHub (https://github.com/rikkahub/rikkahub)，原作者 RE
 * 本项目基于 GNU AGPL v3 开源，详见根目录 LICENSE 文件
 */

package dev.emyth.app.data.service

import dev.emyth.app.data.db.entity.MemoryTagEntity
import java.security.MessageDigest

/**
 * 磁铁召回的打分与预算工具。
 *
 * 规则：
 * - 关键词当磁铁：原文命中 + 标签命中累计相关度
 * - 四轴权重不同：keyword 1.0 / person 0.8 / topic 0.7 / emotion 0.4
 * - 时间衰减：0.9^(天数/30)，半年前的记忆不会盖过上周的
 * - 字符预算：默认 1200 字，装满即停，不再硬塞
 */
object MemoryMagnet {

    const val DEFAULT_BUDGET = 1200

    private val CJK_RUN = Regex("[\\u4e00-\\u9fa5]{2,}")
    private val LATIN_WORD = Regex("[A-Za-z0-9_+#.\\-]{2,}")

    private val STOPWORDS = setOf(
        "的", "了", "是", "在", "有", "和", "就", "都", "也", "很", "我", "你", "他",
        "她", "它", "这", "那", "什么", "怎么", "可以", "一个", "我们", "你们", "他们",
        "the", "and", "for", "you", "are", "was", "with", "that", "this",
    )

    private fun axisFactor(axis: String): Double = when (axis) {
        MemoryTagger.AXIS_KEYWORD -> 1.0
        MemoryTagger.AXIS_PERSON -> 0.8
        MemoryTagger.AXIS_TOPIC -> 0.7
        MemoryTagger.AXIS_EMOTION -> 0.4
        else -> 0.5
    }

    fun tokenize(text: String): Set<String> {
        if (text.isBlank()) return emptySet()
        val tokens = LinkedHashSet<String>()
        LATIN_WORD.findAll(text.lowercase()).forEach { m ->
            val w = m.value.trim('.', '-', '_')
            if (w.length >= 2 && w !in STOPWORDS) tokens += w
        }
        CJK_RUN.findAll(text).forEach { m ->
            val run = m.value
            if (run.length <= 4) {
                if (run !in STOPWORDS) tokens += run
            } else {
                for (i in 0 until run.length - 1) {
                    val bi = run.substring(i, i + 2)
                    if (bi !in STOPWORDS) tokens += bi
                }
            }
        }
        return tokens
    }

    /**
     * 单条记忆相关度，0 表示与本次对话无关。
     */
    fun score(
        detail: String,
        summary: String,
        tags: List<MemoryTagEntity>,
        queryTokens: Set<String>,
        createdAt: Long,
        now: Long = System.currentTimeMillis(),
    ): Double {
        if (queryTokens.isEmpty()) return 0.0
        val haystack = (summary + "\n" + detail).lowercase()
        var textHits = 0
        queryTokens.forEach { token ->
            if (haystack.contains(token)) textHits++
        }
        var tagScore = 0.0
        tags.forEach { tag ->
            if (tag.tag in queryTokens) {
                tagScore += axisFactor(tag.axis) * tag.weight
            }
        }
        val raw = textHits * 1.2 + tagScore * 1.5
        if (raw <= 0.0) return 0.0
        val days = ((now - createdAt).coerceAtLeast(0L)) / 86_400_000.0
        val decay = Math.pow(0.9, days / 30.0)
        return raw * decay
    }

    /** prompt 指纹，用来判断注入块这次有没有变化 */
    fun fingerprint(text: String): String {
        if (text.isBlank()) return ""
        val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray())
        return digest.take(4).joinToString("") { "%02x".format(it) }
    }
}
