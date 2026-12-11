/*
 * Emyth
 * 衍生自 RikkaHub (https://github.com/rikkahub/rikkahub)，原作者 RE
 * 本项目基于 GNU AGPL v3 开源，详见根目录 LICENSE 文件
 */

package dev.emyth.app.data.ai.tools

import dev.emyth.app.data.db.entity.MemoryEntryEntity
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import me.rerere.ai.core.InputSchema
import me.rerere.ai.core.Tool
import me.rerere.ai.ui.UIMessagePart

/**
 * 本地记忆库工具（memory_entries）。
 *
 * 和 memory_tool 的区别：这里操作的是带四轴标签、可软删、会被磁铁召回的记忆条目，
 * 编辑后会重新打标，所以下次对话注入的就是新内容。
 */
fun buildMemoryBankTools(
    json: Json,
    onCreate: suspend (String) -> MemoryEntryEntity?,
    onEdit: suspend (Int, String) -> Boolean,
    onDelete: suspend (Int) -> Unit,
    onList: suspend (String) -> List<MemoryEntryEntity>,
): List<Tool> = listOf(
    Tool(
        name = "memory_bank_tool",
        description = """
            本地记忆库（带标签、可检索）。action 取值：create / edit / delete / list。
            - create：content 为新记忆正文，返回新条目的 id 和摘要
            - edit：id + content，改写正文并重新打标
            - delete：id，软删，召回不再命中
            - list：query 为检索词（可空表示最近记忆），返回最多 8 条
            记忆条目会被自动打上 keyword / topic / emotion / person 四轴标签，
            下次对话按相关度和时间衰减召回，不需要在回复里复述内容。
            示例：
            {"action":"create","content":"用户在做 Emyth 的玩具箱工作间，代码放在 rikanox/workshop 下。"}
            {"action":"edit","id":12,"content":"用户把工作间目录改成了 rikanox/ws。"}
            {"action":"delete","id":7}
            {"action":"list","query":"工作间"}
        """.trimIndent(),
        parameters = {
            InputSchema.Obj(
                properties = buildJsonObject {
                    put("action", buildJsonObject {
                        put("type", "string")
                        put(
                            "enum",
                            buildJsonArray {
                                add("create")
                                add("edit")
                                add("delete")
                                add("list")
                            }
                        )
                        put("description", "create / edit / delete / list")
                    })
                    put("id", buildJsonObject {
                        put("type", "integer")
                        put("description", "记忆条目 id，edit / delete 必填")
                    })
                    put("content", buildJsonObject {
                        put("type", "string")
                        put("description", "记忆正文，create / edit 必填")
                    })
                    put("query", buildJsonObject {
                        put("type", "string")
                        put("description", "list 的检索词，可空")
                    })
                },
                required = listOf("action")
            )
        },
        execute = {
            val params = it.jsonObject
            val action = params["action"]?.jsonPrimitive?.contentOrNull ?: error("action is required")
            val payload = when (action) {
                "create" -> {
                    val content = params["content"]?.jsonPrimitive?.contentOrNull
                        ?: error("content is required")
                    val entry = onCreate(content) ?: error("failed to create memory")
                    buildJsonObject {
                        put("success", true)
                        put("id", entry.id)
                        put("summary", entry.summary)
                    }
                }

                "edit" -> {
                    val id = params["id"]?.jsonPrimitive?.intOrNull ?: error("id is required")
                    val content = params["content"]?.jsonPrimitive?.contentOrNull
                        ?: error("content is required")
                    val ok = onEdit(id, content)
                    buildJsonObject {
                        put("success", ok)
                        put("id", id)
                    }
                }

                "delete" -> {
                    val id = params["id"]?.jsonPrimitive?.intOrNull ?: error("id is required")
                    onDelete(id)
                    buildJsonObject {
                        put("success", true)
                        put("id", id)
                    }
                }

                "list" -> {
                    val query = params["query"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val entries = onList(query)
                    buildJsonArray {
                        entries.forEach { entry ->
                            add(buildJsonObject {
                                put("id", entry.id)
                                put("summary", entry.summary.ifBlank { entry.detail.take(40) })
                                put("detail", entry.detail)
                                put("created_at", entry.createdAt)
                            })
                        }
                    }
                }

                else -> error("unknown action: $action, must be one of [create, edit, delete, list]")
            }
            listOf(UIMessagePart.Text(payload.toString()))
        }
    )
)
