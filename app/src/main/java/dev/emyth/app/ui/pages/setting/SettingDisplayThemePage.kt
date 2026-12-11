/*
 * Emyth
 * 衍生自 RikkaHub (https://github.com/rikkahub/rikkahub)，原作者 RE
 * 本项目基于 GNU AGPL v3 开源，详见根目录 LICENSE 文件
 */

package dev.emyth.app.ui.pages.setting

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import dev.emyth.app.data.datastore.DisplayMaterialMode
import androidx.compose.material3.Slider
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.Alignment
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.emyth.app.R
import dev.emyth.app.Screen
import dev.emyth.app.data.datastore.DisplaySetting
import dev.emyth.app.data.datastore.getCurrentAssistant
import dev.emyth.app.ui.components.nav.BackButton
import dev.emyth.app.ui.components.ui.CardGroup
import dev.emyth.app.ui.context.LocalNavController
import dev.emyth.app.ui.hooks.rememberAmoledDarkMode
import dev.emyth.app.ui.pages.assistant.detail.BackgroundPicker
import dev.emyth.app.ui.pages.setting.components.PresetThemeButtonGroup
import dev.emyth.app.ui.theme.CustomColors
import dev.emyth.app.ui.theme.ThemePack
import dev.emyth.app.utils.plus
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Delete01
import me.rerere.hugeicons.stroke.Tick01
import org.koin.androidx.compose.koinViewModel

