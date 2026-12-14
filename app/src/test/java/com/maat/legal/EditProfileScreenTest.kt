package com.maat.legal

import android.app.DatePickerDialog
import android.content.Context
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.data.SettingsStore
import com.maat.legal.lessons.AccountState
import com.maat.legal.lessons.FirebaseSubmissionBackend
import com.maat.legal.lessons.SignedInUser
import com.maat.legal.lessons.SubmissionService
import com.maat.legal.ui.EditProfileActivity
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

/**
 * الشاشة نفسها بتتلمس: بنضغط على العناصر الحقيقية اللي المستخدم بيشوفها، مش على دوال الحالة.
 * كده لو زرار مش موصّل، التست يفشل.
 *
 * The screen itself is driven: the real elements the user sees are clicked, not the state functions.
 * That way a button that is not wired makes the test fail.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class EditProfileScreenTest {

    @get:Rule val rule = createAndroidComposeRule<EditProfileActivity>()

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()
    private val fake = FakeBackend(SignedInUser("u1", "s@example.com", "يوسف"))

    /**
     * الباك إند البديل بيتحط في `init` مش في `@Before`: الـrule بتفتح النشاط قبل ما `@Before` تشتغل،
     * والنشاط بيقرا الباك إند في `onCreate`. لو اتأخرنا، النشاط بيقفل قبل ما الشاشة تظهر.
     *
     * The stand-in backend is set in `init`, not `@Before`: the rule launches the activity before
     * `@Before` runs, and the activity reads the backend in `onCreate`. Set late, the activity closes
     * before the screen ever appears.
     */
    init {
        fake.user = SignedInUser("u1", "s@example.com", "يوسف")
        fake.accountState = AccountState(
            suspended = false, approvedTeacher = false, requestStatus = null, admin = false,
            gender = "male", name = "يوسف", email = "s@example.com",
            birthdate = "2005-11-22", blind = "blind",
            governorate = "القاهرة", university = "جامعة القاهرة"
        )
        fake.displayName = null
        fake.registered = null
        fake.savedPlace = null
        SubmissionService.backend = fake
        SubmissionService.onlineOverride = true
        SettingsStore.clear(ctx)
    }

    @Before fun setUp() {
        SettingsStore.clear(ctx)
    }

    @After fun tearDown() {
        SubmissionService.backend = FirebaseSubmissionBackend()
        SubmissionService.onlineOverride = null
        SettingsStore.clear(ctx)
    }

    /**
     * الخانات اللي مالهاش tag (النوع وتاريخ الميلاد والإبصار) بتتحط على الحالة، وبعدها بنضغط على
     * زرار الحفظ الحقيقي. كده التست بيثبت إن الزرار موصّل، من غير ما يعتمد على توقيت قراءة المستند.
     *
     * The fields without a tag (gender, birthdate, sight) are set on the state, and then the real save
     * button is clicked. That proves the button is wired without depending on when the document lands.
     */
    private fun fillTheUntaggedFields() = rule.runOnUiThread {
        rule.activity.state.gender = "male"
        rule.activity.state.birth = "2005-11-22"
        rule.activity.state.sight = "blind"
        rule.activity.state.governorate = "القاهرة"
        rule.activity.state.university = "جامعة القاهرة"
    }

    /**
     * الشاشة لازم تكون ظاهرة فعلًا قبل أي تفاعل. لو النشاط قفل بدل ما يرسم، ده فشل صريح مش نجاح:
     * شجرة دلالات فاضية معناها إن المستخدم مش شايف حاجة.
     *
     * The screen must really be on before any interaction. An activity that closed instead of drawing
     * is a plain failure, not a pass: an empty semantics tree means the user sees nothing.
     */
    private fun theScreenIsOn() {
        rule.onNodeWithTag("edit_name").assertIsDisplayed()
        rule.onNodeWithTag("edit_save").assertIsDisplayed().assertIsEnabled()
    }

    @Test fun theSaveButtonOnTheScreenWritesTheTrimmedName() {
        theScreenIsOn()
        fillTheUntaggedFields()
        rule.onNodeWithTag("edit_name").performTextReplacement("  يوسف حسن  ")
        rule.onNodeWithTag("edit_save").performClick()
        rule.waitForIdle()

        // الاسم بيتشال منه الفراغ الزي قبل ما يتكتب، زي الشاشة القديمة.
        // The name is trimmed before it is written, the way the old screen did it.
        assertTrue("الاسم مكتوب من غير فراغ", fake.displayName == "يوسف حسن")
    }

    @Test fun savingWithAnEmptyNameIsRefusedOnTheScreenAndSaysWhy() {
        theScreenIsOn()
        fillTheUntaggedFields()
        rule.onNodeWithTag("edit_name").performTextReplacement("")
        rule.onNodeWithTag("edit_save").performClick()
        rule.waitForIdle()

        assertNull("مفيش كتابة للاسم", fake.displayName)
        assertNull("ولا كتابة لمكان الدراسة", fake.savedPlace)
        rule.onNodeWithText("لازم الاسم", substring = true).assertExists()
    }

    /**
     * الدور والحالة والعنوان بيتأكدوا من الشجرة نفسها، مش من الكود: صف الاختيار لازم يقول إنه
     * RadioButton، والمختار لازم يقول إنه مختار، والعنوان لازم يتعرف كعنوان.
     *
     * The role, the state and the heading are checked on the tree itself, not in the code: a choice
     * row must say it is a RadioButton, the chosen one must say it is selected, and a section label
     * must be recognised as a heading.
     */
    @Test fun theChoicesSayTheirRoleAndStateAndTheLabelsAreHeadings() {
        theScreenIsOn()
        fillTheUntaggedFields()
        rule.waitForIdle()

        val male = rule.onNodeWithTag("choice_gender_male").fetchSemanticsNode()
        assertEquals(Role.RadioButton, male.config[SemanticsProperties.Role])
        assertEquals(true, male.config[SemanticsProperties.Selected])
        val female = rule.onNodeWithTag("choice_gender_female").fetchSemanticsNode()
        assertEquals(Role.RadioButton, female.config[SemanticsProperties.Role])
        assertEquals(false, female.config[SemanticsProperties.Selected])

        val genderHeading = rule.onNodeWithText(rule.activity.getString(R.string.auth_gender))
            .fetchSemanticsNode()
        assertTrue("«النوع» عنوان", genderHeading.config.contains(SemanticsProperties.Heading))
    }

    /**
     * مساحة اللمس الحقيقية: بنقيس `touchBoundsInRoot` بعد التمرير للعنصر، مش بنثق في الشجرة.
     * الحد ٤٨dp على الأقل، ودي مساحة اللمس مش حدود الشجرة.
     *
     * The real touch area: `touchBoundsInRoot` is measured after scrolling the element into view, not
     * trusted from the tree. The bar is at least 48dp, and that is the touch area, not the semantics
     * bounds.
     */
    @Test fun everyControlIsAtLeast48DpTallForTouch() {
        theScreenIsOn()
        val min = with(rule.density) { 48.dp.toPx() }
        for (tag in listOf("choice_gender_male", "edit_birth", "edit_governorate", "edit_university", "edit_save")) {
            val node = rule.onNodeWithTag(tag).performScrollTo().fetchSemanticsNode()
            val height = node.touchBoundsInRoot.height
            assertTrue("$tag مساحة اللمس $height أقل من $min", height >= min)
        }
    }

    @Test fun theBirthdateButtonOpensTheSamePickerAsRegistration() {
        theScreenIsOn()
        rule.onNodeWithTag("edit_birth").assertIsDisplayed().performClick()
        rule.waitForIdle()

        val dialog = ShadowDialog.getLatestDialog()
        assertNotNull("منتقي التاريخ اتفتح", dialog)
        assertTrue("نفس منتقي الشاشة التانية", dialog is DatePickerDialog)
        // التاريخ في المستقبل ممنوع، زي التسجيل بالظبط.
        // A future birthdate is not allowed, exactly like registration.
        val picker = dialog as DatePickerDialog
        assertTrue("الحد الأقصى هو النهاردة", picker.datePicker.maxDate <= System.currentTimeMillis())
    }
}
