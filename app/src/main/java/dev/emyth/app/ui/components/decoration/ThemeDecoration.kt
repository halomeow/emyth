/*
 * Emyth
 * 衍生自 RikkaHub (https://github.com/rikkahub/rikkahub)，原作者 RE
 * 本项目基于 GNU AGPL v3 开源，详见根目录 LICENSE 文件
 */

package dev.emyth.app.ui.components.decoration

import android.provider.Settings as AndroidSettings
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.emyth.app.ui.components.ui.toComposeColor
import dev.emyth.app.ui.context.LocalSettings
import dev.emyth.app.ui.pages.chat.rememberActiveThemePack

/**
 * 主题包「装饰层」。
 *
 * 设计原则：可声明、可缺省。
 * - 主题包在 JSON 里写 `"decoration": "coquette"` 就启用对应装饰集合；
 * - 不写、写 null 或写未知 id 时，整套装饰不参与组合，外观与改动前完全一致，零开销；
 * - 装饰颜色只从主题包自己的 primary / tertiary 取，不额外塞新的颜色字段。
 */
object ThemeDecoration {

    /** 奶油蕾丝：AI 署名蝴蝶结 + 抽屉贝壳边 + 珍珠进度点 */
    const val COQUETTE = "coquette"

    private val known = setOf(COQUETTE)

    /** 未知 id 一律视为无装饰，避免旧包 / 手写错误导致异常 */
    fun normalize(id: String?): String? = id?.trim()?.lowercase()?.takeIf { it in known }
}

/** 当前生效的装饰集合 id；null 表示这个主题包没有装饰 */
@Composable
fun rememberActiveDecoration(): String? {
    val pack = rememberActiveThemePack(LocalSettings.current)
    return remember(pack?.decoration) { ThemeDecoration.normalize(pack?.decoration) }
}

/** 装饰取色：蝴蝶结/珍珠实心用包主色，花边/底点用包第三色 */
data class DecorationColors(
    val bow: Color,
    val pearl: Color,
    val pearlOn: Color,
    val lace: Color,
)

@Composable
fun rememberDecorationColors(): DecorationColors {
    val pack = rememberActiveThemePack(LocalSettings.current)
    val scheme = MaterialTheme.colorScheme
    return remember(pack?.primary, pack?.tertiary, scheme.primary, scheme.surfaceContainerHigh) {
        val bow = pack?.primary?.toComposeColor() ?: scheme.primary
        val lace = pack?.tertiary?.toComposeColor() ?: scheme.surfaceContainerHigh
        DecorationColors(bow = bow, pearl = lace, pearlOn = bow, lace = lace)
    }
}

/** 系统关掉动画（开发者选项里的动画缩放 = 0）时，装饰不做入场动画 */
@Composable
private fun rememberDecorationMotionEnabled(): Boolean {
    val context = LocalContext.current
    return remember {
        runCatching {
            AndroidSettings.Global.getFloat(
                context.contentResolver,
                AndroidSettings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) != 0f
        }.getOrDefault(true)
    }
}

/**
 * 蝴蝶结：等价于 coquette.html 里的 #i-bow（viewBox 0 0 32 20，1.5 描边）。
 * 用在 AI 消息署名前面，尺寸 17×11dp。
 */
