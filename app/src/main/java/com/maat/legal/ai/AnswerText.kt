package com.maat.legal.ai

/**
 * تنضيف الرد مرة واحدة قبل ما يتخزن في حالة الشاشة. النص اللي بيظهر هو نفسه اللي قارئ الشاشة بيقراه،
 * والمراجع والأرقام بتفضل زي ما هي.
 */
object AnswerText {

    private val RULE = Regex("^[-*_]{3,}$")
    private val LIST_MARKER = Regex("^(?:[-*+•]|\\d{1,3}[.)]|[\\u0660-\\u0669]{1,3}[.)])[ \\t]+")
    private val LINK = Regex("!?\\[([^\\]]*)]\\([^)]*\\)")
    private val ANGLE_URL = Regex("<(?:https?|mailto):[^>]*>", RegexOption.IGNORE_CASE)
    private val BARE_URL = Regex("https?://\\S+", RegexOption.IGNORE_CASE)
    private val INLINE_CODE = Regex("`+(.+?)`+")
    private val BOLD_ITALIC = Regex("\\*{3}(.+?)\\*{3}")
    private val BOLD = Regex("\\*{2}(.+?)\\*{2}|__(.+?)__")
    private val ITALIC = Regex("\\*(\\S(?:.*?\\S)?)\\*|_(\\S(?:.*?\\S)?)_")
    private val STRIKE = Regex("~~(.+?)~~")
    private val SPACES = Regex("[ \\t\\u00a0]{2,}")
    private val SENTENCE_BOUNDARY = Regex("(?<=[.!?؟؛])\\s+")
    private val DECORATIVE = Regex("[✨⭐🌟💡📌➡️✅❌☑✔☒◆◇★☆▪▫]+")
    private val TABLE_SEPARATOR = Regex(":?-{3,}:?")
    private val HEADING = Regex("^#{1,6}\\s*")
    private val BLOCKQUOTE = Regex("^(?:>\\s?)+")
    private const val MAX_PARAGRAPH_LENGTH = 600


    /**
     * بيتحول الماركداون لنص عادي. الفقرات وعناصر القوائم بتفضل مقروءة، والجدول بيتحول لعبارات
     * قصيرة فيها أسماء الأعمدة عشان قارئ الشاشة يوضح معنى كل قيمة.
     */
    fun clean(raw: String): String {
        if (raw.isEmpty()) return ""

        val sourceLines = raw.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        val lines = ArrayList<String>()
        var blankPending = false

        fun appendLine(value: String) {
            if (value.isEmpty()) {
                blankPending = lines.isNotEmpty()
                return
            }
            if (blankPending) {
                lines.add("")
                blankPending = false
            }
            lines.add(value)
        }

        var index = 0
        var inCodeBlock = false
        while (index < sourceLines.size) {
            val line = sourceLines[index]
            val trimmed = line.trim()
            if (trimmed.startsWith("```") || trimmed.startsWith("~~~")) {
                inCodeBlock = !inCodeBlock
                index++
            } else if (!inCodeBlock && index + 1 < sourceLines.size &&
                isTableStart(line, sourceLines[index + 1])
            ) {
                val headers = tableCells(line).map(::cleanInline)
                index += 2
                while (index < sourceLines.size && sourceLines[index].contains('|') && sourceLines[index].isNotBlank()) {
                    val row = tableCells(sourceLines[index])
                    appendLine(tableSentence(headers, row))
                    index++
                }
            } else {
                appendLine(cleanLine(line, inCodeBlock))
                index++
            }
        }

        val text = lines.joinToString("\n").trim()
        val withoutExtraPrompts = stripClarificationAsk(stripSelfIntro(text))
        return splitLongParagraphs(withoutExtraPrompts)
    }

    private fun splitLongParagraphs(text: String): String =
        text.split('\n').flatMap(::splitLongLine).joinToString("\n").trim()

    private fun splitLongLine(line: String): List<String> {
        if (line.isBlank() || line.length <= MAX_PARAGRAPH_LENGTH) return listOf(line)
        val sentences = SENTENCE_BOUNDARY.split(line)
        if (sentences.size < 2) return listOf(line)

        val paragraphs = ArrayList<String>()
        var paragraph = ""
        for (sentence in sentences) {
            val nextLength = paragraph.length + sentence.length + if (paragraph.isEmpty()) 0 else 1
            if (paragraph.isNotEmpty() && nextLength > MAX_PARAGRAPH_LENGTH) {
                paragraphs.add(paragraph)
                paragraphs.add("")
                paragraph = sentence
            } else {
                paragraph = if (paragraph.isEmpty()) sentence else "$paragraph $sentence"
            }
        }
        if (paragraph.isNotEmpty()) paragraphs.add(paragraph)
        return paragraphs
    }

