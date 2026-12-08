/*
 * Emyth
 * 衍生自 RikkaHub (https://github.com/rikkahub/rikkahub)，原作者 RE
 * 本项目基于 GNU AGPL v3 开源，详见根目录 LICENSE 文件
 */

package dev.emyth.app.data.model

import kotlin.uuid.Uuid

/**
 * 内置正则包：在助手详情-正则区一键添加。
 * 来源：AI虚拟手机资源集市「44个八股禁词」（本地化改造版）
 * 改造：剔除日常常用词（游戏/巨大/骨子里/狂风暴雨/你是我的），
 *       只保留网文八股腔避免误伤正常聊天；去掉末尾空分支防止空匹配。
 */
object BuiltinRegexPacks {
    val AI_TASTE_CLEANSE: List<AssistantRegex> = listOf(
        AssistantRegex(
            id = Uuid.random(),
            name = "44个八股禁词（净化版）",
            enabled = true,
            findRegex = "(?:嘴上说着不要[，,、 ]*身体却这么诚实|等待审判的信徒|不易察觉|不容置疑|不容抗拒|孤注一掷|四肢百骸|失而复得|揉进骨血|他动了|大型犬|那一句|那一刻|这丫头|真好懂|石子|一丝|骨血|薄茧|邪火|肉刃|溺水|低吼|嘶吼|珍宝|绿洲|浮木|深潭|枯井|稀世|易碎|虔诚|灼热|神明|信徒|审判|猎人|猎物|幼兽|灭顶)",
            replaceString = "",
            affectingScope = setOf(AssistantAffectScope.ASSISTANT),
            visualOnly = false,
        ),
    )
}
