/*
 * Emyth
 * 衍生自 RikkaHub (https://github.com/rikkahub/rikkahub)，原作者 RE
 * 本项目基于 GNU AGPL v3 开源，详见根目录 LICENSE 文件
 */

package dev.emyth.app.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 记忆条目（新记忆库）
 *
 * 与旧 memory_bank 的区别：
 * - 只有一条正文字段 detail，summary 由打标任务生成的一句话摘要（可为空串）
 * - active = 0 表示软删，召回时直接过滤，不再物理删除
 * - 时间统一按 UTC 毫秒入库
 */
@Entity(
    tableName = "memory_entries",
    indices = [
        Index("assistant_id"),
        Index("active"),
        Index("created_at"),
    ],
)
data class MemoryEntryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,

    /** 一句话摘要，由打标任务回填，未回填时为空串 */
    @ColumnInfo("summary")
    val summary: String = "",

    /** 记忆正文 */
    @ColumnInfo("detail")
    val detail: String = "",

    /** 1 = 有效，0 = 软删 */
    @ColumnInfo("active")
    val active: Int = 1,

    /** 归属助手，null 表示全局 */
    @ColumnInfo("assistant_id")
    val assistantId: String? = null,

    /** 来源类型：message / manual / phase_summary / daily_summary / auto_summary */
    @ColumnInfo("source_type")
    val sourceType: String = "message",

    @ColumnInfo("conversation_id")
    val conversationId: String? = null,

    /** 消息角色：user / assistant */
    @ColumnInfo("role")
    val role: String? = null,

    /** 创建时间（UTC 毫秒） */
    @ColumnInfo("created_at")
    val createdAt: Long = System.currentTimeMillis(),

    /** 最近修改时间（UTC 毫秒） */
    @ColumnInfo("updated_at")
    val updatedAt: Long = System.currentTimeMillis(),
)
