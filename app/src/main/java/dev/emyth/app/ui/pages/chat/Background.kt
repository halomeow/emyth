/*
 * Emyth
 * 衍生自 RikkaHub (https://github.com/rikkahub/rikkahub)，原作者 RE
 * 本项目基于 GNU AGPL v3 开源，详见根目录 LICENSE 文件
 */

package dev.emyth.app.ui.pages.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.paint
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import coil3.compose.rememberAsyncImagePainter
import dev.emyth.app.data.datastore.Settings
import dev.emyth.app.ui.components.ui.toComposeColor
import dev.emyth.app.data.datastore.getCurrentAssistant
import dev.emyth.app.ui.theme.ThemePack

/** 聊天图片背景的共享视觉参数（气泡实时模糊与页面背景共用，保证逐像素一致） */
data class ChatBackgroundVisuals(
    val baseColor: Color,
    val imageAlpha: Float,
    val gradientTopAlpha: Float = 0.2f,
    val gradientBottomAlpha: Float = 0.5f,
) {
    companion object {
        val Unspecified = ChatBackgroundVisuals(baseColor = Color.Unspecified, imageAlpha = 1f)
    }
}

/** 当前选中的主题包（未选 / 被删 / 找不到返回 null） */
@Composable
fun rememberActiveThemePack(setting: Settings): ThemePack? {
    return remember(setting.themePackId, setting.themePacks) {
        setting.themePackId?.let { id -> setting.themePacks.firstOrNull { it.id == id } }
    }
}

/** 主题包自带壁纸（未配置或空串返回 null） */
private fun ThemePack?.packWallpaper(): String? = this?.backgroundImage?.takeIf { it.isNotBlank() }

/**
 * 当前实际生效的聊天壁纸模型。
 *
 * 共存规则：助手自带壁纸优先，助手没设时才回落主题包自带壁纸。
 * 这样“用主题包”和“换壁纸”互不排斥——换壁纸只是写 assistant.background，
 * 清掉后就自动回到主题包那张，而不是被主题包顶掉。
 */
@Composable
fun rememberChatBackgroundModel(setting: Settings): String? {
    val assistant = setting.getCurrentAssistant()
    return assistant.background ?: rememberActiveThemePack(setting).packWallpaper()
}

/** 仅当聊天背景为图片时返回可共享的 Painter（Coil 缓存，不重复加载）；纯色/无背景返回 null */
@Composable
fun rememberChatBackgroundPainter(setting: Settings): Painter? {
    val model = rememberChatBackgroundModel(setting)
    return if (model != null) {
        rememberAsyncImagePainter(model = model)
    } else {
        null
    }
}

/** 计算与 AssistantBackground 完全一致的背景视觉参数（主题实时值） */
@Composable
fun rememberChatBackgroundVisuals(setting: Settings): ChatBackgroundVisuals {
    val assistant = setting.getCurrentAssistant()
    val pack = rememberActiveThemePack(setting)
    // 底色链：显示设置的聊天背景色 → 主题包 chatBackground token → 主题 background
    val baseColor = setting.displaySetting.chatBackgroundColor?.let { it.toComposeColor() }
        ?: pack?.tokens?.chatBackground?.let { it.toComposeColor() }
        ?: MaterialTheme.colorScheme.background
    // 助手自带壁纸用助手自己的透明度；主题包壁纸用包里的透明度（未配置按 1f）
    val imageAlpha = if (assistant.background != null) {
        assistant.backgroundOpacity.coerceIn(0f, 1f)
    } else {
        (pack?.backgroundImageOpacity ?: 1f).coerceIn(0f, 1f)
    }
    return ChatBackgroundVisuals(
        baseColor = baseColor,
        imageAlpha = imageAlpha,
    )
}

@Composable
fun AssistantBackground(
    setting: Settings,
    backgroundPainter: Painter? = null,
) {
    val backgroundModel = rememberChatBackgroundModel(setting)
    val sharedPainter = backgroundPainter ?: rememberChatBackgroundPainter(setting)
    val visuals = rememberChatBackgroundVisuals(setting)
    val packBackgroundColor = rememberActiveThemePack(setting)?.tokens?.chatBackground?.let { it.toComposeColor() }
    val solidBackgroundColor = setting.displaySetting.chatBackgroundColor?.let { it.toComposeColor() }
        ?: packBackgroundColor

    when {
        backgroundModel != null && sharedPainter != null -> {
            Box {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(visuals.imageAlpha)
                        .paint(
                            painter = sharedPainter,
                            contentScale = ContentScale.Crop,
                        )
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    visuals.baseColor.copy(alpha = visuals.gradientTopAlpha),
                                    visuals.baseColor.copy(alpha = visuals.gradientBottomAlpha)
                                )
                            )
                        )
                )
            }
        }

        solidBackgroundColor != null -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(solidBackgroundColor)
            )
        }
    }
}
