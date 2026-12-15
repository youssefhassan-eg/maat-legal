package com.maat.legal

/**
 * منطق بوابة تغطية الشاشات، منفصل عن قراءة الملفات عشان يتختبر لوحده على شجرة صغيرة.
 *
 * القاعدة: كل شاشة كومبوز لازم تكون مفتوحة في فحص إتاحة — بالاسم جوه `setContent` في ملف البوابة،
 * أو عن طريق المضيف اللي بيركّبها لما يكون المضيف ده نفسه بيتفتح في `TalkBackTest`. وكل كومبوزابل
 * في الموديول لازم يكون واحد من اتنين: شاشة، أو مكوّن مسجّل في قايمة المكوّنات. اللي بيتفرّق بالاسم،
 * لأن مفيش أي فرق تاني ممكن يتشاف من الكود.
 *
 * The screen-coverage gate's logic, kept away from the file reads so it can be tested on its own with
 * a small tree. Every Compose screen has to be opened in an accessibility check: by name inside a
 * `setContent` in the gate file, or through the host that composes it when that host is itself opened
 * in `TalkBackTest`. And every composable in the module has to be one of two things: a screen, or a
 * component registered in the parts list. The name is what tells them apart, because nothing else in
 * the code can.
 *
 * الحد اللي لازم يبقى مكتوب: البوابة بتثبت إن الشاشة **بتتفتح في مكان**، مش إن المكان ده بيتنفذ أصلًا.
 * جذر تركيب ميت في مضيف (`fun neverCalled() { setContent { BetaScreen("x") } }`) لسه بيعدّي، ومضيف
 * مسجّل في `TalkBackTest` بس مش بيتنفذ في الـCI لسه بيعدّي. ده حد مقبول، ومكتوب هنا عشان محدش
 * يفتكره إثبات أقوى من كده.
 *
 * The limit that has to be written down: the gate proves a screen **is opened somewhere**, not that the
 * place it is opened in ever runs. A dead composition root in a host
 * (`fun neverCalled() { setContent { BetaScreen("x") } }`) still passes, and so does a host registered
 * in `TalkBackTest` that CI never executes. That is an accepted limit, written here so nobody takes the
 * gate for a stronger proof than it is.
 */
object ScreenCoverage {

    /** ملف البوابة نفسه. / The gate test's own path. */
    const val GATE = "src/test/java/com/maat/legal/AccessibilityGateTest.kt"

    /** تست TalkBack اللي بيفتح الأنشطة. / The TalkBack test that launches the hosts. */
    const val TALK_BACK = "src/test/java/com/maat/legal/TalkBackTest.kt"

    /** جذر كود التطبيق اللي بيتفحص كله. / The root of the app code that gets scanned. */
    private const val MAIN = "src/main/java/com/maat/legal/"

    /** نتيجة الفحص: كل قايمة لازم تفضل فاضية. / The scan's result: every list has to stay empty. */
    data class Report(
        val screens: List<String>,
        val uncovered: List<String>,
        val stale: List<String>,
        val unknownInList: List<String>,
        val unclassified: List<String>,
        val staleParts: List<String>
    ) {
        val passed: Boolean
            get() = uncovered.isEmpty() && stale.isEmpty() && unknownInList.isEmpty() &&
                unclassified.isEmpty() && staleParts.isEmpty()
    }

    /** المسار من غير `app/`، عشان يشتغل من جذر الريبو ومن جذر الموديول. */
    /** The path without `app/`, so it works from the repo root and from the module root. */
    fun key(path: String): String = if (path.startsWith("app/")) path.substring(4) else path

    private fun isHost(path: String): Boolean {
        val name = key(path).substringAfterLast('/')
        if (!name.endsWith(".kt")) return false
        val stem = name.dropLast(3)
        return stem.endsWith("Activity") || stem.endsWith("Fragment")
    }

    private fun isAppFile(path: String): Boolean {
        val k = key(path)
        return k.startsWith(MAIN) && k.endsWith(".kt")
    }

    private fun hostName(path: String): String = key(path).substringAfterLast('/').dropLast(3)

