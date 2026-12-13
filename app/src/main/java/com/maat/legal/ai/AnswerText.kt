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
        return stripClarificationAsk(stripSelfIntro(lines.joinToString("\n").trim()))
    }

    /**
     * جملة تعريف المساعد بنفسه في أول الرد. سميرة طلبت رد مباشر من غير «أنا مساعد قانوني...»
     * (الجولة التالتة، البند ٥)، والتعليمة بتطلب نفس الحاجة؛ التنضيف ده بيمسك الحالة لو الموديل
     * كتبها برضه، فالرد مايوصلش للطالب بتعريف عن المساعد.
     *
     * The assistant introducing itself at the start of a reply. Samira asked for a direct answer with
     * no "I am a legal assistant..." (round three, item 5), and the instruction asks for the same;
     * this catches the case where the model writes it anyway, so no self-introduction reaches the student.
     */
    private val SELF_INTRO = Regex(
        "^\\s*(?:أنا|انا|بصفتي|بصفتى|كوني|كمساعد)\\s[^.!؟\\n]{0,160}?(?:مساعد|مساعدك)[^.!؟\\n]{0,160}[.!؟]?",
        RegexOption.IGNORE_CASE
    )

    /**
     * طلب إعادة صياغة السؤال في آخر الرد. لما السؤال مفهوم مفيش طلب زي ده (البندين ٥ و٩)، ولو
     * الموديل كتبه بيتشال، والرد بيفضل هو الإجابة.
     *
     * A request to rephrase the question at the end of a reply. When the question is clear there is no
     * such ask (items 5 and 9); if the model writes one it is dropped and the answer stays.
     */
    private val CLARIFY_ASK = Regex(
        "^(?:هل\\s+)?(?:يمكنك|ممكن|تقدر|ينفع|ممكن توضح|هل ممكن|أعد|اعد|أعيد|تعيد)\\b[^\\n]{0,120}" +
            "(?:توضيح|توضح|إعادة صياغة|اعادة صياغة|تعيد صياغة|تحدد سؤالك|سؤالك|تكتب سؤالك)[^\\n]{0,80}[.!؟]?\\s*$",
        RegexOption.IGNORE_CASE
    )

    /** بيشيل تعريف المساعد من أول الرد لو موجود. / Drops the assistant's self-introduction from the top. */
    fun stripSelfIntro(text: String): String {
        val m = SELF_INTRO.find(text) ?: return text
        if (m.range.first != 0) return text
        val rest = text.substring(m.range.last + 1).trimStart(' ', '\n', '،', ',')
        // الرد اللي ما بقاش فيه كلام مايتشالش كله: لو مفيش غير التعريف بنرجّع النص زي ما هو.
        // A reply with nothing left is not emptied: when the introduction is all there is, it stays.
        return if (rest.isBlank()) text else rest
    }

    /** بيشيل طلب إعادة الصياغة من آخر الرد لو موجود. / Drops a rephrase request from the end. */
    fun stripClarificationAsk(text: String): String {
        val parts = text.split("\n")
        val last = parts.lastOrNull()?.trim().orEmpty()
        if (last.isEmpty() || !CLARIFY_ASK.containsMatchIn(last)) return text
        val kept = parts.dropLast(1).joinToString("\n").trim()
        // لو ده كان الرد كله، مفيش إجابة تتساب، فالنص بيرجع زي ما هو.
        // If that was the whole reply there is no answer to keep, so the text comes back as it is.
        return if (kept.isBlank()) text else kept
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
