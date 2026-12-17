package com.maat.legal

/**
 * بوابة تغطية الدليل، منفصلة عن قراءة الملفات عشان تتختبر لوحدها على شجرة صغيرة.
 *
 * القاعدة: كل شاشة في التطبيق لها شرح في السجل، وكل موضوع في السجل يشير إلى شاشة موجودة، وكل مفتاح
 * نص يستخدمه الدليل موجود في موارد النصوص، وكل نص عربي في الدليل خالٍ من الحروف اللاتينية، والجولة
 * بين أربع وست شاشات. أي واحدة من دول تخالف تُفشل التشغيل.
 *
 * The guide-coverage gate, kept away from the file reads so it can be tested on its own with a small
 * tree. The rule: every screen in the app has an explanation in the registry, every topic points at
 * a screen that exists, every string key the guide uses is in the string resources, every Arabic
 * guide string is free of Latin letters, and the tour is between four and six screens. Any breach
 * fails the run.
 *
 * الحد اللي لازم يبقى مكتوب: البوابة تثبت التغطية والأسماء، مش إن الطريق قابل للتنفيذ. مسار مكتوب
 * صح بأسماء أزرار موجودة قد يكون مستحيلًا على الجهاز لو التنقل اتغيّر؛ وده بيتثبت بتجربة قارئ شاشة
 * على تليفون حقيقي على نفس البناء، مش هنا.
 *
 * The limit that has to be written down: the gate proves coverage and names, not that a path can be
 * walked. A path written with real button names can still be impossible on the device if navigation
 * moved; that is proven by a screen-reader run on a real phone against the same build, not here.
 */
object GuideCoverage {

    /** الشاشات كما يعرفها السجل: أسماؤها، وما تغطيه المواضيع، والمحجوز والمعفى. */
    /** The screens as the registry knows them: their names, what the topics cover, reserved and exempt. */
    data class Screens(
        /** اسم النشاط أو المدخل ← اسم الشاشة في السجل. / Surface name to screen id. */
        val surfaces: Map<String, String>,
        /** مفتاح بند القائمة ← اسم الشاشة. / Menu row key to screen id. */
        val drawerRows: Map<String, String>,
        /** الشاشات اللي مواضيع السجل بتشرحها. / Screens the registry's topics explain. */
        val covered: Set<String>,
        /** شاشات محجوزة لميزة لم تُقرَّر. / Screens reserved for an unsettled feature. */
        val reserved: Set<String>,
        /** شاشات معفاة بسبب مكتوب. / Screens exempt with a written reason. */
        val exempt: Set<String>,
        /** كل أسماء الشاشات في السجل. / Every screen id in the registry. */
        val known: Set<String>
    )

    /**
     * الجولة كما يعرفها السجل: حدودها، ونصوص أزرارها هي (تخطي، وسابق، وتالي، وإنهاء، ورقم خطوة،
     * وإعلانها)، فالشاشات اللي بتُشرح مش هي بس اللي بتُفحص.
     *
     * The tour as the registry knows it: its bounds, and the texts of its own controls (skip, previous,
     * next, finish, step counter and announcement), so it is not only the explained screens that are
     * checked.
     */
    data class Tour(val pages: Int, val min: Int, val max: Int, val chrome: List<String>)

    /** الملفات التي تُقرأ: كود التطبيق، والبيان، والقائمة، والنصوص. */
    /** The files read: the app's code, the manifest, the menu and the strings. */
    data class Files(
        val appSource: String,
        val manifest: String,
        val menu: String,
        val stringsXml: String
    )

    /** ما تدخله البوابة. / What the gate is given. */
    data class Input(val screens: Screens, val tour: Tour, val files: Files)

    /** نتيجة الفحص: كل قائمة لازم تفضل فاضية. / The scan's result: every list has to stay empty. */
    data class Report(
        val uncoveredScreens: List<String>,
        val unknownScreens: List<String>,
        val unknownSurfaces: List<String>,
        val staleSurfaces: List<String>,
        val unknownRows: List<String>,
        val staleRows: List<String>,
        val missingText: List<String>,
        val orphanText: List<String>,
        val latinText: List<String>,
        val tourProblems: List<String>
    ) {
        val passed: Boolean
            get() = uncoveredScreens.isEmpty() && unknownScreens.isEmpty() &&
                unknownSurfaces.isEmpty() && staleSurfaces.isEmpty() &&
                unknownRows.isEmpty() && staleRows.isEmpty() && missingText.isEmpty() &&
                orphanText.isEmpty() && latinText.isEmpty() && tourProblems.isEmpty()
    }

