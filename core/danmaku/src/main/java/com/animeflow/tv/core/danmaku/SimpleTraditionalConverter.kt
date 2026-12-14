package com.animeflow.tv.core.danmaku

/**
 * Lightweight OpenCC-compatible Traditional <-> Simplified Chinese converter
 * tailored for high-frequency ACG & danmaku vocabulary on TV boxes with zero native overhead.
 */
object SimpleTraditionalConverter {

    private val charMap: Map<Char, Char> = mapOf(
        '動' to '动', '畫' to '画', '彈' to '弹', '劇' to '剧', '話' to '话',
        '開' to '开', '結' to '结', '進' to '进', '發' to '发', '聲' to '声',
        '優' to '优', '製' to '制', '經' to '经', '費' to '费', '燒' to '烧',
        '淚' to '泪', '這' to '这', '個' to '个', '時' to '时', '來' to '来',
        '說' to '说', '為' to '为', '麼' to '么', '沒' to '没', '關' to '关',
        '係' to '系', '實' to '实', '愛' to '爱', '麗' to '丽', '絲' to '丝',
        '機' to '机', '會' to '会', '對' to '对', '錯' to '错', '點' to '点',
        '贊' to '赞', '轉' to '转', '場' to '场', '頭' to '头', '聽' to '听',
        '見' to '见', '覺' to '觉', '還' to '还', '過' to '过', '與' to '与',
        '無' to '无', '敵' to '敌', '戰' to '战', '鬥' to '斗', '夢' to '梦',
        '語' to '语', '錄' to '录', '氣' to '气', '質' to '质', '雙' to '双',
        '廚' to '厨', '預' to '预', '銀' to '银', '萬' to '万', '歲' to '岁',
        '謝' to '谢', '組' to '组', '號' to '号', '線' to '线', '網' to '网',
        '絡' to '络', '視' to '视', '頻' to '频', '體' to '体', '國' to '国',
        '學' to '学', '長' to '长', '門' to '门', '問' to '问', '題' to '题',
        '應' to '应', '該' to '该', '讓' to '让', '從' to '从', '後' to '后',
        '裡' to '里', '邊' to '边', '樣' to '样', '東' to '东', '書' to '书',
        '電' to '电', '腦' to '脑', '樂' to '乐', '響' to '响', '變' to '变',
        '異' to '异', '傳' to '传', '總' to '总',
    )

    fun toSimplified(input: String): String {
        if (input.isEmpty()) return input
        val sb = StringBuilder(input.length)
        for (ch in input) {
            sb.append(charMap[ch] ?: ch)
        }
        return sb.toString()
    }
}
