package com.changakira.daylit.util

import java.nio.charset.Charset
import java.util.Locale

/**
 * 相册名称搜索匹配器：
 * 1. 支持常规大小写不敏感子串匹配；
 * 2. 支持中文汉字拼音首字母（覆盖 GB2312 全部 3755 个一级常用汉字 + 常见二级字与多音字）
 *    及英文单词/驼峰首字母搜索（如 "xj" 匹配「相机」、"jp" 匹配「截屏」、"wc" 匹配 "WeChat"、"ss" 匹配 "Screen Shots"）。
 */
object AlbumSearchMatcher {

    private val gbkCharset: Charset? = runCatching { Charset.forName("GBK") }.getOrNull()

    // GB2312 一级汉字（3755字）按拼音严格排序的 23 个区位起始值
    private val GBK_BOUNDARIES = intArrayOf(
        1601, 1637, 1833, 2078, 2274, 2302, 2433, 2594, 2787,
        3106, 3212, 3472, 3635, 3722, 3730, 3858, 4027, 4086,
        4390, 4558, 4684, 4925, 5249, 5590
    )
    private const val GBK_LETTERS = "abcdefghjklmnopqrstwxyz"

    // 常见多音字 & GB2312 二级/相册高频汉字显式映射（字符串中每个字符均视作合法首字母）
    private val EXTRA_AND_POLYPHONIC: Map<Char, String> = mapOf(
        // 高频多音字
        '行' to "xh", '长' to "cz", '重' to "cz", '乐' to "ly", '藏' to "cz",
        '调' to "td", '传' to "cz", '发' to "f", '觉' to "jj", '校' to "xj",
        '朝' to "cz", '单' to "ds", '解' to "jx", '看' to "k", '着' to "zz",
        '数' to "s", '便' to "bp", '参' to "cs", '差' to "cc", '弹' to "dt",
        '都' to "d", '分' to "f", '干' to "g", '给' to "gj", '和' to "h",
        '划' to "h", '会' to "hk", '几' to "j", '济' to "j", '间' to "j",
        '将' to "j", '降' to "jx", '角' to "jj", '结' to "j", '禁' to "j",
        '卷' to "j", '卡' to "kq", '量' to "l", '露' to "ll", '落' to "l",
        '没' to "m", '模' to "m", '难' to "n", '宁' to "n", '拍' to "p",
        '片' to "p", '屏' to "pb", '奇' to "qj", '切' to "q", '亲' to "q",
        '曲' to "q", '圈' to "qj", '任' to "r", '散' to "s", '色' to "s",
        '少' to "s", '舍' to "s", '什' to "s", '省' to "sx", '盛' to "sc",
        '识' to "s", '似' to "s", '宿' to "sx", '提' to "td", '通' to "t",
        '吐' to "t", '为' to "w", '系' to "xj", '鲜' to "x", '相' to "x",
        '兴' to "x", '旋' to "x", '血' to "x", '应' to "y", '与' to "y",
        '载' to "z", '脏' to "z", '择' to "z", '占' to "z", '折' to "zs",
        '正' to "z", '只' to "z", '中' to "z", '种' to "z", '转' to "z",
        // 常见二级字 / 互联网与相册常见字
        '截' to "j", '哔' to "b", '哩' to "l", '抖' to "d", '喵' to "m",
        '汪' to "w", '哒' to "d", '啵' to "b", '噗' to "p", '嗨' to "h",
        '炫' to "x", '酷' to "k", '萌' to "m", '魅' to "m", '耀' to "y",
        '逛' to "g", '赞' to "z", '晒' to "s", '撸' to "l", '打' to "d",
        '喔' to "o", '哦' to "o", '嗯' to "e", '呗' to "b", '啦' to "l",
        '嘛' to "m", '呀' to "y", '哟' to "y", '哈' to "h", '嘻' to "x",
        '咩' to "m", '咚' to "d", '咔' to "k", '嚓' to "c", '嘟' to "d",
        '橘' to "j", '柚' to "y", '莓' to "m", '樱' to "y", '枫' to "f",
        '桦' to "h", '梓' to "z", '楠' to "n", '茗' to "m", '茉' to "m",
        '莉' to "l", '芙' to "f", '蓉' to "r", '岚' to "l", '汐' to "x",
        '沐' to "m", '泽' to "z", '澜' to "l", '澈' to "c", '曦' to "x",
        '晟' to "s", '昊' to "h", '曜' to "y", '瑜' to "y", '瑾' to "j",
        '璇' to "x", '璐' to "l", '琪' to "q", '琳' to "l", '瑛' to "y",
        '翎' to "l", '翊' to "y", '斐' to "f", '弈' to "y", '宸' to "c",
        '睿' to "r", '悦' to "y", '悠' to "y", '忆' to "y", '恋' to "l",
        '宠' to "c", '猫' to "m", '狗' to "g", '兔' to "t", '熊' to "x",
        '鹿' to "l", '鲸' to "j", '鹤' to "h", '鸥' to "o", '蝶' to "d",
        '漫' to "m", '番' to "f", '绘' to "h", '涂' to "t", '鸦' to "y",
        '滤' to "l", '镜' to "j", '胶' to "j", '帧' to "z", '瞬' to "s",
        '影' to "y", '册' to "c", '墙' to "q", '壁' to "b", '纸' to "z",
        '签' to "q", '账' to "z", '票' to "p", '券' to "q", '码' to "m",
        '证' to "z", '件' to "j", '稿' to "g", '档' to "d", '备' to "b",
        '忘' to "w", '录' to "l", '幕' to "m", '钉' to "d", '图' to "t",
        '企' to "q", '飞' to "f", '淘' to "t", '拼' to "p", '京' to "j",
        '闲' to "x", '鱼' to "y", '知' to "z", '乎' to "h", '豆' to "d",
        '瓣' to "b", '贴' to "t", '吧' to "b", '博' to "b", '音' to "y"
    )

