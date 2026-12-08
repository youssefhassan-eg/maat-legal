package com.maat.legal.ai

/**
 * تنضيف ماركداون رد المساعد قبل ما يظهر على الشاشة وقبل ما يتقري: العناوين (`###`)، والتشديد (`**`)،
 * والخط الأفقي (`---`)، وعلامات القوايم (`-` و`*` و`1.`)، والاقتباس (`>`)، والباكتيك، واللينكات.
 * الكلمات بتفضل هي هي — اللي بيتشال الرموز اللي قارئ الشاشة كان هيقراها بصوتها («نجمة نجمة»).
 *
 * دالة واحدة في مكان واحد، وبتتنادى مرة واحدة لما الرد يوصل: النص المنضّف هو اللي بيتعرض وهو نفسه
 * اللي بيتقري، فمفيش نسختين من نفس الكلام.
 *
 * Cleaning the assistant's markdown before it is shown and before it is read aloud: heading marks
 * (`###`), emphasis (`**`), horizontal rules (`---`), list markers (`-`, `*`, `1.`), quotes (`>`),
 * backticks and links. The words stay exactly as they are; only the symbols go, because a screen
 * reader says "star star" out loud.
 *
 * One function in one place, called once when the reply arrives: the cleaned text is what is shown
 * and the same text is what is read, so the same words never exist in two versions.
 */
object AnswerText {

    /** سطر كامل من علامات الخط الأفقي: --- أو *** أو ___ (تلاتة أو أكتر). */
    /** A whole line of rule marks: --- or *** or ___ (three or more). */
    private val RULE = Regex("^[-*_]{3,}$")

    /** علامة قايمة في أول السطر: - أو * أو + أو • أو 1. أو ١. */
    /** A list marker at the start of a line: -, *, +, •, 1. or ١. */
    private val LIST_MARKER = Regex("^(?:[-*+•]|\\d{1,3}[.)]|[\\u0660-\\u0669]{1,3}[.)])\\s+")

    /** لينك ماركداون: النص بيفضل، والعنوان بيتشال. / A markdown link: the label stays, the address goes. */
    private val LINK = Regex("\\[([^\\]]*)]\\(([^)]*)\\)")

    /** لينك بين قوسين زاوية. / A link in angle brackets. */
    private val ANGLE_URL = Regex("<(?:https?|mailto):[^>]*>")

    /** عنوان موقع مكشوف: بيتشال لأنه بيتقري حرف حرف. / A bare address: dropped, it is read letter by letter. */
    private val BARE_URL = Regex("https?://\\S+")

    /** مسافات متكررة. / Runs of spaces. */
    private val SPACES = Regex("[ \\t]{2,}")

    /**
     * النص المنضّف. سطر واحد لكل فقرة أو بند، وسطر فاضي واحد على الأكتر بين فقرتين، ومفيش سطر فاضي
     * في الأول ولا في الآخر.
     *
     * The cleaned text: one line per paragraph or item, at most one blank line between two
     * paragraphs, and no blank line at either end.
     */
    fun clean(raw: String): String {
        if (raw.isEmpty()) return ""
        val lines = ArrayList<String>()
        var blankPending = false
        for (line in raw.replace("\r\n", "\n").replace('\r', '\n').split('\n')) {
            val cleaned = cleanLine(line)
            if (cleaned.isEmpty()) {
                blankPending = lines.isNotEmpty()
                continue
            }
            if (blankPending) {
                lines.add("")
                blankPending = false
            }
            lines.add(cleaned)
        }
        return lines.joinToString("\n").trim()
    }

    /** سطر واحد من غير رموزه. السطر اللي ملوش كلام بعد التنضيف بيرجع فاضي. */
    /** One line without its symbols. A line with no words left after cleaning comes back empty. */
    private fun cleanLine(line: String): String {
        var s = line.trim()
        if (s.isEmpty()) return ""
        // سطر الخط الأفقي كله رمز، فمالوش كلام يتقري.
        if (RULE.matches(s)) return ""
        // عناوين: ### في أول السطر.
        s = s.trimStart('#').trimStart()
        // اقتباس: > في أول السطر، وأكتر من واحد لو متكرر.
        while (s.startsWith(">")) s = s.substring(1).trimStart()
        // علامة القايمة: البند نفسه بيفضل.
        s = LIST_MARKER.replace(s, "")
        // اللينكات: النص بيفضل.
        s = LINK.replace(s, "\$1")
        s = ANGLE_URL.replace(s, "")
        s = BARE_URL.replace(s, "")
        // التشديد والباكتيك: ** و__ و` بيتشالوا، وبعدهم أي نجمة سايبة.
        s = s.replace("**", "").replace("__", "").replace("`", "")
        s = s.replace("*", "")
        // خط الجدول بيتحول مسافة، عشان الخلايا ما تلزقش في بعض.
        s = s.replace("|", " ")
        s = SPACES.replace(s, " ")
        return s.trim()
    }
}
