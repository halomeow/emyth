/*
 * Emyth
 * 衍生自 RikkaHub (https://github.com/rikkahub/rikkahub)，原作者 RE
 * 本项目基于 GNU AGPL v3 开源，详见根目录 LICENSE 文件
 */

package dev.emyth.app.ui.pages.miniapp

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import dev.emyth.app.data.datastore.Settings
import dev.emyth.app.data.datastore.SettingsStore
import dev.emyth.app.data.model.MiniApp
import java.io.File
import java.util.zip.ZipInputStream
import kotlin.uuid.Uuid

class MiniAppViewModel(
    private val settingsStore: SettingsStore
) : ViewModel() {
    val settings = settingsStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Lazily, Settings.dummy())

    fun add(miniApp: MiniApp) {
        update(settings.value.miniApps + miniApp.copy(order = settings.value.miniApps.size))
    }

    fun update(miniApp: MiniApp) {
        update(
            settings.value.miniApps.map { if (it.id == miniApp.id) miniApp else it }
        )
    }

    fun delete(id: Uuid) {
        update(settings.value.miniApps.filterNot { it.id == id })
    }

    /**
     * 导入本地 zip 小应用：解压到 files/miniapps/<id>/，找到 html 入口后落库。
     * 集市里那种打包好的静态站点直接丢进来就能跑。
     */
    fun importLocal(context: Context, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val id = Uuid.random()
                val dir = File(context.filesDir, "miniapps/$id").apply { mkdirs() }
                context.contentResolver.openInputStream(uri)?.use { input ->
                    ZipInputStream(input).use { zip ->
                        var entry = zip.nextEntry
                        while (entry != null) {
                            val entryName = entry.name.replace('\\', '/')
                            if (!entryName.startsWith("__MACOSX")) {
                                val target = File(dir, entryName)
                                val rootPath = dir.canonicalPath + File.separator
                                if (target.canonicalPath.startsWith(rootPath) ||
                                    target.canonicalPath == dir.canonicalPath
                                ) {
                                    if (entry.isDirectory) {
                                        target.mkdirs()
                                    } else {
                                        target.parentFile?.mkdirs()
                                        target.outputStream().use { fileOut -> zip.copyTo(fileOut) }
                                    }
                                }
                            }
                            zip.closeEntry()
                            entry = zip.nextEntry
                        }
                    }
                }
                val entryFile = File(dir, "index.html").takeIf { it.isFile }
                    ?: dir.walkTopDown().firstOrNull {
                        it.isFile && it.extension.lowercase() == "html"
                    }
                    ?: error("压缩包里没有 html 入口")
                val displayName = uri.lastPathSegment
                    ?.substringAfterLast('/')
                    ?.substringBeforeLast('.')
                    ?.ifBlank { null }
                    ?: "本地应用"
                add(
                    MiniApp(
                        name = displayName,
                        url = "",
                        localPath = Uri.fromFile(entryFile).toString(),
                    )
                )
            }.onFailure { error ->
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "导入失败：${error.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    fun reorder(fromIndex: Int, toIndex: Int) {
        val list = settings.value.miniApps.toMutableList()
        if (fromIndex in list.indices && toIndex in list.indices) {
            val item = list.removeAt(fromIndex)
            list.add(toIndex, item)
            update(list.mapIndexed { index, miniApp -> miniApp.copy(order = index) })
        }
    }

    private fun update(miniApps: List<MiniApp>) {
        viewModelScope.launch {
            settingsStore.update { settings ->
                settings.copy(miniApps = miniApps)
            }
        }
    }
}