    fun matches(text: String, query: String): Boolean {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return true
        if (text.contains(trimmed, ignoreCase = true)) return true

        val normalizedQuery = trimmed.lowercase(Locale.ROOT).filter { !it.isWhitespace() }
        if (normalizedQuery.isEmpty()) return true
        // 仅当查询全部为 ASCII 字母或数字时启用首字母匹配
        if (!normalizedQuery.all { it in 'a'..'z' || it in '0'..'9' }) return false

        val tokenOptions = extractInitialOptions(text)
        if (tokenOptions.size < normalizedQuery.length) return false

        // 匹配任意连续一段首字母（例如「我的相机」同时支持 "wdxj" 与 "xj"）
        val maxStart = tokenOptions.size - normalizedQuery.length
        for (start in 0..maxStart) {
            var matched = true
            for (offset in normalizedQuery.indices) {
                if (normalizedQuery[offset] !in tokenOptions[start + offset]) {
                    matched = false
                    break
                }
            }
            if (matched) return true
        }
        return false
    }

    /**
     * 提取字符串的首字母候选序列：每个元素代表对应汉字或英文词/驼峰段可能的首字母集合。
     */
    internal fun extractInitialOptions(text: String): List<String> {
        val result = ArrayList<String>(text.length)
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            when {
                isCjk(ch) -> {
                    val initials = chineseInitials(ch)
                    if (initials.isNotEmpty()) result.add(initials)
                    i++
                }
                ch.isLetter() -> {
                    // 英文单词：取首字母；若内部出现驼峰大写（如 WeChat / ScreenShot）也拆出首字母
                    val lower = ch.lowercaseChar()
                    result.add(lower.toString())
                    var prevUpper = ch.isUpperCase()
                    i++
                    while (i < text.length && text[i].isLetter() && !isCjk(text[i])) {
                        val c = text[i]
                        val curUpper = c.isUpperCase()
                        if (curUpper && !prevUpper) {
                            result.add(c.lowercaseChar().toString())
                        }
                        prevUpper = curUpper
                        i++
                    }
                }
                ch.isDigit() -> {
                    result.add(ch.toString())
                    i++
                }
                else -> i++
            }
        }
        return result
    }

    private fun isCjk(ch: Char): Boolean = ch in '一'..'鿿'

    internal fun chineseInitials(ch: Char): String {
        EXTRA_AND_POLYPHONIC[ch]?.let { return it }
        val charset = gbkCharset ?: return ""
        val bytes = ch.toString().toByteArray(charset)
        if (bytes.size != 2) return ""
        val area = (bytes[0].toInt() and 0xFF) - 0xA0
        val pos = (bytes[1].toInt() and 0xFF) - 0xA0
        val code = area * 100 + pos
        if (code < GBK_BOUNDARIES[0] || code >= GBK_BOUNDARIES[GBK_BOUNDARIES.lastIndex]) {
            return ""
        }
        for (idx in 0 until GBK_LETTERS.length) {
            if (code >= GBK_BOUNDARIES[idx] && code < GBK_BOUNDARIES[idx + 1]) {
                return GBK_LETTERS[idx].toString()
            }
        }
        return ""
    }
}
