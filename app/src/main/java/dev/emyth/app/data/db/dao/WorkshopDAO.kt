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
import dev.emyth.app.data.db.entity.WorkshopMessageEntity
import dev.emyth.app.data.db.entity.WorkshopSessionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkshopDAO {

    @Query("SELECT * FROM workshop_sessions ORDER BY updated_at DESC")
    fun observeSessions(): Flow<List<WorkshopSessionEntity>>

    @Query("SELECT * FROM workshop_sessions WHERE id = :id")
    suspend fun getSession(id: String): WorkshopSessionEntity?

    @Query("SELECT * FROM workshop_messages WHERE session_id = :sessionId ORDER BY created_at ASC")
    fun observeMessages(sessionId: String): Flow<List<WorkshopMessageEntity>>

    @Query("SELECT * FROM workshop_messages WHERE session_id = :sessionId ORDER BY created_at ASC")
    suspend fun getMessages(sessionId: String): List<WorkshopMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSession(session: WorkshopSessionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessage(message: WorkshopMessageEntity)

    @Query("UPDATE workshop_sessions SET title = :title, updated_at = :updatedAt WHERE id = :id")
    suspend fun renameSession(id: String, title: String, updatedAt: Long)

    @Query("UPDATE workshop_sessions SET status = :status, updated_at = :updatedAt WHERE id = :id")
    suspend fun setStatus(id: String, status: String, updatedAt: Long)

    @Query("UPDATE workshop_sessions SET updated_at = :updatedAt WHERE id = :id")
    suspend fun touchSession(id: String, updatedAt: Long)

    @Query("DELETE FROM workshop_sessions WHERE id = :id")
    suspend fun deleteSession(id: String)

    @Query("DELETE FROM workshop_messages WHERE session_id = :sessionId")
    suspend fun deleteMessagesOfSession(sessionId: String)

    @Query("DELETE FROM workshop_messages WHERE id = :id")
    suspend fun deleteMessage(id: String)

    @Query("DELETE FROM workshop_messages WHERE session_id = :sessionId")
    suspend fun clearMessages(sessionId: String)

    /** 没有消息的空施工单，用于一键清理 */
    @Query(
        """
        SELECT * FROM workshop_sessions
        WHERE id NOT IN (SELECT DISTINCT session_id FROM workshop_messages)
        """
    )
    suspend fun getEmptySessions(): List<WorkshopSessionEntity>

    @Query("SELECT COUNT(*) FROM workshop_messages WHERE session_id = :sessionId")
    suspend fun countMessages(sessionId: String): Int

    @Query("SELECT COUNT(*) FROM workshop_sessions")
    fun observeSessionCount(): Flow<Int>
}
