package com.maat.legal.update

/**
 * ملاحظات الإصدار كما تُقرأ في شاشة سؤال التحديث: نص عادي، بلا ماركداون ولا رموز تنسيق، ومقسّم
 * فقرات قصيرة، وبالجديد والإصلاحات بس.
 *
 * الملاحظات بتيجي من صفحة الإصدار على GitHub مكتوبة بماركداون: عنوان المستند بـ`#`، وأقسام بـ`##`،
 * وبنود بـ`-`، وتغميق بـ`**`، وروابط على شكل `[نص](رابط)`. اللي بيتقال للمستخدم هو الكلام نفسه: علامات
 * التنسيق بتتشال، وكل بند بيبقى فقرة لوحده، والروابط بتفضل بنصها من غير العنوان، والفقرة الطويلة
 * بتتقسم عند نهاية الجملة.
 *
 * وحاجتين مابيتقالوش في التطبيق أصلًا: عنوان المستند، لأنه بيكرر رقم البناء (زي «· v50») والشاشة
 * بتقول رقم النسخة بنفسها؛ والأقسام اللي مالهاش معنى جوه التطبيق — طريقة التثبيت من الصفحة، والبصمة،
 * والمتطلبات — لأن التطبيق هو اللي بينزّل ويثبّت. ولو الإصدار مش ناشر غير الأقسام دي، الشاشة بتعرض
 * اللي موجود بدل ما تفضل فاضية.
 *
 * The release notes as they are read on the update question screen: plain text with no Markdown and no
 * formatting marks, split into short paragraphs, and carrying only what is new and what was fixed.
 *
 * The notes come from the GitHub release page written in Markdown: a document title with `#`, sections
 * with `##`, bullets with `-`, bold with `**`, and links as `[text](url)`. What the user is told is the
 * words themselves: the formatting marks are removed, each bullet becomes its own paragraph, a link
 * keeps its text and drops its address, and a long paragraph is split at a sentence end.
 *
 * Two things are never said inside the app: the document title, because it repeats the build number
 * (such as "· v50") while the screen says the version name itself; and the sections that mean nothing
 * inside the app — how to install the file from the page, the fingerprint, and the requirements —
 * because the app is what downloads and installs. When a release publishes nothing but those sections,
 * the screen shows what there is instead of staying empty.
 */
object ReleaseNotes {

    /**
     * أطول فقرة بتتعرض. أطول من كده بتتقسم عند نهاية الجملة، لأن الفقرة الطويلة بتتقرأ مرة واحدة
     * وبتبقى صعبة على اللي بيسمع.
     *
     * The longest paragraph shown. Anything longer is split at a sentence end, because one long
     * paragraph is read in a single breath and is hard to follow for someone listening.
     */
    const val MAX_PARAGRAPH = 240

    /**
     * عناوين الأقسام اللي مالهاش لازمة في التطبيق: طريقة التثبيت، والبصمة، والمتطلبات. اللي بعد أول
     * عنوان منها بيتشال.
     *
     * The section headings that have no place in the app: how to install, the fingerprint, and the
     * requirements. What comes after the first of them is dropped.
     */
    private val NOT_FOR_THE_APP = listOf(
        "التثبيت", "التحميل", "التنزيل", "البصمة", "المتطلبات",
        "install", "installation", "download", "fingerprint", "checksum", "requirements"
    )

    private val IMAGE = Regex("""!\[[^\]]*]\([^)]*\)""")
    private val LINK = Regex("""\[([^\]]*)]\([^)]*\)""")
    private val HTML_TAG = Regex("<[^>]+>")
    private val FENCE = Regex("^```.*$")
    private val RULE = Regex("^[-*_]{3,}$")
    /** عنوان المستند: `#` واحدة وبعدها مسافة. / The document title: one `#` and a space. */
    private val TITLE = Regex("^#\\s+")
    private val HEADING = Regex("^#{1,6}\\s*")
    private val QUOTE = Regex("^>+\\s*")
    private val BULLET = Regex("^[-*+]\\s+")
    private val NUMBERED = Regex("^\\d+[.)]\\s+")
    private val EMPHASIS = Regex("[*_~`]")
    private val SPACES = Regex("\\s{2,}")
    private val SENTENCE = Regex("(?<=[.؟!])\\s+")

    /**
     * الفقرات الجاهزة للعرض، أو قائمة فاضية لما مفيش ملاحظات خالص (فالشاشة تقول إن التفاصيل مش
     * متاحة وتشتغل عادي).
     *
     * The paragraphs ready to show, or an empty list when there are no notes at all (so the screen
     * says the details are unavailable and keeps working).
     */
    fun paragraphs(raw: String): List<String> {
        val changes = read(raw, changesOnly = true)
        return if (changes.isEmpty()) read(raw, changesOnly = false) else changes
    }

