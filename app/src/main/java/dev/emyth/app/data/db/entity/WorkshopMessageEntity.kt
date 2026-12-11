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

/** 施工单里的一条消息（user / assistant / system） */
@Entity(
    tableName = "workshop_messages",
    indices = [Index("session_id")],
)
data class WorkshopMessageEntity(
    @PrimaryKey
    val id: String,

    @ColumnInfo("session_id")
    val sessionId: String,

    @ColumnInfo("role")
    val role: String,

    @ColumnInfo("content")
    val content: String,

    @ColumnInfo("created_at")
    val createdAt: Long,
)
