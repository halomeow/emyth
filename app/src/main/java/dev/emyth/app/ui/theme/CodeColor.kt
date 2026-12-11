/*
 * Emyth
 * 衍生自 RikkaHub (https://github.com/rikkahub/rikkahub)，原作者 RE
 * 本项目基于 GNU AGPL v3 开源，详见根目录 LICENSE 文件
 */

package dev.emyth.app.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import me.rerere.highlight.HighlightTextColorPalette

// Atom One Dark Theme Colors
val AtomOneDarkPalette = HighlightTextColorPalette(
    keyword = Color(0xFFc678dd),    // 紫色
    string = Color(0xFF98c379),     // 绿色
    number = Color(0xFFd19a66),     // 橙色
    comment = Color(0xFF5c6370),    // 灰色
    function = Color(0xFF61afef),   // 蓝色
    operator = Color(0xFF56b6c2),   // 青色
    punctuation = Color(0xFFabb2bf), // 浅灰色
    className = Color(0xFFe5c07b),  // 黄色
    property = Color(0xFFe06c75),   // 红色
    boolean = Color(0xFFd19a66),    // 橙色
    variable = Color(0xFFe06c75),   // 红色
    tag = Color(0xFFe06c75),        // 红色
    attrName = Color(0xFFd19a66),   // 橙色
    attrValue = Color(0xFF98c379),  // 绿色
    fallback = Color(0xFFabb2bf)    // 浅灰色
)

// Atom One Light Theme Colors
val AtomOneLightPalette = HighlightTextColorPalette(
    keyword = Color(0xFFa626a4),    // 紫色
    string = Color(0xFF50a14f),     // 绿色
    number = Color(0xFFc18401),     // 橙色
    comment = Color(0xFF9ca0a4),    // 灰色
    function = Color(0xFF4078f2),   // 蓝色
    operator = Color(0xFF0184bc),   // 青色
    punctuation = Color(0xFF383a42), // 深灰色
    className = Color(0xFFc18401),  // 黄色
    property = Color(0xFFe45649),   // 红色
    boolean = Color(0xFFc18401),    // 橙色
    variable = Color(0xFFe45649),   // 红色
    tag = Color(0xFFe45649),        // 红色
    attrName = Color(0xFFc18401),   // 橙色
    attrValue = Color(0xFF50a14f),  // 绿色
    fallback = Color(0xFF383a42)    // 深灰色
)

/**
 * 用主题包的 code.* token 覆盖当前调色板。
 * 五个 token 全为 null 时直接返回原对象（`===` 不变），保证未选主题包时零变化。
 */
fun HighlightTextColorPalette.withThemeTokens(tokens: ThemeTokens): HighlightTextColorPalette {
    if (tokens.codeKeyword == null && tokens.codeString == null && tokens.codeNumber == null &&
        tokens.codeComment == null && tokens.codeFunction == null
    ) {
        return this
    }
    fun Long?.toColorOrNull(): Color? = this?.let { runCatching { Color(it) }.getOrNull() }
    val base = this
    return base.copy(
        keyword = tokens.codeKeyword.toColorOrNull() ?: base.keyword,
        string = tokens.codeString.toColorOrNull() ?: base.string,
        number = tokens.codeNumber.toColorOrNull() ?: base.number,
        comment = tokens.codeComment.toColorOrNull() ?: base.comment,
        function = tokens.codeFunction.toColorOrNull() ?: base.function,
    )
}

/** 当前生效的代码高亮调色板：Atom One 基色 + 主题包 code.* 覆盖 */
@Composable
fun themeCodePalette(darkMode: Boolean): HighlightTextColorPalette =
    (if (darkMode) AtomOneDarkPalette else AtomOneLightPalette).withThemeTokens(LocalThemeTokens.current)
