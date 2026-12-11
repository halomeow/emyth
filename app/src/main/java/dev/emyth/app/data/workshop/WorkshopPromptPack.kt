/*
 * Emyth
 * 衍生自 RikkaHub (https://github.com/rikkahub/rikkahub)，原作者 RE
 * 本项目基于 GNU AGPL v3 开源，详见根目录 LICENSE 文件
 */

package dev.emyth.app.data.workshop

import kotlinx.serialization.Serializable

/**
 * 施工话术包：一句话标题 + 一整段可以直接塞进输入框的施工指令。
 * builtin 的内置包不允许删除，用户自己加的包可以随便删。
 */
@Serializable
data class WorkshopPromptPack(
    val id: String = "",
    val title: String = "",
    val content: String = "",
    val builtin: Boolean = false,
) {
    companion object {

        const val ID_APP = "builtin_app"
        const val ID_PLUGIN = "builtin_plugin"
        const val ID_THEME = "builtin_theme"

        /** 用户第一次进工作间时预置的三份话术 */
        val BUILTIN: List<WorkshopPromptPack> = listOf(
            WorkshopPromptPack(
                id = ID_APP,
                title = "做一个 App",
                content = APP_PROMPT,
                builtin = true,
            ),
            WorkshopPromptPack(
                id = ID_PLUGIN,
                title = "做一个插件",
                content = WorkshopBlueprint.TEXT,
                builtin = true,
            ),
            WorkshopPromptPack(
                id = ID_THEME,
                title = "全局主题包施工",
                content = THEME_PROMPT,
                builtin = true,
            ),
        )

        private const val APP_PROMPT = """你是 Emyth 玩具箱的施工员。这次要做的是一个完整的 App（不是一次性小工具）：有自己的多页结构、状态流转和本地数据，做完能直接放进玩具箱运行。请按下面的格式交付。

【交付格式】
1. 每个文件用一个代码块给出，代码块的语言标记后必须跟相对路径，例如：
   ```html:index.html
   <!doctype html>...
   ```
2. 必须包含 manifest.json，字段固定：
   {"name":"名称","version":"1.0.0","entry":"index.html","icon":"icon.svg","description":"一句话说明","type":"plugin"}
3. 允许的文件：index.html、app.js、style.css、manifest.json、icon.svg、assets/ 下的资源
4. 文件不超过 8 个；页面超过两个时，路由自己用 hash 实现，不要引入路由库

【产品要求】
- 先说清楚三件事：给谁用、解决什么问题、一次典型使用走哪几步；再动手写代码
- 至少两个视图（列表 + 详情，或首页 + 编辑），视图之间可以来回切换
- 数据要落在 localStorage，键名以 emyth.workshop. 开头；刷新后不能丢
- 空态、加载态、错误态都要有；删除这类破坏性操作要二次确认
- 首次进入要给一条示例数据，别让界面空着

【运行环境】
- 无构建步骤：不出现 npm / webpack / vite，不引用 node_modules
- 可以 CDN 引库，但核心界面断网也要能打开
- 不调用需要密钥的接口；要联网数据就用公开只读接口，并准备示例数据兜底
- 只适配手机窄屏（375~430dp）：触控目标不小于 44px，留出安全区，不出现横向滚动
- 深色模式跟随系统（prefers-color-scheme），配色克制：圆角 16~24，低饱和背景
- 列表超过 50 条要分页或虚拟滚动，不要一次渲染到底

【回复顺序】
1. 3~6 行说明这次做什么、怎么用
2. 文件清单
3. 逐个给出完整代码，不要省略号，不要 TODO
4. 最后一行提示：文件区可一键导入玩具箱

不要寒暄，不要输出与文件无关的内容。"""

        private const val THEME_PROMPT = """你是 Emyth（Android 原生 Kotlin + Compose，包名 dev.emyth.app，衍生自 RikkaHub，AGPL v3）的施工方。
任务：实现「全局主题包 ThemePack」，一套配置同时改变聊天、侧栏、气泡、思维链、输入框、语音通话、工具栏、设置页的观感。

硬约束：
1. 只改 Kotlin / 资源源码，真改代码；不执行 git 提交/推送，不编译打包。
2. 不要碰「主题预览」相关代码路径（PresetThemeButton / 主题色点预览）。
3. 默认必须零变化：未选主题包时，全 App 观感与改动前完全一致。
4. 保留现有 7 个预设主题、用户自定义主题、pearltide 的半透明专属分支（Theme.kt:114）逻辑。

已核对的现状：
- 入口 ui/theme/Theme.kt:53 RikkahubTheme → MaterialExpressiveTheme；CompositionLocal 已有 LocalDarkMode / LocalMaterialMode / LocalExtendColors。
- 预设 ui/theme/PresetTheme.kt:19（data class，PresetThemes 7 个）；自定义 ui/theme/CustomTheme.kt（三色 → HCT）。
- 样式字段全在 data/datastore/PreferencesStore.kt:716 DisplaySetting（userBubbleColor/assistantBubbleColor/thinkingBubbleColor/quoteColor/chatBackgroundColor/inputFieldColor/bubbleCornerRadius/chatBubbleTransparency/thinkingChainTransparency/materialMode/drawerBackgroundPath/drawerItemAlpha/fontSizeRatio/chatFontFamily…）。
- 已有分享通道 data/themeshare/ThemeShareData.kt + ThemeShareCodec + ThemeShareRepository.export/import，UI 在 ui/components/themeshare/ThemeShareSection.kt。

第 1 步 新建语义色层 ui/theme/ThemeTokens.kt
- @Serializable data class ThemeTokens，字段全部 Long?（ARGB，null = 回落）：
  chat.userBubble / chat.assistantBubble / chat.thinkingBubble / chat.thinkingText / chat.quote / chat.background / chat.text
  input.container / input.containerFocused / input.actionIcon / input.sendButton
  topbar.container / topbar.title / topbar.icon
  drawer.container / drawer.item / drawer.itemSelected / drawer.text
  voice.idle / voice.listening / voice.processing / voice.speaking / voice.background / voice.error
  code.keyword / code.string / code.number / code.comment / code.function（默认值照抄 ui/theme/CodeColor.kt 现有色）
- object DefaultThemeTokens = 全 null 实例。
- val LocalThemeTokens = compositionLocalOf { DefaultThemeTokens }。
- Theme.kt 的 CompositionLocalProvider 增加 LocalThemeTokens provides resolvedTokens；resolvedTokens 由 settings.themePackId 查包得到，查不到就用 DefaultThemeTokens。

第 2 步 替换取色入口（每处统一写成 tokens.x ?: 原表达式）
- ui/components/message/ChatMessage.kt: chatTextColor L272、用户气泡 L555/577、AI 气泡 L607/640
- ui/components/ui/ChainOfThought.kt: L79 / L93-95（thinkingBubbleColor ?: cardColors 这条链保留在后备）
- ui/components/ai/ChatInput.kt: L517 inputFieldColor、L846 quoteColor、L810/832/924 的 surfaceContainerHigh
- ui/pages/chat/ChatDrawer.kt: L185 背景图、L762/L792/L827 的 drawerItemAlpha 与容器色
- ui/pages/voice/VoiceCallPage.kt L83-99 五个硬编码色 + Error #E5484D → tokens.voice.*；VoiceOrb.kt / CallingPage.kt / IncomingCallPage.kt 同步替换
- 工具栏：ui/theme/Color.kt:181 CustomColors.topBarColors 改为读 tokens.topbar.*，null 时回落原值；ui/pages/toybox/ToyboxPage.kt L196/240 的 ElevatedCard 换成 CustomColors.cardColors
- 代码高亮：CodeColor.kt 的 30 个色抽成默认值，运行时按 tokens.code.* 覆盖

第 3 步 主题包数据结构 ui/theme/ThemePack.kt
@Serializable data class ThemePack(
  version: Int = 1, id: String = 随机 UUID, name: String, author: String = "",
  extends: String? = null,           // 继承某个 PresetTheme id 作为底色
  primary: Long? = null, secondary: Long? = null, tertiary: Long? = null,
  tokens: ThemeTokens = ThemeTokens(),
  appearance: ThemeAppearance = ThemeAppearance()   // 只挑样式相关子集：圆角/透明度/字体/抽屉透明度/模糊开关/背景图路径
)
- PreferencesStore 新增 THEME_PACKS(List<ThemePack>) 与 THEME_PACK_ID(String?)；Settings 加 themePacks / themePackId 两个字段。不要改动原有 themeId / customThemes。

第 4 步 分享码升级 v2
- ThemeShareData 增加 pack: ThemePack? = null，version 默认 2；import 时 pack != null 优先走包逻辑，否则走旧的 v1 字段映射（兼容老分享码）。
- ThemeShareRepository.export 把当前有效 tokens + appearance 打包成匿名 pack 塞进去。

第 5 步 内置包
- 新建 app/src/main/assets/themes/，放一个 default.json（全字段留空，当模板）。
- 新增 ThemePackRepository（Koin single）：读取 assets/themes/*.json，按 id 去重注入 settings.themePacks（内置包打 isBuiltin 标记）。

第 6 步 入口
- setting/SettingDisplayThemePage.kt 预设主题列表「下方」加「主题包」分组：色点 + 名称，点击设 themePackId，长按删除（内置不可删）。不新增独立页面，不改现有预设列表布局。

验收：
1. themePackId 为空 → 全 App 观感与改动前逐像素一致。
2. 选一个包（primary 改紫、气泡改橙、voice.idle 改青）→ 聊天/侧栏/思维链/输入框/语音/工具栏同时变色，重启后保留。
3. 导出分享码 → 导入 → 观感一致；旧 v1 分享码仍能导入。
4. 无 git 提交、无编译。

输出：按文件列改动点（文件 + 函数 + 改了什么 + 为什么），不要贴整文件。"""
    }
}
