/*
 * Emyth
 * 衍生自 RikkaHub (https://github.com/rikkahub/rikkahub)，原作者 RE
 * 本项目基于 GNU AGPL v3 开源，详见根目录 LICENSE 文件
 */

package dev.emyth.app.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import kotlinx.serialization.Serializable

/**
 * 语义色层：每个字段都是 Long?（ARGB），null 表示「不覆盖，回落 MaterialTheme / 硬编码原值」。
 * 这样一份 ThemeTokens 就可以只挑几个点改色，其余保持原状，零侵入。
 *
 * 字段命名 = 模块.子部位。改动只在 ThemePack 内，不影响 DisplaySetting 现有字段。
 */
@Serializable
data class ThemeTokens(
    // 聊天页
    val chatUserBubble: Long? = null,
    val chatAssistantBubble: Long? = null,
    val chatThinkingBubble: Long? = null,
    val chatThinkingText: Long? = null,
    val chatQuote: Long? = null,
    val chatBackground: Long? = null,
    val chatText: Long? = null,
    // 输入框
    val inputContainer: Long? = null,
    val inputContainerFocused: Long? = null,
    val inputActionIcon: Long? = null,
    val inputSendButton: Long? = null,
    // 顶栏
    val topbarContainer: Long? = null,
    val topbarTitle: Long? = null,
    val topbarIcon: Long? = null,
    // 抽屉
    val drawerContainer: Long? = null,
    val drawerItem: Long? = null,
    val drawerItemSelected: Long? = null,
    val drawerText: Long? = null,
    // 语音通话
    val voiceIdle: Long? = null,
    val voiceListening: Long? = null,
    val voiceProcessing: Long? = null,
    val voiceSpeaking: Long? = null,
    val voiceBackground: Long? = null,
    val voiceError: Long? = null,
    // 代码高亮（默认值照抄 CodeColor.kt）
    val codeKeyword: Long? = null,
    val codeString: Long? = null,
    val codeNumber: Long? = null,
    val codeComment: Long? = null,
    val codeFunction: Long? = null,
) {
    /** 把 Long? 安全解成 Color，null 或非法值返回 null */
    fun Long?.toComposeOrNull(): Color? = this?.let {
        runCatching { Color(it) }.getOrNull()
    }
}

/** 空包：全 null，用作「没选主题包时」的默认值，保证取色链默认零变化 */
val DefaultThemeTokens = ThemeTokens()

val LocalThemeTokens = compositionLocalOf { DefaultThemeTokens }

/** 便捷扩展：在 ThemePack 作用域内读 token */
val ThemeTokens.chatUserBubbleColor: Color? @Composable @ReadOnlyComposable get() = this.chatUserBubble.toComposeOrNull()
