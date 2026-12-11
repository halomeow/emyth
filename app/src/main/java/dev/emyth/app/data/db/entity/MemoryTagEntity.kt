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
 * 记忆标签（四轴）
 *
 * axis 取值：
 * - keyword 关键词（原文里出现的词，召回时当磁铁）
 * - topic   主题（一句话的主题归类）
 * - emotion 情绪
 * - person  人物
 *
 * 同一条记忆同一轴上不重复：唯一索引 entry_id + axis + tag。
 */
@Entity(
    tableName = "memory_tags",
    indices = [
        Index("entry_id"),
        Index(value = ["entry_id", "axis", "tag"], unique = true),
    ],
)
data class MemoryTagEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,

    @ColumnInfo("entry_id")
    val entryId: Int,

    /** keyword / topic / emotion / person */
    @ColumnInfo("axis")
    val axis: String,

    @ColumnInfo("tag")
    val tag: String,

    /** 轴内权重，0f~1f */
    @ColumnInfo("weight")
    val weight: Float = 1f,
)