    /**
     * قراءة النص فقرات. [changesOnly] بتوقف عند أول قسم مالوش لازمة في التطبيق، وعنوان المستند
     * بيتشال في الحالتين.
     *
     * Reading the text into paragraphs. [changesOnly] stops at the first section that has no place in
     * the app, and the document title is dropped either way.
     */
    private fun read(raw: String, changesOnly: Boolean): List<String> {
        val lines = raw.replace("\r\n", "\n").replace('\r', '\n').split('\n').map { it.trim() }
        val kept = if (changesOnly) lines.takeWhile { !stopsHere(it) } else lines
        val out = ArrayList<String>()
        val plain = StringBuilder()
        for (line in kept) {
            val text = clean(line)
            when {
                // سطر مالهوش كلام بيقفل الفقرة اللي قبله بدل ما يبقى فقرة.
                // A line with no words closes the paragraph before it instead of being one.
                wordless(line, text) -> flush(out, plain)
                ownParagraph(line) -> {
                    flush(out, plain)
                    out.addAll(short(text))
                }
                else -> {
                    if (plain.isNotEmpty()) plain.append(' ')
                    plain.append(text)
                }
            }
        }
        flush(out, plain)
        return out
    }

    /** أول قسم مالوش لازمة في التطبيق: القراءة بتقف عنده، واللي بعده مابيتعرضش. */
    /** The first section that has no place in the app: reading stops there, and what follows is not shown. */
    private fun stopsHere(line: String): Boolean =
        HEADING.containsMatchIn(line) && notForTheApp(clean(line))

    /** سطر مالهوش كلام: علامة تنسيق لوحدها، أو عنوان المستند، أو نص فاضي بعد التنضيف. */
    /** A line with no words: a formatting mark on its own, the document title, or nothing left after cleaning. */
    private fun wordless(line: String, text: String): Boolean =
        isMark(line) || TITLE.containsMatchIn(line) || text.isBlank()

    /** سطر علامة لوحده: فاضي، أو سياج كود، أو خط فاصل. / A mark on its own: empty, a code fence, or a rule. */
    private fun isMark(line: String): Boolean =
        line.isEmpty() || FENCE.matches(line) || RULE.matches(line)

    /** عنوان قسم مالوش لازمة جوه التطبيق. / A section heading that has no place inside the app. */
    private fun notForTheApp(text: String): Boolean =
        NOT_FOR_THE_APP.any { it.equals(text.trim(), ignoreCase = true) }

    /** بند أو عنوان: بيقف لوحده، والسطور اللي بعده مابتتلزقش فيه. */
    /** A bullet or a heading: it stands alone, and the lines after it are not glued onto it. */
    private fun ownParagraph(line: String): Boolean =
        HEADING.containsMatchIn(line) || QUOTE.containsMatchIn(line) ||
            BULLET.containsMatchIn(line) || NUMBERED.containsMatchIn(line)

    /** السطر بعد شيل علامات الماركداون منه. / The line with its Markdown marks taken off. */
    private fun clean(line: String): String {
        var text = line
        text = HEADING.replace(text, "")
        text = QUOTE.replace(text, "")
        text = BULLET.replace(text, "")
        text = NUMBERED.replace(text, "")
        text = IMAGE.replace(text, "")
        text = LINK.replace(text) { it.groupValues[1] }
        text = HTML_TAG.replace(text, "")
        text = EMPHASIS.replace(text, "")
        text = SPACES.replace(text, " ")
        return text.trim().trim('-', '*', '#', '>').trim()
    }

    /** ضم السطور المتراكمة كفقرة واحدة، وتفريغها. / Adding the accumulated lines as one paragraph, then clearing them. */
    private fun flush(out: MutableList<String>, pending: StringBuilder) {
        val text = pending.toString().trim()
        pending.setLength(0)
        if (text.isNotEmpty()) out.addAll(short(text))
    }

    /** تقسيم فقرة طويلة عند نهاية الجملة لحد ما كل جزء يبقى قصير. */
    /** Splitting a long paragraph at sentence ends until every part is short. */
    private fun short(text: String): List<String> {
        if (text.length <= MAX_PARAGRAPH) return listOf(text)
        val out = ArrayList<String>()
        val current = StringBuilder()
        for (sentence in SENTENCE.split(text).map { it.trim() }.filter { it.isNotEmpty() }) {
            if (sentence.length > MAX_PARAGRAPH) {
                if (current.isNotEmpty()) {
                    out.add(current.toString())
                    current.setLength(0)
                }
                out.addAll(chop(sentence))
            } else {
                if (current.isNotEmpty() && current.length + 1 + sentence.length > MAX_PARAGRAPH) {
                    out.add(current.toString())
                    current.setLength(0)
                }
                if (current.isNotEmpty()) current.append(' ')
                current.append(sentence)
            }
        }
        if (current.isNotEmpty()) out.add(current.toString())
        return out
    }

    /** جملة واحدة أطول من الحد: بتتقسم عند أقرب مسافة قبل الحد. */
    /** One sentence longer than the limit: split at the nearest space before it. */
    private fun chop(text: String): List<String> {
        val out = ArrayList<String>()
        var rest = text.trim()
        while (rest.length > MAX_PARAGRAPH) {
            val at = rest.lastIndexOf(' ', MAX_PARAGRAPH).takeIf { it > 0 } ?: MAX_PARAGRAPH
            out.add(rest.substring(0, at).trim())
            rest = rest.substring(at).trim()
        }
        if (rest.isNotEmpty()) out.add(rest)
        return out
    }
}
