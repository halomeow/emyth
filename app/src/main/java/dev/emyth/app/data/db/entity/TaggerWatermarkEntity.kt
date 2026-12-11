/*
 * Emyth
 * 衍生自 RikkaHub (https://github.com/rikkahub/rikkahub)，原作者 RE
 * 本项目基于 GNU AGPL v3 开源，详见根目录 LICENSE 文件
 */

package dev.emyth.app.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 打标水位线：记录打标任务上次处理到的记忆 id。
 * 只有一行，id 固定为 1。
 */
@Entity(tableName = "tagger_watermark")
data class TaggerWatermarkEntity(
    @PrimaryKey
    val id: Int = 1,

    @ColumnInfo("last_entry_id")
    val lastEntryId: Int = 0,

    @ColumnInfo("updated_at")
    val updatedAt: Long = 0L,
)
