package com.maat.legal

import com.maat.legal.update.ReleaseNotes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * ملاحظات الإصدار كما تُقرأ في شاشة سؤال التحديث: كلام عادي من غير ماركداون، وفقرات قصيرة، وروابط
 * بنصها بس، والجديد والإصلاحات بس من غير طريقة التثبيت ولا رقم البناء.
 *
 * The release notes as they are read on the update question screen: ordinary words with no Markdown,
 * short paragraphs, links by their text alone, and only what is new and what was fixed — no install
 * steps and no build number.
 */
class ReleaseNotesTest {

    /** نص إصدار حقيقي الشكل: عنوان، وبنود متغمقة، وعنوان فرعي، وخط فاصل، وسطر بصمة. */
    /** A release text shaped like the real one: a heading, bold bullets, a subheading, a rule and a fingerprint line. */
    private val body = """
        ## الجديد

        - **جدول جلسات للمحامين:** تضيف جلسة بتاريخ ووقت.
        - **الأرشيف:** نوع القضية بقى ظاهر.
        ### إصلاحات
        - إصلاح في الترقية بيحمي بياناتك القديمة.

        ---

        SHA-256: يُكتب وقت النشر.
    """.trimIndent()

    @Test fun theMarkdownMarksGoAndTheWordsStay() {
        val paragraphs = ReleaseNotes.paragraphs(body)
        assertTrue(paragraphs.toString(), paragraphs.contains("الجديد"))
        assertTrue(paragraphs.toString(), paragraphs.contains("إصلاحات"))
        assertTrue(
            paragraphs.toString(),
            paragraphs.contains("جدول جلسات للمحامين: تضيف جلسة بتاريخ ووقت.")
        )
        assertTrue(paragraphs.toString(), paragraphs.contains("الأرشيف: نوع القضية بقى ظاهر."))
        assertTrue(
            paragraphs.toString(),
            paragraphs.contains("إصلاح في الترقية بيحمي بياناتك القديمة.")
        )
        assertTrue(paragraphs.toString(), paragraphs.contains("SHA-256: يُكتب وقت النشر."))
        for (line in paragraphs) {
            assertFalse("علامة تنسيق في: $line", line.contains("**") || line.contains("##"))
            assertFalse("سطر بيبدأ بعلامة بند: $line", line.startsWith("-") || line.startsWith("*"))
            assertFalse("خط فاصل ظاهر: $line", line == "---")
        }
    }

    @Test fun aHeadingAndABulletEachStandAloneAndWrappedLinesJoin() {
        val paragraphs = ReleaseNotes.paragraphs(
            "## الجديد\nسطر أول من فقرة\nسطر تاني منها\n\n- بند لوحده\n- بند تاني"
        )
        assertEquals(
            listOf("الجديد", "سطر أول من فقرة سطر تاني منها", "بند لوحده", "بند تاني"),
            paragraphs
        )
    }

    @Test fun aLinkKeepsItsWordsAndDropsItsAddress() {
        val paragraphs = ReleaseNotes.paragraphs("اقرأ [صفحة الإصدار](https://example.invalid/v50) قبل التحديث.")
        assertEquals(listOf("اقرأ صفحة الإصدار قبل التحديث."), paragraphs)
    }

    @Test fun aLongParagraphIsSplitIntoShortOnesInOrder() {
        val long = (1..12).joinToString(" ") { "الإصلاح رقم $it بيرفع سرعة البحث في المواد." }
        val paragraphs = ReleaseNotes.paragraphs(long)
        assertTrue("الفقرة الطويلة لازم تتقسم: " + paragraphs.size, paragraphs.size > 1)
        for (paragraph in paragraphs) {
            assertTrue(
                "فقرة أطول من الحد: " + paragraph.length,
                paragraph.length <= ReleaseNotes.MAX_PARAGRAPH
            )
        }
        // والكلام كله موجود بنفس ترتيبه: التقسيم مابيضيعش جملة.
        // All the words are there in the same order: the split loses no sentence.
        assertEquals(long, paragraphs.joinToString(" "))
    }

    /**
     * نص إصدار ماعت الحقيقي زي ما هو منشور على GitHub: عنوان المستند فيه رقم البناء، والجديد، وبعده
     * طريقة التثبيت والبصمة والمتطلبات والحقوق.
     *
     * The real Maat release text as published on GitHub: a document title carrying the build number,
     * the changes, and then the install steps, the fingerprint, the requirements and the credits.
     */
    private val published = """
        # ملاحظات إصدار ماعت 1.1.3 · v50

        ## الجديد

        - **جدول جلسات للمحامين:** تضيف جلسة بتاريخ ووقت.
        - **الأرشيف:** نوع القضية بقى ظاهر.

        ## التثبيت

        1. نزّل الملف من هذه الصفحة.
        2. افتحه وثبّته فوق النسخة الموجودة.

        ## البصمة

        - `app-universal-release.apk` — SHA-256: `5745117abed2`

        ## المتطلبات

        - أندرويد ٧٫٠ أو أحدث.

        ---

        ماعت: الفكرة والتصميم من سميرة السيد.
    """.trimIndent()

    @Test fun theInstallStepsTheFingerprintAndTheBuildTagStayOutOfTheApp() {
        val paragraphs = ReleaseNotes.paragraphs(published)
        assertEquals(
            listOf("الجديد", "جدول جلسات للمحامين: تضيف جلسة بتاريخ ووقت.", "الأرشيف: نوع القضية بقى ظاهر."),
            paragraphs
        )
        for (paragraph in paragraphs) {
            assertFalse("رقم البناء ظهر: $paragraph", paragraph.contains("v50"))
            assertFalse("خطوة تثبيت من الصفحة ظهرت: $paragraph", paragraph.contains("نزّل الملف"))
        }
    }

    @Test fun aReleaseWithNothingButInstallStepsStillShowsSomething() {
        val paragraphs = ReleaseNotes.paragraphs("## التثبيت\n\n1. نزّل الملف من هذه الصفحة.")
        assertEquals(listOf("التثبيت", "نزّل الملف من هذه الصفحة."), paragraphs)
    }

    @Test fun noNotesGiveNoParagraphs() {
        assertTrue(ReleaseNotes.paragraphs("").isEmpty())
        assertTrue(ReleaseNotes.paragraphs("   \n\n\t ").isEmpty())
    }

    @Test fun aCodeFenceAndAnImageLeaveNothingBehind() {
        val paragraphs = ReleaseNotes.paragraphs(
            "```bash\n./gradlew assembleDebug\n```\n\n![لقطة](https://example.invalid/a.png)\n\nنص عادي."
        )
        assertEquals(listOf("./gradlew assembleDebug", "نص عادي."), paragraphs)
    }
}
