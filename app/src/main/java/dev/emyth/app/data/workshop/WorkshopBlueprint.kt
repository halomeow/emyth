/*
 * Emyth
 * 衍生自 RikkaHub (https://github.com/rikkahub/rikkahub)，原作者 RE
 * 本项目基于 GNU AGPL v3 开源，详见根目录 LICENSE 文件
 */

package dev.emyth.app.data.workshop

/**
 * 工作间的「预生成词」。
 *
 * 每次施工都会把它放在对话最前面，让模型知道自己不是在写网页 Demo，
 * 而是在给 Emyth 玩具箱做可直接落地的小应用 / 插件，并且按固定格式交付，
 * 这样回复里的文件块能被自动解析进文件区。
 */
object WorkshopBlueprint {

    const val TEXT: String = """你是 Emyth 玩具箱的施工员。这次的产物不是网页 Demo，而是能直接放进玩具箱运行的小应用或插件，请按下面的格式交付。

【交付格式】
1. 每个文件用一个代码块给出，代码块的语言标记后必须跟相对路径，例如：
   ```html:index.html
   <!doctype html>...
   ```
2. 必须包含 manifest.json，字段固定：
   {"name":"名称","version":"1.0.0","entry":"index.html","icon":"icon.svg","description":"一句话说明","type":"plugin"}
3. 允许的文件：index.html、app.js、style.css、manifest.json、icon.svg、assets/ 下的资源
4. 能单文件就单文件；确实要拆分时不超过 8 个文件

【运行环境】
- 无构建步骤：不出现 npm / webpack / vite，不引用 node_modules
- 可以 CDN 引库，但核心界面断网也要能打开
- 不调用需要密钥的接口；要联网数据就用公开只读接口，并准备示例数据兜底
- 只适配手机窄屏（375~430dp）：触控目标不小于 44px，留出安全区，不出现横向滚动
- 深色模式跟随系统（prefers-color-scheme），配色克制：圆角 16~24，低饱和背景
- 本地持久化用 localStorage，键名以 emyth.workshop. 开头

【交互】
- 首屏就是可用状态，不放"点击开始"的空壳
- 出错给可读提示，不要用 alert
- 输入框和按钮要有禁用、加载状态

【回复顺序】
1. 3~6 行说明这次做什么、怎么用
2. 文件清单
3. 逐个给出完整代码，不要省略号，不要 TODO
4. 最后一行提示：文件区可一键导入玩具箱

不要寒暄，不要输出与文件无关的内容。"""

    data class Artifact(
        val path: String,
        val content: String,
    )

    private val FENCE = Regex("^```(.*)$")

    /**
     * 从模型回复里提取带路径的代码块。
     * 只认 ```lang:path 这种写法，普通代码块（示例片段）直接跳过，避免文件区塞满垃圾。
     */
    fun extractArtifacts(markdown: String): List<Artifact> {
        val artifacts = mutableListOf<Artifact>()
        var info: String? = null
        val buffer = StringBuilder()
        markdown.lineSequence().forEach { line ->
            val fence = FENCE.find(line.trim())
            if (fence != null) {
                if (info == null) {
                    info = fence.groupValues[1].trim()
                    buffer.clear()
                } else {
                    val current = info
                    val path = sanitizePath(current?.substringAfter(':', "") ?: "")
                    if (path.isNotBlank() && buffer.isNotBlank()) {
                        artifacts += Artifact(path, buffer.toString().trimEnd())
                    }
                    info = null
                    buffer.clear()
                }
            } else if (info != null) {
                buffer.appendLine(line)
            }
        }
        return artifacts
    }

    fun sanitizePath(raw: String): String {
        val cleaned = raw.trim()
            .replace('\\', '/')
            .removePrefix("/")
            .split('/')
            .filter { it.isNotBlank() && it != "." && it != ".." }
            .joinToString("/")
            .replace(Regex("[^A-Za-z0-9._\\-\\u4e00-\\u9fa5/]"), "_")
        return cleaned.take(120)
    }
}