    /**
     * الكود من غير كومنتات ولا نصوص: الاسم في كومنت أو في سترينج مش بيتحسب شاشة مفتوحة. بيتمشى على
     * الملف مرة واحدة، فالطول بيفضل زي ما هو والأقواس بتفضل في مكانها.
     *
     * The code without comments or text: a name in a comment or in a string does not count as an
     * opened screen. It walks the file once, so the length stays the same and the braces stay put.
     */
    fun blank(text: String): String {
        val out = StringBuilder(text)
        val n = text.length
        var i = 0
        while (i < n) {
            val c = text[i]
            when {
                c == '/' && i + 1 < n && text[i + 1] == '/' -> {
                    val line = text.indexOf('\n', i)
                    val end = if (line < 0) n else line
                    wipe(out, i, end)
                    i = end
                }
                c == '/' && i + 1 < n && text[i + 1] == '*' -> {
                    val close = text.indexOf("*/", i + 2)
                    val end = if (close < 0) n else close + 2
                    wipe(out, i, end)
                    i = end
                }
                c == '"' && i + 2 < n && text.startsWith("\"\"\"", i) -> {
                    val close = text.indexOf("\"\"\"", i + 3)
                    val end = if (close < 0) n else close + 3
                    wipe(out, i, end)
                    i = end
                }
                c == '"' -> {
                    var j = i + 1
                    while (j < n) {
                        if (text[j] == '\\') {
                            j += 2
                            continue
                        }
                        if (text[j] == '"') {
                            j += 1
                            break
                        }
                        j += 1
                    }
                    val end = if (j > n) n else j
                    wipe(out, i, end)
                    i = end
                }
                c == '\'' -> {
                    var j = i + 1
                    while (j < n && text[j] != '\'') {
                        if (text[j] == '\\') j += 1
                        j += 1
                    }
                    if (j < n && j - i <= 3) {
                        wipe(out, i, j + 1)
                        i = j + 1
                    } else {
                        i += 1
                    }
                }
                else -> i += 1
            }
        }
        return out.toString()
    }

    private fun wipe(out: StringBuilder, from: Int, to: Int) {
        var k = from
        val end = minOf(to, out.length)
        while (k < end) {
            out.setCharAt(k, ' ')
            k++
        }
    }

    /** موضع القوس اللي بيقفل اللي فتحه `open`. / The index of the brace that closes the one at `open`. */
    private fun closing(code: String, open: Int): Int {
        var depth = 0
        var i = open
        while (i < code.length) {
            if (code[i] == '{') depth++
            if (code[i] == '}') {
                depth--
                if (depth == 0) return i
            }
            i++
        }
        return -1
    }

    /** كل الكومبوزابلز اللي الملف بيعرّفها، بالـ`@Composable` اللي قبلها. */
    /** Every composable the file declares, by the `@Composable` in front of it. */
    fun composablesIn(code: String): List<String> {
        val names = ArrayList<String>()
        // الـ`@Composable` لازم يكون في أول سطر: كبرامتر (`content: @Composable () -> Unit`) مش بيعلّم
        // الدالة اللي بعده.
        // The `@Composable` has to start the line: as a parameter type (`content: @Composable () -> Unit`)
        // it does not mark the function that follows.
        val marker = Regex("(?m)^\\s*@Composable")
        val funName = Regex("""fun\s+(?:[\w.]+\.)?(\w+)\s*\(""")
        var from = 0
        while (true) {
            val at = marker.find(code, from) ?: break
            val fn = funName.find(code, at.range.last + 1) ?: break
            names += fn.groupValues[1]
            from = fn.range.last + 1
        }
        return names
    }

    /** الشاشة بتبدأ بحرف كبير وتنتهي بـ`Screen`؛ `openMenuFromAnyScreen` مش شاشة. */
    /** A screen starts with a capital and ends in `Screen`; `openMenuFromAnyScreen` is not one. */
    fun isScreen(name: String): Boolean =
        name.isNotEmpty() && name.first().isUpperCase() && name.endsWith("Screen")

    /** هل الكود بينادي على الاسم ده؟ بحدود كلمة، عشان `CallScreen(` ماتتحسبش جوه `AddCallScreen(`. */
    /** Does the code call this name? On word boundaries, so `CallScreen(` is not counted inside `AddCallScreen(`. */
    fun called(code: String, name: String): Boolean =
        Regex("""(?<![A-Za-z0-9_])""" + Regex.escape(name) + """\s*\(""").containsMatchIn(code)

    /** هل الكود بيذكر الاسم ده؟ للـ`MainActivity::class` اللي مش نداء بدالة. */
    /** Does the code mention this name? For `MainActivity::class`, which is not a call. */
    fun mentions(code: String, name: String): Boolean =
        Regex("""(?<![A-Za-z0-9_])""" + Regex.escape(name) + """(?![A-Za-z0-9_])""").containsMatchIn(code)