    private fun isTableStart(header: String, separator: String): Boolean {
        val headerCells = tableCells(header)
        val separatorCells = tableCells(separator)
        return headerCells.size >= 2 && separatorCells.size == headerCells.size &&
            separatorCells.all { TABLE_SEPARATOR.matches(it.trim()) }
    }

    private fun tableCells(line: String): List<String> {
        val cells = ArrayList<String>()
        val cell = StringBuilder()
        var escaped = false
        for (character in line.trim()) {
            if (escaped) {
                cell.append(character)
                escaped = false
            } else if (character == '\\') {
                escaped = true
            } else if (character == '|') {
                cells.add(cell.toString().trim())
                cell.setLength(0)
            } else {
                cell.append(character)
            }
        }
        if (escaped) cell.append('\\')
        cells.add(cell.toString().trim())
        if (cells.size > 1 && cells.first().isEmpty()) cells.removeAt(0)
        if (cells.size > 1 && cells.last().isEmpty()) cells.removeAt(cells.lastIndex)
        return cells
    }

    private fun tableSentence(headers: List<String>, cells: List<String>): String {
        val fields = cells.mapIndexedNotNull { cellIndex, rawCell ->
            val value = cleanInline(rawCell)
            if (value.isBlank()) {
                null
            } else {
                val header = headers.getOrNull(cellIndex).orEmpty()
                if (header.isBlank()) value else "$header: $value"
            }
        }
        if (fields.isEmpty()) return ""
        val sentence = fields.joinToString("، ")
        return if (sentence.last() in ".!?؟؛") sentence else "$sentence."
    }

    private fun cleanLine(line: String, codeLine: Boolean): String {
        var text = line.trim()
        if (text.isEmpty()) return ""
        if (!codeLine) {
            if (RULE.matches(text)) return ""
            text = text.replace(HEADING, "")
            text = text.replace(BLOCKQUOTE, "")
            text = LIST_MARKER.replace(text, "")
        }
        return cleanInline(text)
    }

    private fun cleanInline(value: String): String {
        var text = value.trim()
        text = LINK.replace(text, "\$1")
        text = ANGLE_URL.replace(text, "")
        text = BARE_URL.replace(text, "")
        text = INLINE_CODE.replace(text, "\$1")
        text = BOLD_ITALIC.replace(text, "\$1")
        text = BOLD.replace(text) { match -> match.groups[1]?.value ?: match.groups[2]?.value.orEmpty() }
        text = ITALIC.replace(text) { match -> match.groups[1]?.value ?: match.groups[2]?.value.orEmpty() }
        text = STRIKE.replace(text, "\$1")
        text = text.replace("**", "").replace("__", "").replace("*", "").replace("`", "")
        text = text.replace('|', ' ')
        text = DECORATIVE.replace(text, " ")
        text = SPACES.replace(text, " ")
        return text.trim()
    }

    private val SELF_INTRO = Regex(
        "^\\s*(?:أنا|انا|بصفتي|بصفتى|كوني|كمساعد)\\s[^.!؟\\n]{0,160}?(?:مساعد|مساعدك)[^.!؟\\n]{0,160}[.!؟]?",
        RegexOption.IGNORE_CASE
    )

    /** بتشيل تعريف المساعد عن نفسه من أول الرد لو ظهر. */
    fun stripSelfIntro(text: String): String {
        val match = SELF_INTRO.find(text) ?: return text
        if (match.range.first != 0) return text
        val rest = text.substring(match.range.last + 1).trimStart(' ', '\n', '،', ',')
        return if (rest.isBlank()) text else rest
    }

    private val CLARIFY_ASK = Regex(
        "^(?:هل\\s+)?(?:يمكنك|ممكن|تقدر|ينفع|ممكن توضح|هل ممكن|أعد|اعد|أعيد|تعيد)\\b[^\\n]{0,120}" +
            "(?:توضيح|توضح|إعادة صياغة|اعادة صياغة|تعيد صياغة|تحدد سؤالك|سؤالك|تكتب سؤالك)[^\\n]{0,80}[.!؟]?\\s*$",
        RegexOption.IGNORE_CASE
    )

    /** بتشيل طلب توضيح السؤال من آخر الرد لو ظهر. */
    fun stripClarificationAsk(text: String): String {
        val parts = text.split("\n")
        val last = parts.lastOrNull()?.trim().orEmpty()
        if (last.isEmpty() || !CLARIFY_ASK.containsMatchIn(last)) return text
        val kept = parts.dropLast(1).joinToString("\n").trim()
        return if (kept.isBlank()) text else kept
    }
}
