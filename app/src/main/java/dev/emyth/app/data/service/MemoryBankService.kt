/*
 * Emyth
 * 衍生自 RikkaHub (https://github.com/rikkahub/rikkahub)，原作者 RE
 * 本项目基于 GNU AGPL v3 开源，详见根目录 LICENSE 文件
 */

package dev.emyth.app.data.service

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import dev.emyth.app.data.db.dao.MemoryBankDAO
import dev.emyth.app.data.db.dao.MemoryEntryDAO
import dev.emyth.app.data.db.entity.MemoryBankEntity
import dev.emyth.app.data.db.entity.MemoryEntryEntity
import dev.emyth.app.data.db.entity.MemoryTagEntity
import dev.emyth.app.data.db.entity.TaggerWatermarkEntity
import okhttp3.OkHttpClient
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.sqrt

private const val TAG = "MemoryBankService"

class MemoryBankService(
    private val memoryBankDAO: MemoryBankDAO,
    private val memoryEntryDAO: MemoryEntryDAO,
    private val okHttpClient: OkHttpClient,
    private val context: Context,
) {
    data class MemoryStats(
        val total: Int = 0,
        val messageCount: Int = 0,
        val summaryCount: Int = 0,
        val manualCount: Int = 0,
        val vectorizedCount: Int = 0,
        val pendingCount: Int = 0,
        val failedCount: Int = 0,
    )

    val recallCount: Int = 3

    suspend fun getAssistantIds(): List<String> = withContext(Dispatchers.IO) {
        memoryBankDAO.getDistinctAssistantIds()
    }

    suspend fun getStats(assistantId: String? = null): MemoryStats = withContext(Dispatchers.IO) {
        val total = if (assistantId != null) {
            memoryBankDAO.getCountByAssistant(assistantId)
        } else {
            memoryBankDAO.getTotalCount()
        }
        val messageCount = if (assistantId != null) {
            memoryBankDAO.getCountByAssistantAndType(assistantId, "message")
        } else {
            memoryBankDAO.getCountByType("message")
        }
        val summaryCount = memoryBankDAO.getSummaryCount()
        val manualCount = if (assistantId != null) {
            memoryBankDAO.getCountByAssistantAndType(assistantId, "manual")
        } else {
            memoryBankDAO.getCountByType("manual")
        }
        val vectorizedCount = if (assistantId != null) {
            0
        } else {
            memoryBankDAO.getCountByVectorStatus("done")
        }
        val pendingCount = if (assistantId != null) {
            0
        } else {
            memoryBankDAO.getCountByVectorStatus("pending")
        }
        val failedCount = if (assistantId != null) {
            0
        } else {
            memoryBankDAO.getCountByVectorStatus("failed")
        }
        MemoryStats(
            total = total,
            messageCount = messageCount,
            summaryCount = summaryCount,
            manualCount = manualCount,
            vectorizedCount = vectorizedCount,
            pendingCount = pendingCount,
            failedCount = failedCount
        )
    }

    suspend fun getTodayPhaseSummaries(assistantId: String? = null): List<MemoryBankEntity> = withContext(Dispatchers.IO) {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        if (assistantId != null) {
            memoryBankDAO.getMemoriesByAssistantTypeAndDateGroup(assistantId, "phase_summary", today)
        } else {
            memoryBankDAO.getMemoriesByTypeAndDateGroup("phase_summary", today)
        }
    }

    suspend fun getDailySummaries(assistantId: String? = null): List<MemoryBankEntity> = withContext(Dispatchers.IO) {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        if (assistantId != null) {
            memoryBankDAO.getMemoriesByAssistantTypeAndDateGroup(assistantId, "daily_summary", today)
        } else {
            memoryBankDAO.getMemoriesByTypeAndDateGroup("daily_summary", today)
        }
    }

    suspend fun searchMemories(
        keyword: String = "",
        type: String = "",
        limit: Int = 100,
        assistantId: String? = null
    ): List<MemoryBankEntity> = withContext(Dispatchers.IO) {
        if (keyword.isNotBlank() && type.isNotBlank()) {
            memoryBankDAO.searchMemoriesByKeywordAndType(keyword, type, limit)
        } else if (keyword.isNotBlank()) {
            memoryBankDAO.searchMemoriesByKeyword(keyword, limit)
        } else if (type.isNotBlank() && assistantId != null) {
            memoryBankDAO.getMemoriesByAssistantAndTypeLimit(assistantId, type, limit)
        } else if (type.isNotBlank()) {
            memoryBankDAO.getMemoriesByTypeLimit(type, limit)
        } else {
            memoryBankDAO.getRecentMemories(limit)
        }
    }

    suspend fun deleteMemory(id: Int) = withContext(Dispatchers.IO) {
        memoryBankDAO.deleteMemoryById(id)
    }

    suspend fun rebuildIndex() {
        // No-op: vector index removed
    }

    suspend fun processPendingVectors() {
        // No-op: vector processing removed
    }

    suspend fun saveManualMemory(content: String): MemoryBankEntity = withContext(Dispatchers.IO) {
        val entity = MemoryBankEntity(
            content = content,
            type = "manual"
        )
        val id = memoryBankDAO.insertMemory(entity).toInt()
        rememberEntry(detail = content, sourceType = "manual")
        entity.copy(id = id)
    }

    suspend fun recallMemories(query: String, count: Int): List<MemoryBankEntity> = withContext(Dispatchers.IO) {
        if (query.isNotBlank()) {
            memoryBankDAO.searchMemoriesByKeyword(query, count)
        } else {
            memoryBankDAO.getRecentMemories(count)
        }
    }

    // ==================== Vector Recall ====================

    /**
     * 向量召回：根据 query embedding 召回最相关的 N 条记忆
     * 在内存中计算余弦相似度
     */
    suspend fun vectorRecall(
        queryEmbedding: List<Float>,
        assistantId: String? = null,
        count: Int = recallCount
    ): List<MemoryBankEntity> = withContext(Dispatchers.IO) {
        val candidates = if (assistantId != null) {
            memoryBankDAO.getVectorizedMemoriesByAssistant(assistantId)
        } else {
            memoryBankDAO.getAllVectorizedMemories()
        }

        val scored = candidates.mapNotNull { memory ->
            val emb = parseEmbedding(memory.embedding) ?: return@mapNotNull null
            if (emb.size != queryEmbedding.size) return@mapNotNull null
            val similarity = cosineSimilarity(queryEmbedding, emb)
            memory to similarity
        }

        scored.sortedByDescending { it.second }
            .take(count)
            .map { it.first }
    }

    /**
     * 保存自动总结到记忆库
     */
    suspend fun saveAutoSummary(
        content: String,
        assistantId: String?,
        conversationId: String? = null
    ): MemoryBankEntity? = withContext(Dispatchers.IO) {
        try {
            val entity = MemoryBankEntity(
                content = content,
                type = "auto_summary",
                assistantId = assistantId,
                conversationId = conversationId,
                vectorStatus = "skipped"
            )
            val id = memoryBankDAO.insertMemory(entity).toInt()
            rememberEntry(
                detail = content,
                assistantId = assistantId,
                sourceType = "auto_summary",
                conversationId = conversationId,
            )
            entity.copy(id = id)
        } catch (e: Exception) {
            Log.e(TAG, "saveAutoSummary failed", e)
            null
        }
    }

    /**
     * 保存单条聊天记录到记忆库
     */
    suspend fun saveChatMessage(
        content: String,
        role: String,
        assistantId: String?,
        conversationId: String? = null
    ): MemoryBankEntity? = withContext(Dispatchers.IO) {
        try {
            val entity = MemoryBankEntity(
                content = content,
                type = "message",
                role = role,
                assistantId = assistantId,
                conversationId = conversationId,
                vectorStatus = "skipped"
            )
            val id = memoryBankDAO.insertMemory(entity).toInt()
            rememberEntry(
                detail = content,
                assistantId = assistantId,
                sourceType = "message",
                conversationId = conversationId,
                role = role,
            )
            entity.copy(id = id)
        } catch (e: Exception) {
            Log.e(TAG, "saveChatMessage failed", e)
            null
        }
    }

    // ==================== 记忆库 2.0（memory_entries） ====================

    data class RecalledMemory(
        val entry: MemoryEntryEntity,
        val tags: List<MemoryTagEntity>,
        val score: Double,
    )

    /** 写入一条记忆：自动摘要 + 四轴打标 + 落库 */
    suspend fun rememberEntry(
        detail: String,
        assistantId: String? = null,
        sourceType: String = "message",
        conversationId: String? = null,
        role: String? = null,
        createdAt: Long = System.currentTimeMillis(),
    ): MemoryEntryEntity? = withContext(Dispatchers.IO) {
        if (detail.isBlank()) return@withContext null
        try {
            val entry = MemoryEntryEntity(
                summary = MemoryTagger.summarize(detail),
                detail = detail,
                assistantId = assistantId,
                sourceType = sourceType,
                conversationId = conversationId,
                role = role,
                createdAt = createdAt,
                updatedAt = createdAt,
            )
            val id = memoryEntryDAO.insertEntry(entry).toInt()
            tagEntry(id, detail)
            entry.copy(id = id)
        } catch (e: Exception) {
            Log.e(TAG, "rememberEntry failed", e)
            null
        }
    }

    private suspend fun tagEntry(entryId: Int, detail: String) {
        val drafts = MemoryTagger.draftTags(detail).map {
            MemoryTagEntity(
                entryId = entryId,
                axis = it.axis,
                tag = it.tag,
                weight = it.weight,
            )
        }
        if (drafts.isNotEmpty()) memoryEntryDAO.insertTags(drafts)
    }

    /**
     * 水位线补标：给还没有标签的历史记忆补摘要和四轴标签。
     * 单条失败不阻塞，水位线按已处理到的 id 前移。
     */
    suspend fun tagPendingEntries(limit: Int = 50): Int = withContext(Dispatchers.IO) {
        val watermark = memoryEntryDAO.getWatermark()?.lastEntryId ?: 0
        val pending = memoryEntryDAO.getUntaggedEntries(watermark, limit)
        if (pending.isEmpty()) {
            val maxId = memoryEntryDAO.getMaxId() ?: watermark
            if (maxId != watermark) {
                memoryEntryDAO.upsertWatermark(
                    TaggerWatermarkEntity(lastEntryId = maxId, updatedAt = System.currentTimeMillis())
                )
            }
            return@withContext 0
        }
        var done = 0
        var lastId = watermark
        // 一旦某条失败就冻结水位线：失败条没有标签，id 必须 > 水位线才会被下一轮重新捞到，
        // 否则这条记忆会永久停在「无标签」状态（磁铁召回只能靠正文命中，标签那一半权重丢失）。
        var failed = false
        pending.forEach { entry ->
            try {
                tagEntry(entry.id, entry.detail)
                if (entry.summary.isBlank()) {
                    memoryEntryDAO.updateSummary(
                        id = entry.id,
                        summary = MemoryTagger.summarize(entry.detail),
                        updatedAt = System.currentTimeMillis(),
                    )
                }
                if (!failed) lastId = entry.id
                done++
            } catch (e: Exception) {
                Log.w(TAG, "tag failed for entry ${entry.id}", e)
                failed = true
            }
        }
        memoryEntryDAO.upsertWatermark(
            TaggerWatermarkEntity(lastEntryId = lastId, updatedAt = System.currentTimeMillis())
        )
        done
    }

    suspend fun listEntries(limit: Int = 300): List<MemoryEntryEntity> = withContext(Dispatchers.IO) {
        memoryEntryDAO.getActiveEntriesLimit(null, limit)
    }

    suspend fun getEntryTags(entryId: Int): List<MemoryTagEntity> = withContext(Dispatchers.IO) {
        memoryEntryDAO.getTagsOfEntry(entryId)
    }

    /** 编辑记忆：重写正文并重新打标 */
    suspend fun editEntry(id: Int, detail: String): Boolean = withContext(Dispatchers.IO) {
        if (detail.isBlank()) return@withContext false
        try {
            memoryEntryDAO.updateDetail(
                id = id,
                detail = detail,
                summary = MemoryTagger.summarize(detail),
                updatedAt = System.currentTimeMillis(),
            )
            memoryEntryDAO.deleteTagsOfEntry(id)
            tagEntry(id, detail)
            true
        } catch (e: Exception) {
            Log.e(TAG, "editEntry failed", e)
            false
        }
    }

    /** 删除记忆：软删，召回不再命中 */
    suspend fun forgetEntry(id: Int) = withContext(Dispatchers.IO) {
        memoryEntryDAO.softDelete(id, System.currentTimeMillis())
    }

    /** 彻底清理软删超过 [days] 天的记忆 */
    suspend fun purgeArchived(days: Int = 30): Int = withContext(Dispatchers.IO) {
        val before = System.currentTimeMillis() - days * 86_400_000L
        val removed = memoryEntryDAO.purgeArchivedBefore(before)
        memoryEntryDAO.pruneOrphanTags()
        removed
    }

    /**
     * 磁铁召回：关键词命中 + 标签命中 + 时间衰减，按字符预算收敛。
     */
    suspend fun recallByMagnet(
        query: String,
        assistantId: String? = null,
        budget: Int = MemoryMagnet.DEFAULT_BUDGET,
        maxItems: Int = 8,
    ): List<RecalledMemory> = withContext(Dispatchers.IO) {
        val queryTokens = MemoryMagnet.tokenize(query)
        if (queryTokens.isEmpty()) return@withContext emptyList()
        val candidates = memoryEntryDAO.getActiveEntriesLimit(assistantId, 300)
        if (candidates.isEmpty()) return@withContext emptyList()
        val tagMap = memoryEntryDAO.getTagsOfEntries(candidates.map { it.id }).groupBy { it.entryId }
        val now = System.currentTimeMillis()
        var remaining = budget
        val result = mutableListOf<RecalledMemory>()
        candidates
            .map { entry ->
                val tags = tagMap[entry.id].orEmpty()
                RecalledMemory(
                    entry = entry,
                    tags = tags,
                    score = MemoryMagnet.score(entry.detail, entry.summary, tags, queryTokens, entry.createdAt, now),
                )
            }
            .filter { it.score > 0.0 }
            .sortedByDescending { it.score }
            .forEach { recalled ->
                if (result.size >= maxItems || remaining <= 0) return@forEach
                val cost = promptLine(recalled.entry).length
                if (cost <= remaining) {
                    result += recalled
                    remaining -= cost
                }
            }
        result
    }

    /**
     * 生成注入到系统提示词的分层记忆块。
     * 空层整块消失；块头带指纹，方便判断这次注入是否变化。
     */
    suspend fun buildRecallBlock(
        query: String,
        assistantId: String? = null,
    ): String = withContext(Dispatchers.IO) {
        val candidates = memoryEntryDAO.getActiveEntriesLimit(assistantId, 300)
        if (candidates.isEmpty()) return@withContext ""
        val tagMap = memoryEntryDAO.getTagsOfEntries(candidates.map { it.id }).groupBy { it.entryId }
        var remaining = MemoryMagnet.DEFAULT_BUDGET

        // resident：手动记下的、日总结、阶段总结这类长期事实，无条件带上
        val residentLines = mutableListOf<String>()
        // 按 entry id 去重（不是按渲染后的行文本）：不同条目的摘要可能渲染成同一行，
        // 用文本比较会把后者从 triggered 层里误吞掉。
        val residentIds = mutableSetOf<Int>()
        candidates
            .filter { it.sourceType != "message" }
            .take(3)
            .forEach { entry ->
                val line = promptLine(entry)
                if (line.length <= remaining) {
                    residentLines += line
                    residentIds += entry.id
                    remaining -= line.length
                }
            }

        // triggered：本次对话相关片段
        val queryTokens = MemoryMagnet.tokenize(query)
        val now = System.currentTimeMillis()
        val triggeredLines = mutableListOf<String>()
        if (queryTokens.isNotEmpty()) {
            candidates
                .filter { entry -> entry.id !in residentIds }
                .map { entry ->
                    val tags = tagMap[entry.id].orEmpty()
                    entry to MemoryMagnet.score(entry.detail, entry.summary, tags, queryTokens, entry.createdAt, now)
                }
                .filter { it.second > 0.0 }
                .sortedByDescending { it.second }
                .take(8)
                .forEach { (entry, _) ->
                    if (remaining <= 0) return@forEach
                    val line = promptLine(entry)
                    if (line.length <= remaining) {
                        triggeredLines += line
                        remaining -= line.length
                    }
                }
        }

        if (residentLines.isEmpty() && triggeredLines.isEmpty()) return@withContext ""

        val listing = buildString {
            if (residentLines.isNotEmpty()) {
                appendLine("### 长期事实")
                residentLines.forEach { appendLine(it) }
            }
            if (triggeredLines.isNotEmpty()) {
                appendLine("### 本次相关")
                triggeredLines.forEach { appendLine(it) }
            }
        }.trimEnd()

        val fingerprint = MemoryMagnet.fingerprint(listing)
        buildString {
            appendLine("## 记忆（本地记忆库）")
            appendLine("<!-- 指纹 $fingerprint -->")
            append(listing)
        }
    }

    private fun promptLine(entry: MemoryEntryEntity): String {
        val text = entry.summary.ifBlank { entry.detail }.replace("\n", " ").trim()
        val clipped = if (text.length > 120) text.take(120) + "…" else text
        return "- $clipped"
    }

    // ==================== Helper Methods ====================

    private fun parseEmbedding(embeddingJson: String?): List<Float>? {
        if (embeddingJson.isNullOrBlank()) return null
        return try {
            Json.decodeFromString<List<Float>>(embeddingJson)
        } catch (e: Exception) {
            null
        }
    }

    private fun cosineSimilarity(a: List<Float>, b: List<Float>): Float {
        var dot = 0.0
        var normA = 0.0
        var normB = 0.0
        for (i in a.indices) {
            dot += a[i] * b[i]
            normA += a[i] * a[i]
            normB += b[i] * b[i]
        }
        val denom = sqrt(normA) * sqrt(normB)
        return if (denom == 0.0) 0f else (dot / denom).toFloat()
    }
}