    /** كل جسم دالة في الملف، للبحث عن اللي بتنادي `setContent`. */
    /** Every function body in the file, to find the ones that call `setContent`. */
    private fun funBodies(code: String): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        for (m in Regex("""fun\s+(?:[\w.]+\.)?(\w+)\s*\(""").findAll(code)) {
            var i = m.range.last
            var depth = 0
            while (i < code.length) {
                if (code[i] == '(') depth++
                if (code[i] == ')') {
                    depth--
                    if (depth == 0) break
                }
                i++
            }
            var j = i + 1
            while (j < code.length && code[j].isWhitespace()) j++
            if (j < code.length && code[j] == '{') {
                val end = closing(code, j)
                if (end > 0) out += m.groupValues[1] to code.substring(j + 1, end)
            }
        }
        return out
    }

    /**
     * جذور التركيب: `setContent`، وأي دالة جسمها بينادي `setContent` (زي `setScreenContent` في
     * BaseActivity). بتتطلع من الكود نفسه، فلو اتضاف غلاف جديد بيتلقط لوحده.
     *
     * The composition roots: `setContent`, plus any function whose body calls `setContent` (like
     * `setScreenContent` in BaseActivity). They come out of the code itself, so a new wrapper is
     * picked up on its own.
     */
    fun rootsOf(codes: Collection<String>): Set<String> {
        val roots = LinkedHashSet<String>()
        roots += "setContent"
        for (code in codes) {
            for ((name, body) in funBodies(code)) {
                if (mentions(body, "setContent")) roots += name
            }
        }
        return roots
    }

    /** أجسام اللامبدا اللي بتتبعت لجذور التركيب في الملف. / The lambda bodies handed to the composition roots. */
    fun rootBodies(code: String, roots: Set<String>): List<String> {
        val out = ArrayList<String>()
        for (root in roots) {
            var from = 0
            while (true) {
                val at = code.indexOf(root, from)
                if (at < 0) break
                val beforeOk = at == 0 || !(code[at - 1].isLetterOrDigit() || code[at - 1] == '_')
                if (!beforeOk) {
                    from = at + root.length
                    continue
                }
                var j = at + root.length
                while (j < code.length && code[j].isWhitespace()) j++
                if (j >= code.length || (code[j] != '(' && code[j] != '{')) {
                    from = j
                    continue
                }
                var k = j
                while (k < code.length && code[k] != '{') k++
                if (k >= code.length) break
                val end = closing(code, k)
                if (end < 0) {
                    from = k + 1
                    continue
                }
                out += code.substring(k + 1, end)
                from = end + 1
            }
        }
        return out
    }

    /**
     * الفحص كله على شجرة ملفات: مسار ← محتوى. `outsideTheGate` شاشات لسه بره البوابة بسبب،
     * و`parts` قايمة المكوّنات اللي مش شاشات.
     *
     * The whole check on a file tree: path to content. `outsideTheGate` holds screens still outside
     * the gate with a reason, and `parts` is the list of components that are not screens.
     */
    fun report(
        files: Map<String, String>,
        outsideTheGate: Map<String, String>,
        parts: Set<String>
    ): Report {
        val code = LinkedHashMap<String, String>()
        for ((path, text) in files) code[key(path)] = blank(text)
        val roots = rootsOf(code.values)

        val gateBodies = rootBodies(code[GATE] ?: "", roots)
        val talkBack = code[TALK_BACK] ?: ""

        val hostBodies = LinkedHashMap<String, List<String>>()
        for ((path, text) in code) {
            if (isHost(path)) hostBodies[path] = rootBodies(text, roots)
        }

        val screens = LinkedHashMap<String, String>()
        val declaredParts = LinkedHashSet<String>()
        for ((path, text) in code) {
            if (!isAppFile(path)) continue
            for (name in composablesIn(text)) {
                if (isScreen(name)) screens[name] = path else declaredParts += name
            }
        }

        val uncovered = ArrayList<String>()
        val stale = ArrayList<String>()
        for ((name, path) in screens) {
            val openedHere = gateBodies.any { called(it, name) }
            val openedThere = hostBodies.any { (host, bodies) ->
                mentions(talkBack, hostName(host) + "::class") && bodies.any { called(it, name) }
            }
            val covered = openedHere || openedThere
            val listed = outsideTheGate.containsKey(name)
            if (!covered && !listed) uncovered += name + " (" + path.substringAfterLast('/') + ")"
            if (covered && listed) stale += name + " (" + path.substringAfterLast('/') + ")"
        }

        return Report(
            screens = screens.keys.toList(),
            uncovered = uncovered,
            stale = stale,
            unknownInList = outsideTheGate.keys.filter { it !in screens },
            unclassified = declaredParts.filter { it !in parts },
            staleParts = parts.filter { it !in declaredParts }
        )
    }
}
