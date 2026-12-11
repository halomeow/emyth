/*
 * Emyth
 * 衍生自 RikkaHub (https://github.com/rikkahub/rikkahub)，原作者 RE
 * 本项目基于 GNU AGPL v3 开源，详见根目录 LICENSE 文件
 */

package dev.emyth.app.data.db.migrations

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * v29 -> v30
 *
 * 记忆库换代：旧的 memory_bank 单表拆成
 * - memory_entries：正文 + 软删标记
 * - memory_tags：四轴标签（keyword / topic / emotion / person）
 * - tagger_watermark：打标水位线
 *
 * 旧表不删除，数据按 content -> detail 原样继承，
 * summary 留空由打标任务回填，active 全部置 1。
 *
 * 同时新增玩具箱「工作间」所需的两张表：
 * - workshop_sessions：每张施工单 = 一个独立对话
 * - workshop_messages：施工单内的消息
 */
object Migration_29_30 : Migration(29, 30) {
    override fun migrate(db: SupportSQLiteDatabase) {
        // ===== 记忆库 =====
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `memory_entries` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `summary` TEXT NOT NULL,
                `detail` TEXT NOT NULL,
                `active` INTEGER NOT NULL,
                `assistant_id` TEXT,
                `source_type` TEXT NOT NULL,
                `conversation_id` TEXT,
                `role` TEXT,
                `created_at` INTEGER NOT NULL,
                `updated_at` INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_memory_entries_assistant_id` ON `memory_entries` (`assistant_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_memory_entries_active` ON `memory_entries` (`active`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_memory_entries_created_at` ON `memory_entries` (`created_at`)")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `memory_tags` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `entry_id` INTEGER NOT NULL,
                `axis` TEXT NOT NULL,
                `tag` TEXT NOT NULL,
                `weight` REAL NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_memory_tags_entry_id` ON `memory_tags` (`entry_id`)")
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_memory_tags_entry_id_axis_tag` " +
                "ON `memory_tags` (`entry_id`, `axis`, `tag`)"
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `tagger_watermark` (
                `id` INTEGER NOT NULL,
                `last_entry_id` INTEGER NOT NULL,
                `updated_at` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        db.execSQL("INSERT OR REPLACE INTO `tagger_watermark` (`id`, `last_entry_id`, `updated_at`) VALUES (1, 0, 0)")

        // 旧数据无损继承
        db.execSQL(
            """
            INSERT INTO `memory_entries`
                (`summary`, `detail`, `active`, `assistant_id`, `source_type`, `conversation_id`, `role`, `created_at`, `updated_at`)
            SELECT
                '', `content`, 1, `assistant_id`, `type`, `conversation_id`, `role`, `created_at`, `created_at`
            FROM `memory_bank`
            """.trimIndent()
        )

        // ===== 工作间 =====
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `workshop_sessions` (
                `id` TEXT NOT NULL,
                `title` TEXT NOT NULL,
                `status` TEXT NOT NULL,
                `created_at` INTEGER NOT NULL,
                `updated_at` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_workshop_sessions_updated_at` ON `workshop_sessions` (`updated_at`)")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `workshop_messages` (
                `id` TEXT NOT NULL,
                `session_id` TEXT NOT NULL,
                `role` TEXT NOT NULL,
                `content` TEXT NOT NULL,
                `created_at` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_workshop_messages_session_id` ON `workshop_messages` (`session_id`)")
    }
}
