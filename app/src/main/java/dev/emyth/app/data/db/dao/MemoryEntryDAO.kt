/*
 * Emyth
 * 衍生自 RikkaHub (https://github.com/rikkahub/rikkahub)，原作者 RE
 * 本项目基于 GNU AGPL v3 开源，详见根目录 LICENSE 文件
 */

package dev.emyth.app.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import dev.emyth.app.data.db.entity.MemoryEntryEntity
import dev.emyth.app.data.db.entity.MemoryTagEntity
import dev.emyth.app.data.db.entity.TaggerWatermarkEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface MemoryEntryDAO {

    // ===== 条目 =====

    @Insert
    suspend fun insertEntry(entry: MemoryEntryEntity): Long

    @Insert
    suspend fun insertEntries(entries: List<MemoryEntryEntity>): List<Long>

    @Update
    suspend fun updateEntry(entry: MemoryEntryEntity)

    @Query("SELECT * FROM memory_entries WHERE id = :id")
    suspend fun getEntryById(id: Int): MemoryEntryEntity?

    @Query(
        """
        SELECT * FROM memory_entries
        WHERE active = 1
          AND (:assistantId IS NULL OR assistant_id IS NULL OR assistant_id = :assistantId)
        ORDER BY created_at DESC
        """
    )
    suspend fun getActiveEntries(assistantId: String?): List<MemoryEntryEntity>

    @Query(
        """
        SELECT * FROM memory_entries
        WHERE active = 1
          AND (:assistantId IS NULL OR assistant_id IS NULL OR assistant_id = :assistantId)
        ORDER BY created_at DESC
        LIMIT :limit
        """
    )
    suspend fun getActiveEntriesLimit(assistantId: String?, limit: Int): List<MemoryEntryEntity>

    @Query("SELECT * FROM memory_entries WHERE active = 1 ORDER BY created_at DESC LIMIT :limit")
    fun observeActiveEntries(limit: Int): Flow<List<MemoryEntryEntity>>

    /** 还没有任何标签的有效条目，按 id 升序，配合水位线分批打标 */
    @Query(
        """
        SELECT * FROM memory_entries
        WHERE active = 1 AND id > :watermark
          AND id NOT IN (SELECT entry_id FROM memory_tags)
        ORDER BY id ASC
        LIMIT :limit
        """
    )
    suspend fun getUntaggedEntries(watermark: Int, limit: Int): List<MemoryEntryEntity>

    @Query("UPDATE memory_entries SET active = 0, updated_at = :updatedAt WHERE id = :id")
    suspend fun softDelete(id: Int, updatedAt: Long)

    @Query("UPDATE memory_entries SET detail = :detail, summary = :summary, updated_at = :updatedAt WHERE id = :id")
    suspend fun updateDetail(id: Int, detail: String, summary: String, updatedAt: Long)

    @Query("UPDATE memory_entries SET summary = :summary, updated_at = :updatedAt WHERE id = :id")
    suspend fun updateSummary(id: Int, summary: String, updatedAt: Long)

    @Query("SELECT COUNT(*) FROM memory_entries WHERE active = 1")
    suspend fun countActive(): Int

    @Query("SELECT COUNT(*) FROM memory_entries WHERE active = 0")
    suspend fun countArchived(): Int

    @Query("SELECT COUNT(*) FROM memory_entries WHERE active = 1 AND assistant_id = :assistantId")
    suspend fun countActiveByAssistant(assistantId: String): Int

    @Query("SELECT MAX(id) FROM memory_entries")
    suspend fun getMaxId(): Int?

    /** 物理清理：软删条目超过保留天数后彻底删除，标签由调用方一并清理 */
    @Query("DELETE FROM memory_entries WHERE active = 0 AND updated_at < :before")
    suspend fun purgeArchivedBefore(before: Long): Int

    // ===== 标签 =====

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTags(tags: List<MemoryTagEntity>)

    @Query("DELETE FROM memory_tags WHERE entry_id = :entryId")
    suspend fun deleteTagsOfEntry(entryId: Int)

    @Query("SELECT * FROM memory_tags WHERE entry_id = :entryId")
    suspend fun getTagsOfEntry(entryId: Int): List<MemoryTagEntity>

    @Query("SELECT * FROM memory_tags WHERE entry_id IN (:entryIds)")
    suspend fun getTagsOfEntries(entryIds: List<Int>): List<MemoryTagEntity>

    @Query("SELECT DISTINCT tag FROM memory_tags WHERE axis = :axis LIMIT :limit")
    suspend fun getTagsByAxis(axis: String, limit: Int): List<String>

    @Query("SELECT COUNT(*) FROM memory_tags")
    suspend fun countTags(): Int

    @Query("DELETE FROM memory_tags WHERE entry_id NOT IN (SELECT id FROM memory_entries)")
    suspend fun pruneOrphanTags(): Int

    // ===== 水位线 =====

    @Query("SELECT * FROM tagger_watermark WHERE id = 1")
    suspend fun getWatermark(): TaggerWatermarkEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWatermark(watermark: TaggerWatermarkEntity)
}
