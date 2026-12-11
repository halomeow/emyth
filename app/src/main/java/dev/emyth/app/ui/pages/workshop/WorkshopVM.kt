/*
 * Emyth
 * 衍生自 RikkaHub (https://github.com/rikkahub/rikkahub)，原作者 RE
 * 本项目基于 GNU AGPL v3 开源，详见根目录 LICENSE 文件
 */

package dev.emyth.app.ui.pages.workshop

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.emyth.app.data.datastore.SettingsStore
import dev.emyth.app.data.datastore.findModelById
import dev.emyth.app.data.datastore.findProvider
import dev.emyth.app.data.datastore.getCurrentChatModel
import dev.emyth.app.data.db.entity.WorkshopMessageEntity
import dev.emyth.app.data.db.entity.WorkshopSessionEntity
import dev.emyth.app.data.repository.WorkshopRepository
import dev.emyth.app.data.workshop.WorkshopBlueprint
import dev.emyth.app.data.workshop.WorkshopPromptPack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.rerere.ai.core.MessageRole
import me.rerere.ai.core.ReasoningLevel
import me.rerere.ai.provider.ProviderManager
import me.rerere.ai.provider.TextGenerationParams
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import java.io.File
import java.util.UUID

private const val TAG = "WorkshopVM"

private val IMAGE_EXTS = setOf("png", "jpg", "jpeg", "webp", "gif", "bmp")

data class WorkshopUiState(
    val sessions: List<WorkshopSessionEntity> = emptyList(),
    val currentSessionId: String? = null,
    val messages: List<WorkshopMessageEntity> = emptyList(),
    val files: List<File> = emptyList(),
    val attachments: List<File> = emptyList(),
    val promptPacks: List<WorkshopPromptPack> = emptyList(),
    val sending: Boolean = false,
    val notice: String? = null,
    val error: String? = null,
)

/**
 * 工作间：每张施工单是一个独立对话，产出直接落文件区。
 */
