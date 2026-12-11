/*
 * Emyth
 * 衍生自 RikkaHub (https://github.com/rikkahub/rikkahub)，原作者 RE
 * 本项目基于 GNU AGPL v3 开源，详见根目录 LICENSE 文件
 */

package dev.emyth.app.ui.theme

import kotlinx.serialization.Serializable
import java.util.UUID

/**
 * 全局主题包：一套配置同时影响聊天、侧栏、气泡、思维链、输入、语音、工具栏、设置页。
 *
 * extends 指向某个 PresetTheme.id 或自定义主题 id 作为底色；若为 null，则从当前 DisplaySetting / themeId 派生底色。
 * tokens 是语义色覆盖；appearance 是样式子集（圆角、透明度、抽屉等），以后可扩展。
 *
 * 注意：ThemePack **不替代** DisplaySetting 里已有的 userBubbleColor / inputFieldColor 等字段。
 * 取色链顺序是：ThemeTokens 命中 → 回落 DisplaySetting → 回落 MaterialTheme / 硬编码原值。
 */
@Serializable
data class ThemePack(
    val version: Int = 1,
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val author: String = "",
    val extends: String? = null,
    val primary: Long? = null,
    val secondary: Long? = null,
    val tertiary: Long? = null,
    /**
     * 可选：主题包自带聊天壁纸（content:// / file:// / http(s):// 均可）。
     * 与壁纸共存规则：助手自己设了壁纸时以助手为准，助手没设才用包里的这张；
     * 因此在设置页“换壁纸”不会被主题包挡住，清掉自定义壁纸后自动回到这张。
     */
    val backgroundImage: String? = null,
    /** 可选：主题包自带壁纸的透明度 0..1；null 表示按 1f 处理 */
    val backgroundImageOpacity: Float? = null,
    /**
     * 可选：装饰层 id（当前内置 "coquette"：AI 署名蝴蝶结、抽屉贝壳花边、珍珠进度点）。
     * 不写或写未知 id 时整套装饰不渲染，对没有装饰的主题包零影响；
     * 以后的主题包在这里留自己的 id，再到 ThemeDecoration 里登记即可。
     */
    val decoration: String? = null,
    val tokens: ThemeTokens = ThemeTokens(),
    val appearance: ThemeAppearance = ThemeAppearance(),
    val isBuiltin: Boolean = false,
) {
    /** 应用级唯一 ID，分享码里不用这个，本地存储和选择用 */
    fun shortId(): String = id.take(8)
}

/**
 * 主题包的非颜色字段子集：只挑那些「全局主题包」能合理覆盖的样式项。
 * 比 DisplaySetting 原字段少很多——避免引入一堆不可控的全局样式。
 */
@Serializable
data class ThemeAppearance(
    val bubbleCornerRadiusDp: Float? = null,
    val drawerItemAlpha: Float? = null,
    val chatBubbleTransparency: Float? = null,
    val thinkingChainTransparency: Float? = null,
    val chatFontFamily: String? = null,
)