@Composable
fun SettingDisplayThemePage(vm: SettingVM = koinViewModel()) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    var displaySetting by remember(settings) { mutableStateOf(settings.displaySetting) }
    var amoledDarkMode by rememberAmoledDarkMode()
    val navController = LocalNavController.current

    fun updateDisplaySetting(setting: DisplaySetting) {
        displaySetting = setting
        vm.updateSettings(settings.copy(displaySetting = setting))
    }

    /**
     * 改当前助手的聊天壁纸。壁纸走 assistant.background，与主题包互不排斥：
     * 有值就盖在主题包底色/自带壁纸之上，清成 null 后自动回落主题包那套。
     */
    fun updateAssistantBackground(background: String?, opacity: Float? = null) {
        val current = settings.getCurrentAssistant()
        vm.updateSettings(
            settings.copy(
                assistants = settings.assistants.map { assistant ->
                    if (assistant.id != current.id) assistant
                    else assistant.copy(
                        background = background,
                        backgroundOpacity = opacity ?: assistant.backgroundOpacity,
                    )
                }
            )
        )
    }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text("主题外观") },
                navigationIcon = { BackButton() },
                scrollBehavior = scrollBehavior,
                colors = CustomColors.topBarColors
            )
        },
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = CustomColors.topBarColors.containerColor
    ) { contentPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = contentPadding + PaddingValues(8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Column(
                    modifier = Modifier.padding(horizontal = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = stringResource(R.string.setting_page_theme_setting),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 8.dp)
                    )
                    ListItem(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(
                                RoundedCornerShape(
                                    topStart = 20.dp,
                                    topEnd = 20.dp,
                                    bottomStart = 4.dp,
                                    bottomEnd = 4.dp
                                )
                            ),
                        headlineContent = { Text(stringResource(R.string.setting_page_dynamic_color)) },
                        supportingContent = { Text(stringResource(R.string.setting_page_dynamic_color_desc)) },
                        trailingContent = {
                            Switch(
                                checked = settings.dynamicColor,
                                onCheckedChange = { vm.updateSettings(settings.copy(dynamicColor = it)) },
                            )
                        },
                        colors = CustomColors.listItemColors,
                    )
                    // Custom theme management entry
                    ListItem(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(4.dp))
                            .clickable { navController.navigate(Screen.SettingTheme) },
                        headlineContent = { Text("自定义主题管理") },
                        supportingContent = { Text("HCT 色彩算法自定义主题") },
                        colors = CustomColors.listItemColors,
                    )
                    if (!settings.dynamicColor) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(4.dp))
                                .background(MaterialTheme.colorScheme.surfaceBright)
                        ) {
                            PresetThemeButtonGroup(
                                themeId = settings.themeId,
                                modifier = Modifier.fillMaxWidth(),
                                onChangeTheme = { vm.updateSettings(settings.copy(themeId = it)) }
                            )
                        }
                    }
                    // ===== 主题包：语义色 + 配色覆盖，优先级高于预设主题 =====
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "主题包",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 4.dp, top = 12.dp, bottom = 8.dp)
                        )
                        ThemePackList(
                            packs = settings.themePacks,
                            selectedId = settings.themePackId,
                            onSelect = { id -> vm.updateSettings(settings.copy(themePackId = id)) },
                            onDelete = { pack ->
                                vm.updateSettings(
                                    settings.copy(
                                        themePacks = settings.themePacks.filterNot { it.id == pack.id },
                                        themePackId = if (settings.themePackId == pack.id) null else settings.themePackId
                                    )
                                )
                            }
                        )
                    }
                    // ===== 聊天壁纸：与主题包共存，可选自定义图片，清掉后回落主题包自带壁纸 =====
                    val currentAssistant = settings.getCurrentAssistant()
                    val activePack = settings.themePacks.firstOrNull { it.id == settings.themePackId }
                    val packWallpaperName = activePack?.let { pack -> pack.name.ifBlank { pack.shortId() } }
                    val backgroundPercent =
                        (currentAssistant.backgroundOpacity.coerceIn(0f, 1f) * 100).roundToInt()
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "聊天壁纸",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 4.dp, top = 12.dp, bottom = 8.dp)
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(4.dp))
                                .background(MaterialTheme.colorScheme.surfaceBright)
                                .padding(12.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                BackgroundPicker(
                                    background = currentAssistant.background,
                                    backgroundOpacity = currentAssistant.backgroundOpacity,
                                    onUpdate = { background ->
                                        updateAssistantBackground(background = background)
                                    },
                                )
                                if (currentAssistant.background != null) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "壁纸不透明度",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Slider(
                                            value = currentAssistant.backgroundOpacity.coerceIn(0f, 1f),
                                            onValueChange = { opacity ->
                                                // 与助手详情页一致：量化到 0.01，避免拖动时写入过多中间值
                                                updateAssistantBackground(
                                                    currentAssistant.background,
                                                    (opacity * 100).roundToInt() / 100f,
                                                )
                                            },
                                            valueRange = 0f..1f,
                                            steps = 19,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Text(
                                            text = "$backgroundPercent%",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                                Text(
                                    text = when {
                                        currentAssistant.background != null ->
                                            "正在使用你的自定义壁纸，会盖在主题包底色之上；清掉后回到主题包自带壁纸。"
                                        activePack?.backgroundImage != null ->
                                            "当前壁纸来自主题包「$packWallpaperName」，你可以随时换成自己的图片。"
                                        else ->
                                            "还没有壁纸：聊天区按主题包 / 主题的背景色显示。选一张图片即可与主题包同时生效。"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    ListItem(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(
                                RoundedCornerShape(
                                    topStart = 4.dp,
                                    topEnd = 4.dp,
                                    bottomStart = 20.dp,
                                    bottomEnd = 20.dp
                                )
                            ),
                        headlineContent = { Text(stringResource(R.string.setting_display_page_amoled_dark_mode_title)) },
                        supportingContent = { Text(stringResource(R.string.setting_display_page_amoled_dark_mode_desc)) },
                        trailingContent = {
                            Switch(
                                checked = amoledDarkMode,
                                onCheckedChange = { amoledDarkMode = it }
                            )
                        },
                        colors = CustomColors.listItemColors,
                    )
                    // ===== 玻璃材质 =====
                    ListItem(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(4.dp))
                            .clickable {
                                updateDisplaySetting(
                                    displaySetting.copy(
                                        materialMode = when (displaySetting.materialMode) {
                                            DisplayMaterialMode.FOLLOW_THEME -> DisplayMaterialMode.FLAT
                                            DisplayMaterialMode.FLAT -> DisplayMaterialMode.TRANSLUCENT
                                            DisplayMaterialMode.TRANSLUCENT -> DisplayMaterialMode.GLASS
                                            DisplayMaterialMode.GLASS -> DisplayMaterialMode.FOLLOW_THEME
                                        }
                                    )
                                )
                            },
                        headlineContent = { Text("界面材质") },
                        supportingContent = {
                            Text(
                                when (displaySetting.materialMode) {
                                    DisplayMaterialMode.FOLLOW_THEME -> "跟随主题"
                                    DisplayMaterialMode.FLAT -> "纯色"
                                    DisplayMaterialMode.TRANSLUCENT -> "磨砂玻璃"
                                    DisplayMaterialMode.GLASS -> "液态玻璃"
                                }
                            )
                        },
                        colors = CustomColors.listItemColors,
                    )
                    ListItem(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(4.dp)),
                        headlineContent = { Text("界面实时渲染") },
                        supportingContent = { Text("为玻璃界面启用实时背景渲染") },
                        trailingContent = {
                            Switch(
                                checked = displaySetting.interfaceRealtimeRendering,
                                onCheckedChange = {
                                    updateDisplaySetting(displaySetting.copy(interfaceRealtimeRendering = it))
                                },
                            )
                        },
                        colors = CustomColors.listItemColors,
                    )
                    if (displaySetting.interfaceRealtimeRendering) {
                        ListItem(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(4.dp)),
                            headlineContent = { Text("聊天气泡实时模糊") },
                            supportingContent = { Text("为聊天气泡实时渲染背景模糊") },
                            trailingContent = {
                                Switch(
                                    checked = displaySetting.chatBubbleRealtimeBlur,
                                    onCheckedChange = {
                                        updateDisplaySetting(displaySetting.copy(chatBubbleRealtimeBlur = it))
                                    },
                                )
                            },
                            colors = CustomColors.listItemColors,
                        )
                        ListItem(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(4.dp)),
                            headlineContent = { Text("模糊强度") },
                            supportingContent = {
                                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Slider(
                                        value = displaySetting.interfaceBlurRadius.coerceIn(3f, 20f),
                                        onValueChange = {
                                            updateDisplaySetting(displaySetting.copy(interfaceBlurRadius = it))
                                        },
                                        valueRange = 3f..20f,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text("${displaySetting.interfaceBlurRadius.coerceIn(3f, 20f).roundToInt()} dp")
                                }
                            },
                            colors = CustomColors.listItemColors,
                        )
                    }
                }
            }
        }
    }
}