    /**
     * مفاتيح القائمة التي ليست بنودًا: عنوان الحساب، ووسم «الحالي»، وسطر «باقي القائمة».
     * Menu keys that are not rows: the account line, the "current" tag, and the "rest of the list" row.
     */
    private val NOT_ROWS = setOf(
        "drawer_current",
        "drawer_current_line",
        "drawer_account_desc",
        "drawer_no_name"
    )

    /**
     * الكلمات اللاتينية المسموحة داخل نص عربي: اسم زر كما هو في التطبيق، وكلمات نوع الكود التي
     * يطلبها الحقل نفسه. أي حرف لاتيني غيرها يُفشل الفحص.
     *
     * The Latin words allowed inside an Arabic string: a button's own name, and the code-type words
     * the field itself asks for. Any other Latin letter fails the check.
     */
    private val ALLOWED_LATIN = listOf("PDF", "student", "teacher", "graduate")

    /** كل نشاط في البيان باسمه. / Every activity in the manifest, by its name. */
    private val ACTIVITY = Regex("android:name=\"\\.(?:ui\\.)?([A-Za-z0-9_]+Activity)\"")

    /** مفتاح نص مستخدم في الكود. / A string key used in the code. */
    private val USED_KEY = Regex("R\\.string\\.(guide_[A-Za-z0-9_]+)")

    /** مفتاح نص في ملف النصوص. / A string key in the strings file. */
    private val STRING = Regex(
        "<string name=\"(guide_[A-Za-z0-9_]+)\"[^>]*>(.*?)</string>",
        RegexOption.DOT_MATCHES_ALL
    )

    /** صيغة تنسيق، وهي مش نص لاتيني. / A format specifier, which is not Latin text. */
    private val FORMAT = Regex("%(\\d+\\$)?[a-zA-Z]")

    fun report(input: Input): Report {
        val activities = ACTIVITY.findAll(input.files.manifest).map { it.groupValues[1] }.toSet()
        val menuKeys = Regex("R\\.string\\.([A-Za-z0-9_]+)").findAll(input.files.menu)
            .map { it.groupValues[1] }.toSet()
        val drawerInMenu = menuKeys.filter { it.startsWith("drawer_") && it !in NOT_ROWS }.toSet()
        val used = USED_KEY.findAll(input.files.appSource).map { it.groupValues[1] }.toSet()
        val strings = STRING.findAll(input.files.stringsXml)
            .associate { it.groupValues[1] to unescape(it.groupValues[2]) }

        val screens = input.screens
        val explained = screens.covered + screens.reserved + screens.exempt

        return Report(
            uncoveredScreens = (screens.known - explained).sorted(),
            unknownScreens = (screens.covered - screens.known).sorted(),
            unknownSurfaces = (activities - screens.surfaces.keys).sorted(),
            staleSurfaces = screens.surfaces.keys
                .filter { it.endsWith("Activity") && it !in activities }.sorted(),
            unknownRows = (drawerInMenu - screens.drawerRows.keys).sorted(),
            staleRows = screens.drawerRows.keys.filter { it !in menuKeys }.sorted(),
            missingText = (used - strings.keys).sorted(),
            orphanText = (strings.keys - used).sorted(),
            latinText = strings.filterValues { hasLatin(it) }.keys.sorted(),
            tourProblems = tourProblems(input.tour, strings.keys)
        )
    }

    /** مشاكل الجولة: عددها خارج الحدود، أو مفتاح من مفاتيحها ناقص. */
    /** The tour's problems: its count is outside the bounds, or one of its keys is missing. */
    private fun tourProblems(tour: Tour, keys: Set<String>): List<String> {
        val problems = ArrayList<String>()
        if (tour.pages < tour.min || tour.pages > tour.max) {
            problems += "عدد شاشات الجولة ${tour.pages}، والمسموح من ${tour.min} إلى ${tour.max}"
        }
        val missing = tour.chrome.filter { it !in keys }
        if (missing.isNotEmpty()) problems += "مفاتيح جولة ناقصة: " + missing.joinToString("، ")
        return problems
    }

    /** هل في النص حروف لاتينية بعد شيل صيغ التنسيق والكلمات المسموحة. */
    /** Latin letters left after removing format specifiers and the allowed words. */
    fun hasLatin(text: String): Boolean {
        var rest = FORMAT.replace(text, "")
        for (word in ALLOWED_LATIN) rest = rest.replace(word, "")
        return Regex("[A-Za-z]").containsMatchIn(rest)
    }

    /** فك ترميز XML البسيط، عشان الحروف ما تتقراش غلط في الفحص. */
    /** The simple XML unescape, so letters are not misread by the check. */
    fun unescape(text: String): String = text
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
}
