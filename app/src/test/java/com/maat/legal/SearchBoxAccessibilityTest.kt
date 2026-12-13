package com.maat.legal

import android.content.Context
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.View
import android.widget.EditText
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * خانة البحث في شاشة الموسوعة من ناحية قارئ الشاشة: ليها اسم بيتقال، ونتيجة البحث بتتعلن لما
 * تتغير بدل ما المستخدم الكفيف يسأل «فيه نتيجة ولا لأ».
 *
 * The encyclopedia's search box from the screen reader's side: it has a name that is spoken, and the
 * result count announces itself when it changes instead of a blind user having to ask whether
 * anything matched.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class SearchBoxAccessibilityTest {

    private fun inflate(): View {
        val base: Context = ApplicationProvider.getApplicationContext()
        val themed = ContextThemeWrapper(base, R.style.Theme_Maat)
        return LayoutInflater.from(themed).inflate(R.layout.fragment_search, null, false)
    }

    @Test fun theSearchBoxHasALabelTheReaderSays() {
        val box = inflate().findViewById<EditText>(R.id.searchInput)
        assertNotNull("the search box is missing from the layout", box)
        // التلميح هو اللي قارئ الشاشة بيقوله للخانة، فلازم يبقى موجود ومعناه واضح.
        // The hint is what the screen reader says for the box, so it has to exist and say something.
        val label = box!!.hint?.toString().orEmpty()
        assertTrue("the search box has no spoken label", label.isNotBlank())
    }

    @Test fun theResultCountIsAnnouncedWhenItChanges() {
        val count = inflate().findViewById<TextView>(R.id.resultCount)
        assertNotNull("the result count line is missing from the layout", count)
        assertEquals(
            "the result count does not announce itself",
            View.ACCESSIBILITY_LIVE_REGION_POLITE,
            count!!.accessibilityLiveRegion
        )
    }
}
