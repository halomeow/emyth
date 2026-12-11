/*
 * Emyth
 * 衍生自 RikkaHub (https://github.com/rikkahub/rikkahub)，原作者 RE
 * 本项目基于 GNU AGPL v3 开源，详见根目录 LICENSE 文件
 */

package dev.emyth.app.data.repository

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import dev.emyth.app.data.db.dao.WorkshopDAO
import dev.emyth.app.data.db.entity.WorkshopMessageEntity
import dev.emyth.app.data.db.entity.WorkshopSessionEntity
import dev.emyth.app.data.workshop.WorkshopBlueprint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

private const val TAG = "WorkshopRepository"
private const val TOYBOX_ROOT = "/storage/emulated/0/rikanox"
private const val WORKSHOP_ROOT = "$TOYBOX_ROOT/workshop"

/**
 * 工作间仓库：
 * - 施工单（= 一个独立对话）落在 workshop_sessions / workshop_messages
 * - 每张施工单的文件放在 /storage/emulated/0/rikanox/workshop/<id>/
 * - 成品可一键导入玩具箱根目录 /storage/emulated/0/rikanox/
 */
class WorkshopRepository(
    private val dao: WorkshopDAO,
) {
    val sessions: Flow<List<WorkshopSessionEntity>> = dao.observeSessions()

    fun messages(sessionId: String): Flow<List<WorkshopMessageEntity>> = dao.observeMessages(sessionId)

    fun sessionDir(sessionId: String): File = File(WORKSHOP_ROOT, sessionId)

    suspend fun createSession(title: String = "新施工单"): WorkshopSessionEntity = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val session = WorkshopSessionEntity(
            id = UUID.randomUUID().toString(),
            title = title,
            createdAt = now,
            updatedAt = now,
        )
        dao.upsertSession(session)
        sessionDir(session.id).mkdirs()
        session
    }

    suspend fun renameSession(sessionId: String, title: String) = withContext(Dispatchers.IO) {
        dao.renameSession(sessionId, title.take(40), System.currentTimeMillis())
    }

    suspend fun deleteSession(sessionId: String) = withContext(Dispatchers.IO) {
        dao.deleteMessagesOfSession(sessionId)
        dao.deleteSession(sessionId)
        sessionDir(sessionId).deleteRecursively()
    }

    suspend fun clearMessages(sessionId: String) = withContext(Dispatchers.IO) {
        dao.clearMessages(sessionId)
        dao.touchSession(sessionId, System.currentTimeMillis())
    }

    suspend fun deleteMessage(messageId: String) = withContext(Dispatchers.IO) {
        dao.deleteMessage(messageId)
    }

    suspend fun addMessage(
        sessionId: String,
        role: String,
        content: String,
    ): WorkshopMessageEntity = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val message = WorkshopMessageEntity(
            id = UUID.randomUUID().toString(),
            sessionId = sessionId,
            role = role,
            content = content,
            createdAt = now,
        )
        dao.upsertMessage(message)
        dao.touchSession(sessionId, now)
        val session = dao.getSession(sessionId)
        if (session != null && session.title == "新施工单" && role == "user") {
            val title = content.replace("\n", " ").trim().take(18)
            if (title.isNotBlank()) dao.renameSession(sessionId, title, now)
        }
        message
    }

    suspend fun getMessages(sessionId: String): List<WorkshopMessageEntity> = withContext(Dispatchers.IO) {
        dao.getMessages(sessionId)
    }

    // ===== 文件区 =====

    suspend fun listFiles(sessionId: String): List<File> = withContext(Dispatchers.IO) {
        val dir = sessionDir(sessionId)
        if (!dir.exists()) return@withContext emptyList()
        dir.walkTopDown()
            .filter { it.isFile }
            .sortedBy { it.relativeTo(dir).path.lowercase() }
            .toList()
    }

    fun fileCount(sessionId: String): Int {
        val dir = sessionDir(sessionId)
        return if (dir.exists()) dir.walkTopDown().count { it.isFile } else 0
    }

    /** 相册图片 / 任意附件：复制进本单的 attachments/ 目录，重名自动加序号 */
    suspend fun copyAttachments(
        sessionId: String,
        resolver: ContentResolver,
        uris: List<Uri>,
    ): List<File> = withContext(Dispatchers.IO) {
        val dir = File(sessionDir(sessionId), "attachments")
        if (!dir.exists()) dir.mkdirs()
        uris.mapNotNull { uri ->
            runCatching {
                val name = queryDisplayName(resolver, uri)?.safeFileName()
                    ?: "附件-${System.currentTimeMillis()}"
                var target = File(dir, name)
                var index = 1
                while (target.exists()) {
                    val base = target.nameWithoutExtension
                    target = File(dir, "${base}_$index.${target.extension}")
                    index++
                }
                val input = resolver.openInputStream(uri) ?: error("打不开 $name")
                input.use { source ->
                    target.outputStream().use { sink -> source.copyTo(sink) }
                }
                target
            }.onFailure { Log.w(TAG, "copy attachment failed: $uri", it) }.getOrNull()
        }
    }

    private fun queryDisplayName(resolver: ContentResolver, uri: Uri): String? = runCatching {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    }.getOrNull()

    private fun String.safeFileName(): String =
        replace(Regex("[/\\\\:*?\"<>|]"), "_").take(60).ifBlank { "附件" }

    /**
     * 把模型回复里带路径的代码块写进文件区，返回写出的文件数。
     * 一个路径都没解析到时，整段回复另存为一份 md，避免成品丢掉。
     */
    suspend fun saveArtifacts(sessionId: String, markdown: String): Int = withContext(Dispatchers.IO) {
        val dir = sessionDir(sessionId)
        if (!dir.exists()) dir.mkdirs()
        val artifacts = WorkshopBlueprint.extractArtifacts(markdown)
        if (artifacts.isEmpty()) {
            val name = "回复-${SimpleDateFormat("MMdd-HHmm", Locale.getDefault()).format(Date())}.md"
            writeSafe(dir, name, markdown)
            return@withContext 1
        }
        var count = 0
        artifacts.forEach { artifact ->
            runCatching {
                writeSafe(dir, artifact.path, artifact.content)
                count++
            }.onFailure { Log.w(TAG, "write ${artifact.path} failed", it) }
        }
        if (count > 0) count else 0
    }

    private fun writeSafe(dir: File, relativePath: String, content: String) {
        val target = File(dir, relativePath)
        val canonicalDir = dir.canonicalPath
        val canonicalTarget = target.canonicalPath
        if (!canonicalTarget.startsWith(canonicalDir)) return
        target.parentFile?.mkdirs()
        target.writeText(content)
    }

    /** 导入玩具箱：复制到 /storage/emulated/0/rikanox/ 根目录，重名自动加序号 */
    suspend fun importToToybox(file: File): File? = withContext(Dispatchers.IO) {
        runCatching {
            val root = File(TOYBOX_ROOT)
            if (!root.exists()) root.mkdirs()
            var target = File(root, file.name)
            var index = 1
            while (target.exists()) {
                val base = file.nameWithoutExtension
                target = File(root, "${base}_$index.${file.extension}")
                index++
            }
            file.copyTo(target, overwrite = false)
            target
        }.getOrNull()
    }

    suspend fun deleteFile(file: File): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val ok = !file.exists() || file.delete()
            file.parentFile?.let { parent ->
                // 顺手清掉写空的子目录
                if (parent != sessionDir(parent.name) && parent.isDirectory && parent.listFiles().isNullOrEmpty()) {
                    parent.delete()
                }
            }
            ok
        }.getOrDefault(false)
    }

    suspend fun cleanupEmptySessions(): Int = withContext(Dispatchers.IO) {
        var removed = 0
        dao.getEmptySessions().forEach { session ->
            dao.deleteSession(session.id)
            sessionDir(session.id).deleteRecursively()
            removed++
        }
        removed
    }

    suspend fun cleanupEmptyDirs(): Int = withContext(Dispatchers.IO) {
        val root = File(WORKSHOP_ROOT)
        if (!root.exists()) return@withContext 0
        var removed = 0
        root.listFiles()?.forEach { dir ->
            if (dir.isDirectory && dir.listFiles().isNullOrEmpty()) {
                if (dir.delete()) removed++
            }
        }
        removed
    }

    fun workshopSize(): Long {
        val root = File(WORKSHOP_ROOT)
        if (!root.exists()) return 0L
        return root.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    fun toyboxRoot(): File = File(TOYBOX_ROOT)
}
