/*
 * Emyth
 * 衍生自 RikkaHub (https://github.com/rikkahub/rikkahub)，原作者 RE
 * 本项目基于 GNU AGPL v3 开源，详见根目录 LICENSE 文件
 */

package dev.emyth.app.data.service

/**
 * 本地打标器：把一条记忆拆成 keyword / topic / emotion / person 四轴标签。
 *
 * 全程离线、确定性，不依赖模型与网络；写入记忆时同步打标，
 * 历史数据由水位线任务分批补标。
 */
object MemoryTagger {

    data class Draft(
        val axis: String,
        val tag: String,
        val weight: Float,
    )

    const val AXIS_KEYWORD = "keyword"
    const val AXIS_TOPIC = "topic"
    const val AXIS_EMOTION = "emotion"
    const val AXIS_PERSON = "person"

    private val STOPWORDS = setOf(
        "的", "了", "着", "是", "在", "有", "和", "与", "就", "都", "也", "很", "还",
        "不", "没", "我", "你", "他", "她", "它", "我们", "你们", "他们", "这", "那",
        "这个", "那个", "一个", "一些", "什么", "怎么", "可以", "因为", "所以", "但是",
        "如果", "就是", "还是", "然后", "现在", "今天", "明天", "昨天", "时候", "自己",
        "the", "and", "for", "you", "are", "was", "with", "that", "this", "have", "not",
    )

    private val EMOTIONS = listOf(
        "开心", "高兴", "喜欢", "讨厌", "难过", "伤心", "生气", "焦虑", "紧张", "累",
        "害怕", "期待", "无聊", "兴奋", "烦躁", "委屈", "感动", "孤独", "满足", "压力",
    )

    /** 主题归类：命中词 -> 主题名 */
    private val TOPICS = linkedMapOf(
        "工作" to listOf("工作", "上班", "项目", "客户", "会议", "加班", "同事", "老板", "面试", "简历"),
        "学习" to listOf("学习", "考试", "作业", "课程", "论文", "读书", "背单词", "复习"),
        "技术" to listOf("代码", "编程", "插件", "软件", "程序", "开发", "服务器", "接口", "模型", "算法"),
        "生活" to listOf("吃饭", "做饭", "睡觉", "起床", "房间", "打扫", "快递", "购物", "买东西"),
        "健康" to listOf("生病", "医院", "吃药", "锻炼", "跑步", "健身", "减肥", "失眠", "牙疼"),
        "情感" to listOf("喜欢", "恋爱", "分手", "朋友", "家人", "父母", "吵架", "想念"),
        "娱乐" to listOf("游戏", "电影", "音乐", "追剧", "视频", "小说", "动漫", "旅行"),
        "计划" to listOf("计划", "安排", "目标", "打算", "准备", "deadline", "提醒", "要做"),
    )

    private val PERSON_PATTERNS = listOf(
        Regex("叫我([\\u4e00-\\u9fa5A-Za-z0-9]{1,8})"),
        Regex("我叫([\\u4e00-\\u9fa5A-Za-z0-9]{1,8})"),
        Regex("我的名字是([\\u4e00-\\u9fa5A-Za-z0-9]{1,8})"),
        Regex("我是([\\u4e00-\\u9fa5A-Za-z0-9]{1,8})"),
    )

    private val CJK_RUN = Regex("[\\u4e00-\\u9fa5]{2,}")
    private val LATIN_WORD = Regex("[A-Za-z0-9_+#.\\-]{2,}")

    fun draftTags(detail: String, limit: Int = 8): List<Draft> {
        if (detail.isBlank()) return emptyList()
        val result = mutableListOf<Draft>()
        val lower = detail.lowercase()

        // keyword：词频 + 长度优先
        val freq = HashMap<String, Int>()
        LATIN_WORD.findAll(lower).forEach { m ->
            val w = m.value.trim('.', '-', '_')
            if (w.length >= 2 && w !in STOPWORDS) freq[w] = (freq[w] ?: 0) + 1
        }
        CJK_RUN.findAll(detail).forEach { m ->
            val run = m.value
            if (run.length <= 4) {
                if (run !in STOPWORDS) freq[run] = (freq[run] ?: 0) + 1
            } else {
                // 长串切成二元组，既能命中「记忆」「插件」这类词，也不会太碎
                for (i in 0 until run.length - 1) {
                    val bi = run.substring(i, i + 2)
                    if (bi !in STOPWORDS) freq[bi] = (freq[bi] ?: 0) + 1
                }
            }
        }
        val keywords = freq.entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenByDescending { it.key.length })
            .take(limit)
            .map { it.key }
        val maxFreq = freq.values.maxOrNull()?.toFloat()?.coerceAtLeast(1f) ?: 1f
        keywords.forEach { word ->
            val weight = 0.5f + 0.5f * ((freq[word] ?: 1) / maxFreq)
            result += Draft(AXIS_KEYWORD, word, weight)
        }

        // topic：命中主题词表则归类，否则用排名第一的关键词兜底
        var topic: String? = null
        TOPICS.forEach { (name, words) ->
            if (topic == null && words.any { lower.contains(it) }) topic = name
        }
        if (topic == null) topic = keywords.firstOrNull()
        topic?.let { result += Draft(AXIS_TOPIC, it, 0.9f) }

        // emotion
        EMOTIONS.filter { detail.contains(it) }.take(3).forEach {
            result += Draft(AXIS_EMOTION, it, 0.8f)
        }

        // person
        PERSON_PATTERNS.forEach { pattern ->
            pattern.findAll(detail).forEach { m ->
                val name = m.groupValues[1].trim()
                if (name.isNotBlank() && name.length <= 8) {
                    result += Draft(AXIS_PERSON, name, 0.9f)
                }
            }
        }

        return result
            .distinctBy { it.axis to it.tag }
            .take(limit + 6)
    }

    /** 一句话摘要：取第一句，超长截断 */
    fun summarize(detail: String, maxChars: Int = 40): String {
        val firstLine = detail.lineSequence()
            .map { it.trim() }
            .firstOrNull { it.isNotBlank() }
            ?: return ""
        val cut = firstLine.indexOfFirst { it == '。' || it == '！' || it == '？' || it == '\n' }
        val sentence = if (cut > 0) firstLine.substring(0, cut) else firstLine
        return if (sentence.length > maxChars) sentence.take(maxChars) + "…" else sentence
    }
}
