package com.maat.legal

import com.maat.legal.ai.AnswerText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * تنضيف ماركداون رد المساعد: الحالات دي مكتوبة على شكل الرد اللي رجع فعلًا من الـWorker
 * (عناوين `###`، وتشديد `**`، وسطر `---`، وقايمة مرقّمة وقايمة بنجمات) — الرد الحقيقي كان ٢١٥٤ حرف
 * بنفس الترتيب ده.
 *
 * Cleaning the assistant's markdown: these cases are written in the shape of the reply the Worker
 * actually returned (### headings, ** emphasis, a --- rule, a numbered list and a starred list) — the
 * real reply was 2,154 characters laid out exactly like this.
 */
class AnswerTextTest {

    /** مقتطف من الرد الحقيقي زي ما رجع بالحرف. / An excerpt of the real reply, exactly as it came. */
    private val realReply = """
        طبقاً للقانون المدني المصري، يُعرّف عقد البيع بأنه: "عقد يلتزم به البائع أن ينقل للمشتري ملكية شيء أو حقاً مالياً آخر في مقابل ثمن نقدي".

        لكي يكون عقد البيع **صحيحاً ونافذاً ومنتجاً لآثاره القانونية**، يجب أن تتوافر فيه **أركان العقد العامة** (التي تقوم عليها أي عقد)، بالإضافة إلى **شروط خاصة** تتعلق بمحل العقد والثمن.

        وفيما يلي شرح مختصر لهذه الشروط:

        ---

        ### أولاً: الأركان العامة للعقد (الأهلية، الرضا، المحل، السبب)

        1. **الرضا (التطابق بين الإيجاب والقبول):**
           * يجب أن يوافق البائع على البيع ويوافق المشتري على الشراء والثمن، وأن يخلو هذا الرضا من عيوب الإرادة (كالغلظ أو الإكراه أو التدليس أو الاستغلال).
    """.trimIndent()

    private val cleanedReply = """
        طبقاً للقانون المدني المصري، يُعرّف عقد البيع بأنه: "عقد يلتزم به البائع أن ينقل للمشتري ملكية شيء أو حقاً مالياً آخر في مقابل ثمن نقدي".

        لكي يكون عقد البيع صحيحاً ونافذاً ومنتجاً لآثاره القانونية، يجب أن تتوافر فيه أركان العقد العامة (التي تقوم عليها أي عقد)، بالإضافة إلى شروط خاصة تتعلق بمحل العقد والثمن.

        وفيما يلي شرح مختصر لهذه الشروط:

        أولاً: الأركان العامة للعقد (الأهلية، الرضا، المحل، السبب)

        الرضا (التطابق بين الإيجاب والقبول):
        يجب أن يوافق البائع على البيع ويوافق المشتري على الشراء والثمن، وأن يخلو هذا الرضا من عيوب الإرادة (كالغلظ أو الإكراه أو التدليس أو الاستغلال).
    """.trimIndent()

    @Test fun theRealReplyComesOutPlain() {
        assertEquals(cleanedReply, AnswerText.clean(realReply))
    }

    @Test fun noMarkdownSymbolIsLeftForTheReaderToSay() {
        val out = AnswerText.clean(realReply)
        for (symbol in listOf("#", "*", "`", "---", "|")) {
            assertTrue("the symbol $symbol is still there", !out.contains(symbol))
        }
        // الكلام نفسه ما اتغيرش: أول كلمة وآخر كلمة زي ما هما.
        // The words themselves did not change: the first and last word are the same.
        assertTrue(out.startsWith("طبقاً للقانون المدني المصري"))
        assertTrue(out.endsWith("التدليس أو الاستغلال)."))
    }

    @Test fun aHeadingIsJustItsText() {
        assertEquals("أولاً: الأركان", AnswerText.clean("### أولاً: الأركان"))
        assertEquals("بند", AnswerText.clean("## بند"))
        assertEquals("بند", AnswerText.clean("#بند"))
    }

    @Test fun emphasisMarksGoAndTheWordsStay() {
        assertEquals("الرضا شرط", AnswerText.clean("**الرضا** شرط"))
        assertEquals("الرضا شرط", AnswerText.clean("__الرضا__ شرط"))
        assertEquals("نص", AnswerText.clean("`نص`"))
    }

    @Test fun aRuleLineGoesAwayEntirely() {
        assertEquals("", AnswerText.clean("---"))
        assertEquals("", AnswerText.clean("***"))
        assertEquals("", AnswerText.clean("___"))
        // وسطر فاضي مكانه ما يتكررش: فقرة واحدة فاضية بين الاتنين.
        // And the empty line it leaves does not pile up: one blank between the two.
        assertEquals("قبل\n\nبعد", AnswerText.clean("قبل\n\n---\n\nبعد"))
    }

    @Test fun listMarkersGoAndTheItemsStay() {
        assertEquals("الرضا\nالأهلية\nالمحل", AnswerText.clean("- الرضا\n- الأهلية\n- المحل"))
        assertEquals("الرضا\nالأهلية", AnswerText.clean("1. الرضا\n2. الأهلية"))
        assertEquals("الرضا\nالأهلية", AnswerText.clean("١. الرضا\n٢. الأهلية"))
        assertEquals("الرضا", AnswerText.clean("   * الرضا"))
        assertEquals("الرضا", AnswerText.clean("• الرضا"))
    }

    @Test fun linksKeepTheirLabelAndDropTheirAddress() {
        assertEquals("المادة ١٤ من قانون العقوبات", AnswerText.clean("[المادة ١٤](https://example.com/a) من قانون العقوبات"))
        assertEquals("من هنا", AnswerText.clean("من <https://example.com/a> هنا"))
        assertEquals("من هنا", AnswerText.clean("من https://example.com/a هنا"))
    }

    @Test fun tablesBecomeLabelledSentencesAndCodeFencesBecomePlainText() {
        val markdown = """
            ### المواعيد القانونية
            - راجع المادة ١٢.

            | المادة | المدة | الحكم |
            | --- | :---: | ---: |
            | ١٢ | ٣٠ يومًا | **ميعاد الطعن** |

            ```kotlin
            val article = ١٢
            ```

            [راجع النص](https://example.com/law/12)
        """.trimIndent()
        val expected = """
            المواعيد القانونية
            راجع المادة ١٢.

            المادة: ١٢، المدة: ٣٠ يومًا، الحكم: ميعاد الطعن.

            val article = ١٢

            راجع النص
        """.trimIndent()
        assertEquals(expected, AnswerText.clean(markdown))
    }

    @Test fun cleanArabicTextAndLegalReferencesStayUnchanged() {
        val plain = "قانون رقم ١٥٠ لسنة ١٩٥٠، المادة ١٢/٢. النص بين قوسين (١٥٠)."
        assertEquals(plain, AnswerText.clean(plain))
    }

    @Test fun decorativeSymbolsAndRepeatedSpacesAreRemoved() {
        assertEquals("نص واضح", AnswerText.clean("✨ نص   واضح 📌"))
    }

    @Test fun longRepliesAreSplitAtSentenceBoundaries() {
        val sentence = "المادة ١٢ تقرر حكمًا قانونيًا واضحًا."
        val plain = List(25) { sentence }.joinToString(" ")
        val paragraphs = AnswerText.clean(plain).split("\n\n")
        assertTrue("the long answer is split into shorter paragraphs", paragraphs.size > 1)
        assertTrue("each paragraph stays short", paragraphs.all { it.length <= 600 })
        assertEquals("no legal text is lost", plain, paragraphs.joinToString(" "))
    }

    @Test fun theSameTextCleanedTwiceIsTheSame() {
        val once = AnswerText.clean(realReply)
        assertEquals(once, AnswerText.clean(once))
    }

    @Test fun nothingInMeansNothingOut() {
        assertEquals("", AnswerText.clean(""))
        assertEquals("", AnswerText.clean("   \n\n  \n"))
        assertEquals("", AnswerText.clean("###"))
    }

    @Test fun aBlankLineAtEitherEndIsTrimmedAndLinesAreTrimmed() {
        assertEquals("نص", AnswerText.clean("\n\n   نص   \n\n"))
    }
}