class WorkshopVM(
    private val context: Application,
    private val repository: WorkshopRepository,
    private val settingsStore: SettingsStore,
    private val providerManager: ProviderManager,
) : ViewModel() {

    private val _state = MutableStateFlow(WorkshopUiState())
    val state = _state.asStateFlow()

    private var messageJob: Job? = null

    init {
        viewModelScope.launch {
            repository.sessions.collect { sessions ->
                _state.update { it.copy(sessions = sessions) }
                val current = _state.value.currentSessionId
                if (current == null || sessions.none { it.id == current }) {
                    sessions.firstOrNull()?.let { selectSession(it.id) }
                        ?: _state.update { it.copy(currentSessionId = null, messages = emptyList(), files = emptyList()) }
                }
            }
        }
        viewModelScope.launch {
            settingsStore.settingsFlow.collect { settings ->
                _state.update { it.copy(promptPacks = settings.workshopPromptPacks) }
            }
        }
    }

    fun selectSession(sessionId: String) {
        _state.update {
            it.copy(
                currentSessionId = sessionId,
                messages = emptyList(),
                files = emptyList(),
                attachments = emptyList(),
            )
        }
        messageJob?.cancel()
        messageJob = viewModelScope.launch {
            repository.messages(sessionId).collect { messages ->
                _state.update { it.copy(messages = messages) }
            }
        }
        refreshFiles()
    }

    fun newSession() {
        viewModelScope.launch {
            val session = repository.createSession()
            selectSession(session.id)
        }
    }

    fun renameSession(sessionId: String, title: String) {
        if (title.isBlank()) return
        viewModelScope.launch { repository.renameSession(sessionId, title.trim()) }
    }

    fun deleteSession(sessionId: String) {
        viewModelScope.launch {
            repository.deleteSession(sessionId)
            if (_state.value.currentSessionId == sessionId) {
                _state.update { it.copy(currentSessionId = null, messages = emptyList(), files = emptyList()) }
            }
        }
    }

    fun clearCurrentMessages() {
        val sessionId = _state.value.currentSessionId ?: return
        viewModelScope.launch {
            repository.clearMessages(sessionId)
            _state.update { it.copy(notice = "已清空这一单的对话") }
        }
    }

    fun deleteMessage(messageId: String) {
        viewModelScope.launch { repository.deleteMessage(messageId) }
    }

    fun send(text: String) {
        val sessionId = _state.value.currentSessionId ?: return
        val content = text.trim()
        val pending = _state.value.attachments
        if ((content.isBlank() && pending.isEmpty()) || _state.value.sending) return
        viewModelScope.launch {
            _state.update { it.copy(sending = true, error = null, attachments = emptyList()) }
            try {
                val stored = if (pending.isEmpty()) {
                    content
                } else {
                    buildString {
                        if (content.isNotBlank()) {
                            appendLine(content)
                            appendLine()
                        }
                        append("【附件】" + pending.joinToString("、") { it.name })
                    }
                }
                repository.addMessage(sessionId, "user", stored)
                val reply = generateReply(sessionId, stored, pending)
                repository.addMessage(sessionId, "assistant", reply)
                refreshFiles()
            } catch (e: Exception) {
                Log.e(TAG, "send failed", e)
                _state.update { it.copy(error = e.message ?: "生成失败，检查模型和服务商配置") }
            } finally {
                _state.update { it.copy(sending = false) }
            }
        }
    }

    fun stop() {
        // 简单打断：本轮协程结束时不会再落库
        messageJob?.cancel()
        _state.update { it.copy(sending = false) }
    }

    /** 相册图片 / 任意附件都先复制进本单的 attachments/，再随下一条消息一起发 */
    fun addAttachments(uris: List<Uri>) {
        val sessionId = _state.value.currentSessionId ?: return
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val copied = repository.copyAttachments(sessionId, context.contentResolver, uris)
            if (copied.isEmpty()) {
                _state.update { it.copy(error = "附件没读出来，换个文件再试") }
                return@launch
            }
            _state.update { it.copy(attachments = it.attachments + copied) }
            refreshFiles()
        }
    }

    fun removeAttachment(file: File) {
        _state.update { it.copy(attachments = it.attachments - file) }
    }

    fun addPromptPack(title: String, content: String) {
        val t = title.trim()
        val c = content.trim()
        if (t.isBlank() || c.isBlank()) return
        viewModelScope.launch {
            settingsStore.update { settings ->
                settings.copy(
                    workshopPromptPacks = settings.workshopPromptPacks + WorkshopPromptPack(
                        id = "user_${UUID.randomUUID()}",
                        title = t.take(30),
                        content = c,
                    )
                )
            }
            _state.update { it.copy(notice = "已保存话术包：$t") }
        }
    }

    fun deletePromptPack(id: String) {
        viewModelScope.launch {
            settingsStore.update { settings ->
                settings.copy(workshopPromptPacks = settings.workshopPromptPacks.filterNot { it.id == id })
            }
        }
    }

    private suspend fun generateReply(
        sessionId: String,
        input: String,
        attachments: List<File> = emptyList(),
    ): String = withContext(Dispatchers.IO) {
        val settings = settingsStore.settingsFlowRaw.first()
        val model = settings.getCurrentChatModel()
            ?: settings.findModelById(settings.chatModelId)
            ?: error("还没有可用的对话模型，先去设置里选一个")
        val provider = model.findProvider(settings.providers)
            ?: error("找不到模型对应的服务商")

        val history = repository.getMessages(sessionId)
        val transcript = history
            .filter { it.role == "user" || it.role == "assistant" }
            .joinToString("\n\n") { message ->
                val speaker = if (message.role == "user") "我" else "你"
                "$speaker：${message.content.take(1500)}"
            }
            .takeLast(6000)

        val prompt = buildString {
            appendLine(WorkshopBlueprint.TEXT)
            appendLine()
            if (transcript.isNotBlank()) {
                appendLine("【本次施工已有对话】")
                appendLine(transcript)
                appendLine()
            }
            appendLine("【本次要求】")
            append(input)
            if (attachments.isNotEmpty()) {
                appendLine()
                appendLine()
                appendLine("【本次附件】")
                attachments.forEach { file ->
                    appendLine("- ${file.name}（${file.absolutePath}）")
                }
                append("图片已作为图像附件一起发给你；其他文件我这里读不到正文，需要的话让用户把关键内容贴出来。")
            }
        }

        val parts = buildList<UIMessagePart> {
            add(UIMessagePart.Text(prompt))
            attachments
                .filter { it.extension.lowercase() in IMAGE_EXTS }
                .forEach { add(UIMessagePart.Image(url = "file://${it.absolutePath}")) }
        }

        val providerImpl = providerManager.getProviderByType(provider)
        val result = providerImpl.generateText(
            providerSetting = provider,
            messages = listOf(
                UIMessage(
                    role = MessageRole.USER,
                    parts = parts,
                )
            ),
            params = TextGenerationParams(
                model = model,
                reasoningLevel = ReasoningLevel.OFF,
                maxTokens = 8192,
            ),
        )
        result.choices.firstOrNull()?.message?.toText()?.trim().orEmpty()
            .ifBlank { error("模型返回了空内容") }
    }

    /** 把这条回复里带路径的代码块写进文件区 */
    fun saveMessageToFiles(message: WorkshopMessageEntity) {
        val sessionId = _state.value.currentSessionId ?: return
        viewModelScope.launch {
            val count = repository.saveArtifacts(sessionId, message.content)
            refreshFiles()
            _state.update { it.copy(notice = if (count > 0) "已写入 $count 个文件" else "没找到可写入的文件块") }
        }
    }

    fun refreshFiles() {
        val sessionId = _state.value.currentSessionId ?: return
        viewModelScope.launch {
            val files = repository.listFiles(sessionId)
            _state.update { it.copy(files = files) }
        }
    }

    fun importFile(file: File, onDone: (String) -> Unit = {}) {
        viewModelScope.launch {
            val target = repository.importToToybox(file)
            val message = if (target != null) "已导入玩具箱：${target.name}" else "导入失败，检查玩具箱目录权限"
            _state.update { it.copy(notice = message) }
            onDone(message)
        }
    }

    fun deleteFile(file: File) {
        viewModelScope.launch {
            val ok = repository.deleteFile(file)
            refreshFiles()
            _state.update { it.copy(notice = if (ok) "已删除 ${file.name}" else "删除失败") }
        }
    }

    fun cleanup() {
        viewModelScope.launch {
            val sessions = repository.cleanupEmptySessions()
            val dirs = repository.cleanupEmptyDirs()
            val size = repository.workshopSize() / 1024
            _state.update {
                it.copy(notice = "清理了 $sessions 张空施工单、$dirs 个空目录，当前占用 ${size}KB")
            }
        }
    }

    fun clearNotice() {
        _state.update { it.copy(notice = null) }
    }

    fun clearError() {
        _state.update { it.copy(error = null) }
    }
}
