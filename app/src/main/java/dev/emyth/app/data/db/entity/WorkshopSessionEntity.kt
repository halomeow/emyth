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
 * 工作间里的一张「施工单」，每张施工单对应一个独立对话和一个文件目录。
 * 目录位置：/storage/emulated/0/rikanox/workshop/<id>/
 */
@Entity(
    tableName = "workshop_sessions",
    indices = [Index("updated_at")],
)
data class WorkshopSessionEntity(
    @PrimaryKey
    val id: String,

    @ColumnInfo("title")
    val title: String,

    /** building / done / paused */
    @ColumnInfo("status")
    val status: String = "building",

    @ColumnInfo("created_at")
    val createdAt: Long,

    @ColumnInfo("updated_at")
    val updatedAt: Long,
)
