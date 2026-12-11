/*
 * Emyth
 * 衍生自 RikkaHub (https://github.com/rikkahub/rikkahub)，原作者 RE
 * 本项目基于 GNU AGPL v3 开源，详见根目录 LICENSE 文件
 */

package dev.emyth.app.data.ai.tools.local

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.content.ContextCompat
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import me.rerere.ai.core.InputSchema
import me.rerere.ai.core.Tool
import me.rerere.ai.ui.UIMessagePart
import dev.emyth.app.data.files.FilesManager
import org.koin.java.KoinJavaComponent.getKoin
import java.io.File

/*
 * 手机公共存储 (/storage/emulated/0) 的读写工具.
 *
 * 与工作区工具 (workspace_*) 的区别: 工作区被限制在应用自己的 Rootfs 内,
 * 而这里访问的是用户自己的相册/下载/文档等真实文件, 因此需要 MANAGE_EXTERNAL_STORAGE
 * (助手本地工具页有授权引导). 所有路径都会被规范化, 并校验必须落在公共存储根目录之下,
 * 防止越界访问应用私有目录或其他分区.
 */

private const val MAX_LIST_ENTRIES = 400
private const val MAX_READ_BYTES = 512 * 1024L
private const val MAX_TEXT_CHARS = 120_000

private val LOCAL_IMAGE_EXTENSIONS = setOf("png", "jpg", "jpeg", "gif", "webp", "bmp")

/** 公共存储根目录, 一般是 /storage/emulated/0. */
private fun localFilesRoot(): File = Environment.getExternalStorageDirectory()

/** 是否已获得"所有文件访问权限"(API 30+) 或旧的外部存储权限(API 29-). */
fun hasLocalFilesAccess(context: Context): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        Environment.isExternalStorageManager()
    } else {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_EXTERNAL_STORAGE
        ) == PackageManager.PERMISSION_GRANTED
    }

/** 跳到系统的"所有文件访问权限"授权页. */
fun openLocalFilesAccessSettings(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val direct = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(direct) }.onFailure {
            val fallback = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(fallback) }
        }
    } else {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }
}

private fun File.isImage(): Boolean = extension.lowercase() in LOCAL_IMAGE_EXTENSIONS

private fun resolveLocalPath(input: String?): File {
    val root = localFilesRoot().canonicalFile
    val rootPath = root.absolutePath
    val raw = input?.trim().orEmpty()
    val candidate = when {
        raw.isEmpty() || raw == "/" -> root
        raw == "/sdcard" || raw == "/storage/emulated/0" -> root
        raw.startsWith("/sdcard/") -> File(root, raw.removePrefix("/sdcard/"))
        raw.startsWith("/") -> File(raw)
        else -> File(root, raw)
    }
    val canonical = candidate.canonicalFile
    val inside = canonical.absolutePath == rootPath ||
        canonical.absolutePath.startsWith("$rootPath/")
    require(inside) { "路径必须位于 $rootPath 之下: ${canonical.absolutePath}" }
    return canonical
}

private fun failJson(error: String, path: String? = null, extra: String? = null): String =
    buildJsonObject {
        put("success", false)
        put("error", error)
        if (path != null) put("path", path)
        if (extra != null) put("detail", extra)
    }.toString()

private fun deniedJson(): String = buildJsonObject {
    put("success", false)
    put("error", "storage_permission_denied")
    put("recovery", "请在 助手 → 本地工具 → 本地文件访问 中点击「去授权」，授予「所有文件访问权限」后重试")
}.toString()

/** 解析路径, 失败时返回错误 JSON. */
private fun <T> resolveOrError(input: String?, onFailure: (String) -> T, onOk: (File) -> T): T {
    val resolved = runCatching { resolveLocalPath(input) }
    return resolved.fold(
        onSuccess = onOk,
        onFailure = { e -> onFailure(e.message ?: "invalid_path") }
    )
}

/** 参数路径字段. */
private fun JsonElement.pathParam(): String? = jsonObject["path"]?.jsonPrimitive?.contentOrNull

