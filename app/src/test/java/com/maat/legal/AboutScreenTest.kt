package com.maat.legal

import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.ui.AboutActivity
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34])
class AboutScreenTest {
    @Test fun aboutScreenStructure() {
        val a = Robolectric.buildActivity(AboutActivity::class.java).setup().get()
        val ids = listOf("aboutTitle","aboutAppName","aboutTagline","h_what","b_what","h_idea","b_idea","h_who","b_who","h_access","b_access","h_story","b_story","h_content","b_content","h_version","b_version")
        val out = StringBuilder()
        for (n in ids) {
            val v = a.findViewById<TextView>(a.resources.getIdentifier(n, "id", a.packageName))
            assertNotNull(n, v)
            assertEquals(n, v.text.toString(), v.contentDescription.toString())
            out.append(n).append(" | ").append(v.text.toString().replace("\n", "<NL>")).append("\n")
            if (n.startsWith("h_") || n == "aboutTitle") assertTrue(n, v.createAccessibilityNodeInfo().isHeading)
        }
        assertTrue(a.findViewById<TextView>(R.id.b_who).text.toString().split("\n").size == 2)
        assertTrue(a.findViewById<TextView>(R.id.b_story).text.toString().split("\n").size == 2)
        assertTrue(a.findViewById<TextView>(R.id.b_version).text.toString().contains(BuildConfig.VERSION_NAME))
        val logo = a.findViewById<android.widget.ImageView>(R.id.aboutLogo)
        assertNotNull(logo.drawable)
        assertTrue(logo.drawable.intrinsicWidth > 0)
        assertEquals("شعار التطبيق", logo.contentDescription.toString())
        java.io.File("/tmp/about_dump.txt").writeText(out.toString())
    }
}
