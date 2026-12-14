package com.maat.legal

import android.content.Context
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maat.legal.data.SettingsStore
import com.maat.legal.data.UserSettings
import com.maat.legal.util.ThemeManager
import com.maat.legal.ui.compose.maatDensity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * حجم الخط: المدى من ٩٠٪ لـ١٥٠٪ من خط الهاتف، وأقصى قيمة بتفضل زي ما هي بعد ما الشاشة تتفتح تاني
 * وبعد إعادة تشغيل التطبيق. العيب اللي كان: مستند السحابة القديم مالوش مقياس، فكان بيرجّع الخط
 * للافتراضي كل ما الشاشة تتفتح.
 *
 * The text size: the range runs from 90% to 150% of the phone's own size, and the largest value stays
 * as it is after the screen opens again and after the app restarts. The fault was: an old cloud
 * document carries no scale, so it put the text back to the default every time the screen opened.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class FontScaleTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    @Before fun clean() {
        ctx.getSharedPreferences("maat_look", Context.MODE_PRIVATE).edit().clear().commit()
        ctx.getSharedPreferences("maat_user_settings", Context.MODE_PRIVATE).edit().clear().commit()
    }

    // ---------------------------------------------------------------- the range

    @Test fun theRangeRunsFromNinetyToAHundredAndFifty() {
        assertEquals(0.9f, ThemeManager.MIN_SCALE, 0.0001f)
        assertEquals(1.5f, ThemeManager.MAX_SCALE, 0.0001f)
        assertEquals(90, ThemeManager.percent(ThemeManager.MIN_SCALE))
        assertEquals(150, ThemeManager.percent(ThemeManager.MAX_SCALE))
        assertEquals("أكبر درجة هي ١٥٠٪ / the largest step is 150%", 1.5f, ThemeManager.fontSteps.last(), 0.0001f)
        assertEquals("أصغر درجة هي ٩٠٪ / the smallest step is 90%", 0.9f, ThemeManager.fontSteps.first(), 0.0001f)
        assertTrue("مفيش درجة فوق ١٥٠٪ / no step goes above 150%",
            ThemeManager.fontSteps.all { it <= 1.5f })
    }

    @Test fun aValueOutsideTheRangeIsBroughtInsideIt() {
        ThemeManager.setFontScaleValue(ctx, 2.4f)
        assertEquals(1.5f, ThemeManager.fontScaleValue(ctx), 0.0001f)
        ThemeManager.setFontScaleValue(ctx, 0.3f)
        assertEquals(0.9f, ThemeManager.fontScaleValue(ctx), 0.0001f)
    }

    // ---------------------------------------------------------------- الكومبوز مايضربش المقياس مرتين
    // The Compose screens must not multiply the scale a second time

    @Test fun theComposeScreensDrawTheChosenSizeOnceNotSquared() {
        ThemeManager.setFontScaleValue(ctx, ThemeManager.MAX_SCALE)
        // السياق اللي الشاشة بتديه لكومبوز: هو نفسه اللي شايل مقياس التطبيق من BaseActivity.
        // The context the screen hands to Compose: the very one carrying the app's scale from
        // BaseActivity.
        val wrapped = ThemeManager.wrap(ctx)
        val base = Density(wrapped.resources.displayMetrics.density, wrapped.resources.configuration.fontScale)
        val drawn = maatDensity(base, wrapped)
        val phone = ctx.applicationContext.resources.configuration.fontScale
        assertEquals("الحجم = حجم الهاتف × ١٥٠٪ مرة واحدة / the size is the phone's own times 150%, once",
            ThemeManager.MAX_SCALE * phone, drawn.fontScale, 0.001f)
        assertTrue("أكبر حجم ما بيعديش ١٥٠٪ من خط الهاتف / the top size stays under 150% of the phone's",
            drawn.fontScale < 2f * phone)
        assertEquals("الـdp زي ما هو / dp does not move", base.density, drawn.density, 0.001f)
    }

    @Test fun theSmallestStepIsNinetyPercentInComposeToo() {
        ThemeManager.setFontScaleValue(ctx, ThemeManager.MIN_SCALE)
        val wrapped = ThemeManager.wrap(ctx)
        val drawn = maatDensity(Density(1f, wrapped.resources.configuration.fontScale), wrapped)
        assertEquals(ThemeManager.MIN_SCALE * ctx.applicationContext.resources.configuration.fontScale,
            drawn.fontScale, 0.001f)
    }

    @Test fun theXmlScreensAndTheComposeScreensGetTheSameSize() {
        ThemeManager.setFontScaleValue(ctx, 1.3f)
        val wrapped = ThemeManager.wrap(ctx)
        val phone = ctx.applicationContext.resources.configuration.fontScale
        val xml = wrapped.resources.configuration.fontScale / phone
        val compose = maatDensity(Density(1f, wrapped.resources.configuration.fontScale), wrapped).fontScale / phone
        assertEquals("الشاشات القديمة والجديدة بترسم بنفس الحجم / the old and new screens draw at the same size",
            xml, compose, 0.001f)
    }

    // ---------------------------------------------------------------- the largest value sticks

    @Test fun theLargestValueIsStillThereWhenTheScreenOpensAgain() {
        ThemeManager.setFontScaleValue(ctx, ThemeManager.MAX_SCALE)
        // إعادة فتح الشاشة: قراية جديدة من الجهاز زي ما onCreate بيعمل.
        // Opening the screen again: a fresh read from the device, exactly what onCreate does.
        val opened = SettingsStore.load(ctx)
        assertEquals(1.5f, opened.fontScale, 0.0001f)
        assertEquals(1.5f, ThemeManager.fontScaleValue(ctx), 0.0001f)
    }

    @Test fun theLargestValueIsStillThereAfterARestart() {
        ThemeManager.setFontScaleValue(ctx, ThemeManager.MAX_SCALE)
        // إعادة تشغيل التطبيق: مفيش حالة في الذاكرة، فكل حاجة بتتقرا من جديد.
        // An app restart: no state is held in memory, so everything is read again.
        assertEquals(1.5f, ThemeManager.fontScaleValue(ctx), 0.0001f)
        assertEquals(1.5f, SettingsStore.load(ctx).fontScale, 0.0001f)
        assertEquals(ThemeManager.fontSteps.lastIndex, ThemeManager.fontStep(ctx))
    }

    @Test fun anOldCloudDocumentDoesNotPutTheSizeBackToTheDefault() {
        ThemeManager.setFontScaleValue(ctx, ThemeManager.MAX_SCALE)
        val local = SettingsStore.load(ctx)
        // مستند قديم: فيه درجة بس، ومفيهوش مقياس.
        // An old document: it carries a step only, with no scale in it.
        val merged = SettingsStore.fromCloud(mapOf("font_step" to 1), local)
        assertEquals("الحجم اللي المستخدم ظبطه بيفضل / the size the user set stays",
            1.5f, merged.fontScale, 0.0001f)
        SettingsStore.saveAppearance(ctx, merged)
        assertEquals(1.5f, ThemeManager.fontScaleValue(ctx), 0.0001f)
    }

    @Test fun aCloudScaleIsTakenWhenTheDocumentCarriesOne() {
        ThemeManager.setFontScaleValue(ctx, ThemeManager.MAX_SCALE)
        val merged = SettingsStore.fromCloud(
            mapOf("font_scale" to 1.15, "font_step" to 4),
            SettingsStore.load(ctx)
        )
        assertEquals(1.15f, merged.fontScale, 0.0001f)
        assertEquals("الدرجة بتتحسب من المقياس / the step is derived from the scale",
            ThemeManager.nearestStep(1.15f), merged.fontStep)
    }

    @Test fun anOldDocumentWithTheSeventhStepStaysInsideTheNewRange() {
        // مستند قديم فيه فهرس ٦ من سبع درجات: مايطلعش فوق السقف الجديد.
        // An old document carrying index 6 of seven steps never goes above the new cap.
        val merged = SettingsStore.fromCloud(mapOf("font_step" to 6), UserSettings())
        assertEquals(1.5f, merged.fontScale, 0.0001f)
    }

    // ---------------------------------------------------------------- saving never snaps the size

    @Test fun savingTheScreenKeepsTheSizeTheUserSet() {
        // قيمة بين الدرجات: أي حفظ بيفرّغها لدرجة ثابتة كان بيرجّع الحجم.
        // A value between the steps: any save that snapped it to a fixed step put the size back.
        ThemeManager.setFontScaleValue(ctx, 1.37f)
        SettingsStore.saveAppearance(ctx, SettingsStore.load(ctx))
        assertEquals(1.37f, ThemeManager.fontScaleValue(ctx), 0.0001f)
    }

    @Test fun theSavedSnapshotCarriesTheSizeAfterSaving() {
        ThemeManager.setFontScaleValue(ctx, ThemeManager.MAX_SCALE)
        SettingsStore.saveAppearance(ctx, SettingsStore.load(ctx))
        assertEquals(1.5f, SettingsStore.load(ctx).fontScale, 0.0001f)
        assertEquals(ThemeManager.fontSteps.lastIndex, SettingsStore.load(ctx).fontStep)
    }

    @Test fun theDocumentThatGetsPushedCarriesTheSize() {
        ThemeManager.setFontScaleValue(ctx, ThemeManager.MAX_SCALE)
        val map = SettingsStore.toAppearanceMap(SettingsStore.load(ctx), ThemeManager.fontScaleValue(ctx))
        assertEquals(1.5f, (map["font_scale"] as? Number)?.toFloat() ?: 0f, 0.0001f)
    }

    @Test fun aSnapshotWithNoSizePushesNoSizeAndKeepsWhatTheDeviceHolds() {
        ThemeManager.setFontScaleValue(ctx, 1.3f)
        val map = SettingsStore.toAppearanceMap(UserSettings())
        assertFalse("مفيش مقياس بيتنشر وهو مش معروف / no scale is published while it is unknown",
            map.containsKey("font_scale"))
        SettingsStore.saveAppearance(ctx, UserSettings())
        assertEquals("واللي على الجهاز بيفضل / and what the device holds stays",
            1.3f, ThemeManager.fontScaleValue(ctx), 0.0001f)
    }
}
