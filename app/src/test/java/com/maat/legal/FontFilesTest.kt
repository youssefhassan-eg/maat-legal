package com.maat.legal

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * كل ملف خط في `res/font` لازم يكون خط حقيقي: TTF بيبدأ بالبايت 0x00010000، أو OTF بيبدأ بـOTTO.
 *
 * السبب إن الملفين `naskh_regular.ttf` و`naskh_bold.ttf` كانوا صفحة HTML من جيت هاب، واللي يختار
 * «نسخ» من الإعدادات كان بياخد خط مش شغال. التست ده بيمنع رجوع الباج.
 *
 * Every file in `res/font` has to be a real typeface: a TTF starting with the byte 0x00010000, or an
 * OTF starting with "OTTO".
 *
 * The reason is that `naskh_regular.ttf` and `naskh_bold.ttf` were a GitHub HTML page, and the
 * "Naskh" option in settings handed the reader a font that could not work. This test stops it
 * coming back.
 */
class FontFilesTest {

    /** مجلد الخطوط، من مكان تشغيل التست (مجلد الموديول أو جذر المستودع). */
    /** The font folder, from where the test runs (the module folder or the repository root). */
    private fun fontDir(): File =
        listOf(File("src/main/res/font"), File("app/src/main/res/font"))
            .firstOrNull { it.isDirectory }
            ?: error("res/font was not found from " + File(".").absolutePath)

    @Test
    fun everyFontFileIsATypeface() {
        val fonts = fontDir().listFiles().orEmpty()
            .filter { it.isFile && (it.name.endsWith(".ttf") || it.name.endsWith(".otf")) }
        assertTrue("the font folder should not be empty", fonts.isNotEmpty())
        val bad = ArrayList<String>()
        for (f in fonts) {
            val head = ByteArray(4)
            val read = f.inputStream().use { it.read(head) }
            if (read < 4) { bad.add(f.name + " is too short"); continue }
            val ttf = head[0] == 0x00.toByte() && head[1] == 0x01.toByte() &&
                head[2] == 0x00.toByte() && head[3] == 0x00.toByte()
            val otf = String(head, Charsets.US_ASCII) == "OTTO"
            if (!ttf && !otf) {
                bad.add(f.name + " starts with " + head.joinToString(" ") { String.format("%02x", it) })
            }
        }
        assertTrue("files in res/font that are not typefaces: " + bad, bad.isEmpty())
    }

    @Test
    fun everyFontFileIsBigEnoughToHoldArabicGlyphs() {
        val fonts = fontDir().listFiles().orEmpty()
            .filter { it.isFile && (it.name.endsWith(".ttf") || it.name.endsWith(".otf")) }
        val small = fonts.filter { it.length() < 20_000L }.map { it.name + "=" + it.length() }
        assertTrue("font files too small to be a full Arabic face: " + small, small.isEmpty())
    }
}