private fun JsonElement.boolParam(key: String): Boolean? =
    jsonObject[key]?.jsonPrimitive?.contentOrNull?.toBooleanStrictOrNull()

private fun JsonElement.stringParam(key: String): String? =
    jsonObject[key]?.jsonPrimitive?.contentOrNull

private fun listLocalFiles(input: JsonElement, recursive: Boolean): String =
    resolveOrError(input.pathParam(), onFailure = { failJson(it) }) { dir ->
        when {
            !dir.exists() || !dir.isDirectory -> failJson("not_a_directory", dir.absolutePath)
            else -> {
                val collected = mutableListOf<File>()
                var truncated = false
                val queue = ArrayDeque<File>()
                queue.add(dir)
                while (queue.isNotEmpty() && !truncated) {
                    val children = queue.removeFirst().listFiles()?.toList().orEmpty()
                    children
                        .sortedWith(compareByDescending<File> { it.isDirectory }.thenBy { it.name.lowercase() })
                        .forEach { child ->
                            if (collected.size < MAX_LIST_ENTRIES) {
                                collected += child
                                if (recursive && child.isDirectory) {
                                    queue.add(child)
                                }
                            } else {
                                truncated = true
                            }
                        }
                }
                buildJsonObject {
                    put("success", true)
                    put("path", dir.absolutePath)
                    put("count", collected.size)
                    if (truncated) put("truncated", true)
                    put("entries", buildJsonArray {
                        collected.forEach { file ->
                            add(buildJsonObject {
                                put("name", file.name)
                                put("path", file.absolutePath)
                                put("isDirectory", file.isDirectory)
                                put("sizeBytes", if (file.isFile) file.length() else 0L)
                                put("updatedAt", file.lastModified())
                            })
                        }
                    })
                }.toString()
            }
        }
    }

/** 读取结果: 图片返回 null 文本 + Image part, 其余走 JSON. */
private fun readLocalFile(input: JsonElement): Pair<String?, UIMessagePart?> =
    resolveOrError(input.pathParam(), onFailure = { failJson(it) to null }) { file ->
        when {
            !file.exists() -> failJson("file_not_found", file.absolutePath) to null
            file.isDirectory -> failJson("is_a_directory", file.absolutePath) to null
            file.isImage() -> {
                val bytes = runCatching { file.readBytes() }.getOrNull()
                val uri = bytes?.let {
                    getKoin().get<FilesManager>()
                        .createChatFilesByByteArrays(listOf(it))
                        .firstOrNull()
                }
                if (uri == null) {
                    failJson("read_failed", file.absolutePath) to null
                } else {
                    val meta = buildJsonObject {
                        put("success", true)
                        put("path", file.absolutePath)
                        put("sizeBytes", file.length())
                    }.toString()
                    meta to UIMessagePart.Image(url = uri.toString())
                }
            }
            file.length() > MAX_READ_BYTES -> {
                val tooLarge = buildJsonObject {
                    put("success", false)
                    put("error", "file_too_large")
                    put("path", file.absolutePath)
                    put("sizeBytes", file.length())
                    put("maxBytes", MAX_READ_BYTES)
                }.toString()
                tooLarge to null
            }
            else -> {
                val text = runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
                if (text == null) {
                    failJson("read_failed", file.absolutePath) to null
                } else {
                    val clipped = if (text.length > MAX_TEXT_CHARS) text.substring(0, MAX_TEXT_CHARS) else text
                    buildJsonObject {
                        put("success", true)
                        put("path", file.absolutePath)
                        put("sizeBytes", file.length())
                        if (clipped.length < text.length) put("truncated", true)
                        put("text", clipped)
                    }.toString() to null
                }
            }
        }
    }