@Composable
fun DecorationBow(
    modifier: Modifier = Modifier,
    color: Color = rememberDecorationColors().bow,
) {
    val motion = rememberDecorationMotionEnabled()
    var appeared by remember { mutableStateOf(!motion) }
    LaunchedEffect(Unit) { appeared = true }
    val progress by animateFloatAsState(
        targetValue = if (appeared) 1f else 0f,
        animationSpec = tween(durationMillis = 280),
        label = "bow-in",
    )

    Canvas(
        modifier = modifier
            .size(width = 17.dp, height = 11.dp)
            .semantics { contentDescription = "装饰蝴蝶结" }
    ) {
        val sx = size.width / 32f
        val sy = size.height / 20f
        fun p(x: Float, y: Float) = Offset(x * sx, y * sy)
        val stroke = Stroke(width = 1.5f * sy.coerceAtLeast(0.6f))
        val paint = color.copy(alpha = color.alpha * progress)

        // 左耳
        val left = Path().apply {
            moveTo(16f * sx, 10f * sy)
            cubicTo(13.6f * sx, 5.8f * sy, 10.8f * sx, 3.6f * sy, 7.8f * sx, 3.6f * sy)
            cubicTo(5.2f * sx, 3.6f * sy, 3.4f * sx, 5.8f * sy, 3.4f * sx, 9f * sy)
            cubicTo(3.4f * sx, 12.4f * sy, 5.6f * sx, 15f * sy, 8.8f * sx, 15f * sy)
            cubicTo(11.8f * sx, 15f * sy, 14.2f * sx, 12.8f * sy, 16f * sx, 10f * sy)
            close()
        }
        // 右耳
        val right = Path().apply {
            moveTo(16f * sx, 10f * sy)
            cubicTo(18.4f * sx, 5.8f * sy, 21.2f * sx, 3.6f * sy, 24.2f * sx, 3.6f * sy)
            cubicTo(26.8f * sx, 3.6f * sy, 28.6f * sx, 5.8f * sy, 28.6f * sx, 9f * sy)
            cubicTo(28.6f * sx, 12.4f * sy, 26.4f * sx, 15f * sy, 23.2f * sx, 15f * sy)
            cubicTo(20.2f * sx, 15f * sy, 17.8f * sx, 12.8f * sy, 16f * sx, 10f * sy)
            close()
        }
        drawPath(left, paint, style = stroke)
        drawPath(right, paint, style = stroke)

        // 结心
        drawCircle(
            color = paint,
            radius = 1.9f * sx,
            center = p(16f, 10f),
            style = stroke,
        )

        // 两条小尾巴
        drawLine(paint, p(14.3f, 12.7f), p(12.2f, 17.6f), strokeWidth = stroke.width)
        drawLine(paint, p(17.7f, 12.7f), p(19.8f, 17.6f), strokeWidth = stroke.width)
    }
}

/**
 * 贝壳花边：等价于 coquette.html 的 #i-scallop（100×14，上沿 6 高实心带 + 半圆齿）。
 * 贴在抽屉 / 弹层顶部，齿朝下。
 */
@Composable
fun DecorationScallop(
    modifier: Modifier = Modifier,
    color: Color = rememberDecorationColors().lace,
    height: Dp = 12.dp,
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .semantics { contentDescription = "装饰花边" }
    ) {
        val band = size.height * 0.42f
        val radius = band
        val path = Path().apply {
            moveTo(0f, 0f)
            lineTo(size.width, 0f)
            var x = size.width
            while (x > 0.0001f) {
                lineTo(x, band)
                arcTo(
                    rect = Rect(center = Offset(x - radius, band), radius = radius),
                    startAngleDegrees = 0f,
                    sweepAngleDegrees = 180f,
                    forceMoveTo = false,
                )
                x -= radius * 2f
            }
            lineTo(0f, 0f)
            close()
        }
        drawPath(path, color)
    }
}

/**
 * 珍珠进度点：等价于 coquette.html 的 .pearls。
 * filled 之前的点是实心珍珠，第 filled 颗是「当前」带一圈浅色光晕，之后是空点，末尾接一条细线。
 */
@Composable
fun DecorationPearls(
    count: Int = 5,
    filled: Int = 3,
    modifier: Modifier = Modifier,
    colors: DecorationColors = rememberDecorationColors(),
    dotSize: Dp = 7.dp,
) {
    if (count <= 0) return
    Row(
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = "装饰珍珠点，$filled/$count" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        repeat(count) { index ->
            val isPast = index < filled
            val isNow = index == filled
            if (isNow) {
                Box(
                    modifier = Modifier
                        .size(dotSize + 6.dp)
                        .background(colors.pearl.copy(alpha = 0.35f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(dotSize)
                            .background(colors.pearlOn, CircleShape)
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(dotSize)
                        .background(
                            if (isPast) colors.pearlOn else colors.lace,
                            CircleShape,
                        )
                )
            }
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .height(1.dp)
                .background(colors.lace)
        )
    }
}
