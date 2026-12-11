/*
 * Emyth
 * 衍生自 RikkaHub (https://github.com/rikkahub/rikkahub)，原作者 RE
 * 本项目基于 GNU AGPL v3 开源，详见根目录 LICENSE 文件
 */

package dev.emyth.app.data.repository

import android.content.Context
import android.util.Log
import dev.emyth.app.data.datastore.SettingsStore
import dev.emyth.app.ui.theme.ThemePack
import dev.emyth.app.utils.JsonInstant
import kotlinx.coroutines.flow.first

/**
 * 内置主题包：从 assets/themes 下的 json 读取并播种进 settings.themePacks。
 *
 * 播种幂等：同 id 已存在就跳过，不会覆盖用户改过的同 id 包，也不会重复堆叠。
 * 解析失败只打日志，不阻塞启动。
 */
class ThemePackRepository(
    private val context: Context,
    private val store: SettingsStore,
) {
    companion object {
        private const val TAG = "ThemePackRepository"
        const val DEFAULT_PACK_ASSET = "themes/default.json"

        /** 全部内置包：新增内置主题只需往这里追加资源路径 */
        val BUILTIN_PACK_ASSETS = listOf(
            DEFAULT_PACK_ASSET,
            "themes/coquette.json",
        )
    }

    fun readBuiltinPack(assetPath: String = DEFAULT_PACK_ASSET): ThemePack? = runCatching {
        val json = context.assets.open(assetPath).bufferedReader().use { it.readText() }
        JsonInstant.decodeFromString(ThemePack.serializer(), json).copy(isBuiltin = true)
    }.onFailure {
        Log.w(TAG, "readBuiltinPack failed: $assetPath", it)
    }.getOrNull()

    suspend fun seedBuiltinPacks() {
        val packs = BUILTIN_PACK_ASSETS.mapNotNull { readBuiltinPack(it) }
        if (packs.isEmpty()) return
        val current = store.settingsFlowRaw.first()
        val added = packs.filter { pack -> current.themePacks.none { it.id == pack.id } }
        if (added.isEmpty()) return
        store.update(current.copy(themePacks = current.themePacks + added))
        added.forEach { Log.i(TAG, "seedBuiltinPacks: added ${it.name} (${it.id})") }
    }
}