private fun writeLocalFile(input: JsonElement): String {
    val text = input.stringParam("text")
        ?: return failJson("text is required")
    val overwrite = input.boolParam("overwrite") ?: true
    return resolveOrError(input.pathParam(), onFailure = { failJson(it) }) { file ->
        when {
            file.exists() && file.isDirectory -> failJson("is_a_directory", file.absolutePath)
            file.exists() && !overwrite -> failJson("file_already_exists", file.absolutePath)
            else -> runCatching {
                file.parentFile?.mkdirs()
                file.writeText(text, Charsets.UTF_8)
            }.fold(
                onSuccess = {
                    buildJsonObject {
                        put("success", true)
                        put("path", file.absolutePath)
                        put("sizeBytes", file.length())
                        put("updatedAt", file.lastModified())
                    }.toString()
                },
                onFailure = { e -> failJson(e.message ?: "write_failed", file.absolutePath) }
            )
        }
    }
}

fun listLocalFilesTool(context: Context): Tool = Tool(
    name = "list_local_files",
    description = """
        List real files on the phone's shared storage (/storage/emulated/0: DCIM, Download,
        Documents, Pictures, Music, rikanox ...), directories first. Requires "All files access"
        (MANAGE_EXTERNAL_STORAGE); when missing, the result carries error=storage_permission_denied
        plus a recovery hint to show the user. Pass recursive=true to walk subdirectories
        (capped at $MAX_LIST_ENTRIES entries).
    """.trimIndent().replace("\n", " "),
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("path", buildJsonObject {
                    put("type", "string")
                    put("description", "Directory path. Absolute such as /storage/emulated/0/Download or /sdcard/DCIM, or relative to the storage root. Defaults to the storage root.")
                })
                put("recursive", buildJsonObject {
                    put("type", "boolean")
                    put("description", "Whether to walk subdirectories. Defaults to false.")
                })
            }
        )
    },
    needsApproval = false,
    execute = { input ->
        val text = if (hasLocalFilesAccess(context)) {
            listLocalFiles(input, input.boolParam("recursive") ?: false)
        } else {
            deniedJson()
        }
        listOf(UIMessagePart.Text(text))
    }
)

fun readLocalFileTool(context: Context): Tool = Tool(
    name = "read_local_file",
    description = """
        Read a file from the phone's shared storage (/storage/emulated/0). Text files come back
        as text (capped at $MAX_TEXT_CHARS chars, max $MAX_READ_BYTES bytes); images (png, jpg,
        jpeg, gif, webp, bmp) come back as a vision attachment you can actually see. Requires
        "All files access"; when missing the result carries error=storage_permission_denied.
    """.trimIndent().replace("\n", " "),
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("path", buildJsonObject {
                    put("type", "string")
                    put("description", "Absolute file path such as /storage/emulated/0/Download/note.txt, or relative to the storage root.")
                })
            },
            required = listOf("path")
        )
    },
    needsApproval = false,
    execute = { input ->
        if (!hasLocalFilesAccess(context)) {
            listOf(UIMessagePart.Text(deniedJson()))
        } else {
            val (meta, image) = readLocalFile(input)
            if (image == null) {
                listOf(UIMessagePart.Text(meta.orEmpty()))
            } else {
                listOf(image, UIMessagePart.Text(meta.orEmpty()))
            }
        }
    }
)

fun writeLocalFileTool(context: Context): Tool = Tool(
    name = "write_local_file",
    description = """
        Write a UTF-8 text file to the phone's shared storage (/storage/emulated/0), creating
        parent directories as needed. overwrite=false makes it fail when the file already exists
        (defaults to true). Requires "All files access"; when missing the result carries
        error=storage_permission_denied.
    """.trimIndent().replace("\n", " "),
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("path", buildJsonObject {
                    put("type", "string")
                    put("description", "Absolute target path such as /storage/emulated/0/rikanox/notes/ai.txt, or relative to the storage root.")
                })
                put("text", buildJsonObject {
                    put("type", "string")
                    put("description", "UTF-8 text content to write")
                })
                put("overwrite", buildJsonObject {
                    put("type", "boolean")
                    put("description", "Whether to overwrite an existing file. Defaults to true.")
                })
            },
            required = listOf("path", "text")
        )
    },
    needsApproval = true,
    execute = { input ->
        val text = if (hasLocalFilesAccess(context)) {
            writeLocalFile(input)
        } else {
            deniedJson()
        }
        listOf(UIMessagePart.Text(text))
    }
)