/** 主题包列表：选中 / 取消选中 / 删除自建包（内置包不可删）。 */
@Composable
private fun ThemePackList(
    packs: List<ThemePack>,
    selectedId: String?,
    onSelect: (String?) -> Unit,
    onDelete: (ThemePack) -> Unit,
) {
    var pendingDelete by remember { mutableStateOf<ThemePack?>(null) }

    ListItem(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .clickable { onSelect(null) },
        headlineContent = { Text("不使用主题包") },
        supportingContent = { Text("只使用预设主题 / 自定义主题") },
        trailingContent = {
            if (selectedId == null) {
                Icon(
                    imageVector = HugeIcons.Tick01,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        },
        colors = CustomColors.listItemColors,
    )

    packs.forEach { pack ->
        ListItem(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(4.dp))
                .clickable { onSelect(pack.id) },
            leadingContent = {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(pack.primary?.let { Color(it) } ?: MaterialTheme.colorScheme.primary)
                )
            },
            headlineContent = { Text(pack.name.ifBlank { pack.shortId() }) },
            supportingContent = {
                val desc = buildList {
                    if (pack.author.isNotBlank()) add(pack.author)
                    if (pack.isBuiltin) add("内置")
                }
                Text(if (desc.isEmpty()) "主题包" else desc.joinToString(" · "))
            },
            trailingContent = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (selectedId == pack.id) {
                        Icon(
                            imageVector = HugeIcons.Tick01,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (!pack.isBuiltin) {
                        IconButton(onClick = { pendingDelete = pack }) {
                            Icon(imageVector = HugeIcons.Delete01, contentDescription = "删除主题包")
                        }
                    }
                }
            },
            colors = CustomColors.listItemColors,
        )
    }

    pendingDelete?.let { pack ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除主题包") },
            text = { Text("确定删除「${pack.name.ifBlank { pack.shortId() }}」吗？") },
            confirmButton = {
                TextButton(onClick = {
                    onDelete(pack)
                    pendingDelete = null
                }) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("取消") }
            },
        )
    }
}