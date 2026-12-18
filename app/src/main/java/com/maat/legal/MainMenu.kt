package com.maat.legal

import android.content.Intent
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.maat.legal.util.AccessibilityHelper
import com.maat.legal.util.WindowClass
import com.maat.legal.util.dp
import com.maat.legal.util.toArabicDigits
import com.maat.legal.util.windowClass

/**
 * لوحة القائمة الجانبية: بندها، وبنائها، والصف الواحد فيها، وسطر الحساب اللي فوقها.
 * دي نفس الدوال اللي كانت جوه MainActivity، مكانها اتغيّر وبس.
 */

/** One row of the side menu. [tab] selects a content tab; [open] starts another screen.*/
private data class MenuRow(
    val label: String,
    val icon: Int,
    val tab: Int? = null,
    val muted: Boolean = false,
    /** بند أساسي بيظهر على طول؛ الباقي بيقعد ورا سطر «باقي القائمة». / Shown at once; the rest sits behind the "more" row. */
    val primary: Boolean = false,
    val open: (() -> Unit)? = null
)

/** وسم سطر «باقي القائمة» وأول بند مستخبي، عشان التركيز يرجع لهم بعد كل نقرة. */
/** The tag of the "more" row and of the first hidden row, so focus can come back to them after a tap. */
internal const val TAG_MENU_TOGGLE = "menu_toggle"
internal const val TAG_MENU_FIRST_EXTRA = "menu_first_extra"

internal fun MainActivity.openDrawer() {
    // كل فتح بيبدأ من أول القائمة: السكرول بيرجع لأوله والقائمة بترجع مختصرة (سميرة، ١١ ديسمبر، البند ٤).
    // Every open starts at the top: the scroll goes back to the beginning and the list comes back
    // short (Samira, 11 December, item 4).
    menuExpanded = false
    buildMenu()
    binding.drawerScroll.scrollTo(0, 0)
    binding.drawerLayout.openDrawer(binding.drawerPanel, false)
    // The focus lands on the section the person is already in, and TalkBack says it is the current one.
    val active = binding.drawerItems.getChildAt(currentMenuIndex())
    active?.post { active.requestFocus() }
}

/** The row index of the current section inside the menu, as buildMenu lays it out. */
internal fun MainActivity.currentMenuIndex(): Int {
    val box = binding.drawerItems
    for (i in 0 until box.childCount) {
        val d = box.getChildAt(i).contentDescription?.toString().orEmpty()
        if (d.endsWith(getString(R.string.drawer_current))) return i
    }
    return 0
}

internal fun MainActivity.closeDrawer() {
    if (binding.drawerLayout.isDrawerOpen(binding.drawerPanel)) binding.drawerLayout.closeDrawer(binding.drawerPanel, false)
    // القائمة بتقفل على أولها: موضع السكرول والتوسيع مايفضلوش من المرة اللي فاتت (سميرة، البند ٤).
    // The menu closes at its top: neither the scroll position nor the expansion carries over
    // (Samira, item 4).
    binding.drawerScroll.scrollTo(0, 0)
    menuExpanded = false
}

/**
 * The menu, in the order the design gives: the sections first, then the account screens,
 * then settings and about. Recording is a teacher row only; the screen and the rules refuse
 * a student as well, so hiding it here is convenience, not the check.
 */
internal fun MainActivity.buildMenu() {
    val box = binding.drawerItems
    box.removeAllViews()
    val user = com.maat.legal.lessons.SubmissionService.backend.currentUser()
    val isTeacher = com.maat.legal.lessons.Accounts.isTeacher(this, user?.email)
    showAccount(user)
    val rows = ArrayList<MenuRow>()
    rows += MenuRow(getString(R.string.drawer_home), R.drawable.ic_home, tab = MainActivity.HOME, primary = true)
    rows += MenuRow(getString(R.string.drawer_sections), R.drawable.ic_grid, tab = 0, primary = true)
    // Recording belongs to the teacher account. The screen and the Firestore rules refuse a
    // student as well, so this row is convenience, never the check.
    if (isTeacher) rows += MenuRow(getString(R.string.drawer_record), R.drawable.ic_mic) {
        requireAccount { startActivity(Intent(this, com.maat.legal.ui.RecorderActivity::class.java)) }
    }
    rows += MenuRow(getString(R.string.drawer_cases), R.drawable.ic_gavel, tab = 2, primary = true)
    rows += MenuRow(getString(R.string.drawer_memo), R.drawable.ic_note, tab = 1, primary = true)
    rows += MenuRow(getString(R.string.drawer_lessons), R.drawable.ic_lesson, tab = 3, primary = true)
    rows += MenuRow(getString(R.string.drawer_defs), R.drawable.ic_book, tab = 5, primary = true)
    // «بحث ذكي» اتشال من القائمة: خانة البحث في الرئيسية هي الباب الوحيد للبحث، وبنك الأسئلة
    // ليه بنده. / "Smart search" is gone from the menu: the home search box is the one way in,
    // and the question bank has a row of its own.
    // بنك الأسئلة: بحث في صيغ الأسئلة المربوطة بالمواد، وكل نتيجة بتفتح المادة.
    // The question bank: search the question wordings linked to articles; a result opens the article.
    rows += MenuRow(getString(R.string.qbank_title), R.drawable.ic_search) {
        requireAccount { startActivity(Intent(this, com.maat.legal.ui.QbankActivity::class.java)) }
    }
    // المساعد: سؤال في القانون والنموذج بيرد، والرد بيتقري على الشاشة. محتاج حساب لأن الطلب
    // بيتحقق بتوكن Firebase، والزر بيفتح شاشة الدخول لو مفيش حساب.
    // The assistant: a legal question answered by the model, read on its screen. It needs an account
    // because the request is checked with a Firebase token, and the row opens sign-in when there is none.
    rows += MenuRow(getString(R.string.assistant_title), R.drawable.ic_help) {
        requireAccount { startActivity(Intent(this, com.maat.legal.ui.AssistantActivity::class.java)) }
    }
    rows += MenuRow(getString(R.string.wtd_button), R.drawable.ic_help) {
        startActivity(Intent(this, com.maat.legal.ui.WhatToDoActivity::class.java))
    }
    rows += MenuRow(getString(R.string.drawer_records), R.drawable.ic_headphones) {
        requireAccount { startActivity(Intent(this, com.maat.legal.ui.LecturesActivity::class.java)) }
    }
    // القانون الأجنبي والمقارن: قسم لوحده، تحته الولايات المتحدة: دستور فيدرالي مضمّن في التطبيق
    // ودساتير الولايات بتتنزّل عند الطلب. التنبيه إن النصوص إنجليزي على شاشة القسم نفسها.
    // Foreign and comparative law: a section of its own, with the United States under it: a federal
    // Constitution bundled in the app and state constitutions downloaded on demand. The notice that
    // the texts are English sits on the section screen itself.
    rows += MenuRow(getString(R.string.foreign_title), R.drawable.ic_book, primary = true) {
        startActivity(Intent(this, com.maat.legal.ui.ForeignLawActivity::class.java))
    }
    rows += MenuRow(getString(R.string.drawer_favorites), R.drawable.ic_bookmark, tab = 4, primary = true)
    addAccountRows(rows, user, isTeacher)
    // البنود الأساسية بتظهر على طول، والباقي بيقعد ورا سطر «باقي القائمة» (سميرة، ١١ ديسمبر،
    // البند ٣): القائمة بقت طويلة على الموبايل، والمستخدم ما كانش بيلاحظ إن فيه حاجات تحت.
    // The primary rows show at once and the rest sit behind a "rest of the list" row (Samira,
    // 11 December, item 3): the menu had grown long on a phone, and people did not notice there
    // was more below.
    // على التابلت مفيش سطر «باقي القائمة» خالص: المساحة موجودة وكل البنود بتظهر مرة واحدة. على
    // الموبايل البنود الأساسية بس، والباقي ورا السطر (سميرة، ١١ ديسمبر، البند ٣).
    // On a tablet there is no "rest of the list" row at all: the space is there and every row shows
    // at once. On a phone only the primary rows show, and the rest sit behind the row (Samira,
    // 11 December, item 3).
    val wide = windowClass() != WindowClass.COMPACT
    var toggleAdded = false
    var firstExtra = true
    for (r in rows) {
        if (!wide && !r.primary && !toggleAdded) {
            toggleAdded = true
            box.addView(menuToggleView(rows.count { !it.primary }))
        }
        val active = r.tab != null && r.tab == current
        val row = menuRowView(r, active)
        if (!r.primary) {
            row.visibility = if (wide || menuExpanded) View.VISIBLE else View.GONE
            if (firstExtra) { firstExtra = false; row.tag = TAG_MENU_FIRST_EXTRA }
        }
        box.addView(row)
    }
    // فاصل رفيع، وبعده شاشات الحساب الثلاثة بصوت أهدى، مثبتين تحت القائمة زي الملف.
    // A thin divider, then the three account screens in a quieter voice, pinned under the list
    // as the design file has them.
    val bottom = binding.drawerBottom
    bottom.removeAllViews()
    val divider = View(this)
    divider.setBackgroundColor(themeColor(R.attr.maatDivider))
    bottom.addView(divider, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)).also {
        it.topMargin = dp(16); it.bottomMargin = dp(8)
    })
    // «الملف الشخصي» اتشال من تحت اللوحة كمان؛ مكانه صورة الحساب في أعلى الرئيسية.
    // "Profile" is gone from the foot of the panel too; its door is the account picture on home.
    listOf(
        MenuRow(getString(R.string.settings_button), R.drawable.ic_settings, muted = true) {
            startActivity(Intent(this, com.maat.legal.ui.SettingsActivity::class.java))
        },
        // صفحة المصادر: كل مصدر باسمه ورابطه في مكان واحد، مش متكرر في كل شاشة.
        // The sources page: every source with its name and link in one place, not repeated per screen.
        MenuRow(getString(R.string.sources_title), R.drawable.ic_book, muted = true) {
            startActivity(Intent(this, com.maat.legal.ui.SourcesActivity::class.java))
        },
        MenuRow(getString(R.string.about_button), R.drawable.ic_info, muted = true) {
            startActivity(Intent(this, com.maat.legal.ui.AboutActivity::class.java))
        }
    ).forEach { bottom.addView(menuRowView(it, false)) }
}

/**
 * بنود الحساب: الرسايل والتكليفات والإشعارات والتواصل والكود ولوحتا المعلم والأدمن. اتشالت من
 * buildMenu عشان الدالة تفضل جوّه حد التعقيد.
 * The account rows: messages, assignments, notifications, contacts, the code, and the teacher
 * and admin dashboards. Split out of buildMenu so the function stays inside the complexity limit.
 */
private fun MainActivity.addAccountRows(
    rows: ArrayList<MenuRow>,
    user: com.maat.legal.lessons.SignedInUser?,
    isTeacher: Boolean
) {
    // الرسائل: للطالب «مراسلة المدرس»، وللمعلم صندوق الرسايل اللي جاتله.
    // Messages: "message the teacher" for a student, the inbox that came in for a teacher.
    if (user != null) rows += MenuRow(
        getString(if (isTeacher) R.string.drawer_messages_teacher else R.string.drawer_message_teacher),
        R.drawable.ic_note
    ) {
        requireAccount {
            // الطالب بيفتح قايمة المعلمين ويختار بالاسم، والمعلم بيفتح صندوق رسايل الطلبة.
            // A student opens the teachers list and picks by name; a teacher opens the students' inbox.
            startActivity(
                Intent(
                    this,
                    if (isTeacher) com.maat.legal.ui.MessagesActivity::class.java
                    else com.maat.legal.ui.TeachersActivity::class.java
                )
            )
        }
    }
    // حاسبة المواعيد: على الجدول المتحقق، ومحتاجة قائمة العطلات المستوردة.
    // The deadline calculator: on the verified table, and it needs the imported holiday list.
    if (user != null) rows += MenuRow(getString(R.string.deadline_title), R.drawable.ic_note) {
        startActivity(Intent(this, com.maat.legal.ui.DeadlineActivity::class.java))
    }
    // حاسبة الرسوم: النسبة أو المبلغ، والحد الأدنى والأقصى مطبقين، على جدول الرسوم المتحقق.
    // The fees calculator: the rate or the amount with the floor and the cap applied, on the verified table.
    if (user != null) rows += MenuRow(getString(R.string.drawer_fees), R.drawable.ic_note) {
        startActivity(Intent(this, com.maat.legal.ui.FeeActivity::class.java))
    }
    // مساحة المحامي: أرشيف الموكلين والقضايا. محلي على الجهاز، ومتاح لأي حساب مسجّل.
    // The lawyer's space: the client and case archive. Local to the device, open to any signed-in account.
    if (user != null) rows += MenuRow(getString(R.string.lawyer_title), R.drawable.ic_note) {
        startActivity(Intent(this, com.maat.legal.ui.LawyerActivity::class.java))
    }
    // جدول الجلسات: التاريخ والوقت والمحكمة والموكل، وتنبيه قبل الجلسة. محلي على الجهاز.
    // The session table: the day, the time, the court and the client, and a reminder before it. Local to the device.
    if (user != null) rows += MenuRow(getString(R.string.drawer_sessions), R.drawable.ic_note) {
        startActivity(Intent(this, com.maat.legal.ui.SessionActivity::class.java))
    }
    // Assignments belong to a student account; a teacher sets them, so the row is not theirs.
    if (user != null && !isTeacher) rows += MenuRow(getString(R.string.drawer_assign), R.drawable.ic_list) {
        requireAccount { startActivity(Intent(this, com.maat.legal.ui.AssignmentsActivity::class.java)) }
    }
    // إشعارات الطالب: الدرجات والملاحظات، وباب تاني غير باب الرسائل.
    // The student's notifications: grades and notes, a different door from the messages.
    if (user != null && !isTeacher) rows +=MenuRow(getString(R.string.drawer_notifications), R.drawable.ic_bookmark) {
        requireAccount { startActivity(Intent(this, com.maat.legal.ui.NotificationsActivity::class.java)) }
    }
    // تواصل الطلاب: بيبان للطالب والمعلم. المعلم بيدخل يشوف الدليل ويفتح ملف الطالب ويراسله،
    // والطالب بيضيف زمايله ويتابعهم.
    // Student contact: shown to a student and to a teacher. A teacher opens the directory, the
    // student's file and a message to them; a student adds and follows classmates.
    if (user != null) rows += MenuRow(getString(R.string.drawer_contacts), R.drawable.ic_list) {
        requireAccount { startActivity(Intent(this, com.maat.legal.ui.ContactsActivity::class.java)) }
    }
    // كود الحساب للطالب: المعلم مالوش كود، فالسطر مايبانش له.
    // The account code is for a student: a teacher has no code, so the row is not shown to them.
    if (user != null && !isTeacher) rows += MenuRow(getString(R.string.drawer_code), R.drawable.ic_check) {
        requireAccount { startActivity(Intent(this, com.maat.legal.ui.AccessCodeActivity::class.java)) }
    }
    // The two dashboards stay reachable for the accounts that own them; nobody else sees them.
    if (isTeacher) rows += MenuRow(getString(R.string.drawer_teacher_panel), R.drawable.ic_check) {
        requireAccount { startActivity(Intent(this, com.maat.legal.ui.TeacherActivity::class.java)) }
    }
    if (com.maat.legal.lessons.Accounts.isAdmin(this, user?.uid)) rows +=MenuRow(getString(R.string.drawer_admin_panel), R.drawable.ic_check) {
        requireAccount { startActivity(Intent(this, com.maat.legal.ui.AdminActivity::class.java)) }
    }
}

/** The account at the top of the menu: the name on one line, the address on its own line.*/
internal fun MainActivity.showAccount(user: com.maat.legal.lessons.SignedInUser?) {
    // «غير مسجل الدخول» بتتقال لما مفيش حساب خالص. حساب مسجل من غير اسم بيعرض بريده،
    // مش كلمة إنه مش مسجل — ده كان عيب الشاشة اللي الدكتور لقاه.
    // "Not signed in" is said only when there is no account at all. A signed-in account with
    // no saved name shows its address instead, never the not-signed-in wording, which is the
    // defect the doctor found.
    val name = when {
        user == null -> getString(R.string.profile_signed_out_short)
        user.name.isNotBlank() -> user.name
        user.email.isNotBlank() -> user.email
        else -> getString(R.string.drawer_no_name)
    }
    val email = user?.email.orEmpty()
    binding.drawerAccountName.text = name
    binding.drawerAccountEmail.text = email
    binding.drawerAccountEmail.visibility = if (email.isBlank()) View.GONE else View.VISIBLE
    binding.drawerAccount.contentDescription = getString(R.string.drawer_account_desc, name, email)
}

/**
 * بند واحد في القائمة. البند اللي إحنا فيه بيتحدد من الشاشة الحالية نفسها (r.tab == current)،
 * مش من آخر نقرة، فمفيش صف بيتحدد غلط بعد إغلاق وفتح. شكله: خلفية كريمي F4E7C6 من الثيم،
 * وحّد داخلي 1.2 ذهبي شفاف، وشريط 20×3 على 5 من اليسار، والنص بلون النص بوزن عريض.
 */
private fun MainActivity.menuRowView(r: MenuRow, active: Boolean): View {
    val row = LinearLayout(this)
    row.orientation = LinearLayout.HORIZONTAL
    row.gravity = Gravity.CENTER_VERTICAL
    // مساحة اللمس 48 على الأقل، والشكل زي ما سميرة كتبته.
    // A 48dp touch area at least, with the visual exactly as Samira wrote it.
    row.minimumHeight = dp(48)
    row.background = if (active) androidx.core.content.ContextCompat.getDrawable(this, R.drawable.bg_drawer_item_active) else null
    row.isFocusable = true
    row.isClickable = true
    row.contentDescription = if (active) getString(R.string.drawer_current_line, r.label) else r.label

    // المحتوى جوه حشوة 14 أفقيًا و11 رأسيًا، عشان شريط البند المحدد يعدي على الحشوة ويقف على 5 من اليسار.
    // The content sits in 14dp horizontal and 11dp vertical padding, so the current-row bar can
    // reach the edge and stand 5dp from the left.
    val content = LinearLayout(this)
    content.orientation = LinearLayout.HORIZONTAL
    content.gravity = Gravity.CENTER_VERTICAL
    content.setPadding(dp(14), dp(11), dp(14), dp(11))
    // Icon first so it sits on the right in Arabic, then the label. A row with no icon — the
    // "rest of the list" row — skips it and the label takes the whole width.
    if (r.icon != 0) {
        val icon = ImageView(this)
        icon.setImageResource(r.icon)
        icon.imageTintList = android.content.res.ColorStateList.valueOf(
            themeColor(if (r.muted) R.attr.maatTextSecondary else R.attr.maatAccent2)
        )
        icon.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        // الأيقونة 23 في البنود و20 في اللي تحت، والنص 15 في البنود و12.5 تحت.
        // The icon is 23dp in the rows and 20dp at the foot, the label 15 in the rows and 12.5 below.
        val iconSize = if (r.muted) 20 else 23
        content.addView(icon, LinearLayout.LayoutParams(dp(iconSize), dp(iconSize)).also { it.marginEnd = dp(14) })
    }
    val label = TextView(this)
    label.setTextAppearance(if (r.muted) R.style.Maat_Caption else R.style.Maat_Subtitle)
    label.text = r.label
    label.textSize = if (r.muted) 12.5f else 15f
    // ألوان الملف للثيم الفاتح: أسفل اللوحة #8E8A7C والصف المحدد #3E3B33، والباقي لون النص؛
    // والكحلي بيفضل بتوكناته زي ما هي.
    // The design file's colours for the light theme: the foot of the panel #8E8A7C, the selected
    // row #3E3B33, and the rest the text colour; navy keeps its own tokens as they are.
    label.setTextColor(
        when {
            com.maat.legal.util.ThemeManager.isDark(this) -> themeColor(if (r.muted) R.attr.maatTextSecondary else R.attr.maatText)
            r.muted -> 0xFF8E8A7C.toInt()
            active -> 0xFF3E3B33.toInt()
            else -> themeColor(R.attr.maatText)
        }
    )
    if (active) label.setTypeface(label.typeface, Typeface.BOLD)
    content.addView(label, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
    row.addView(content, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

    if (active) {
        // الشريط في أقصى اليسار فعليًا: آخر عنصر في الصف، وفي العربي آخر عنصر هو الأيسر.
        // The bar at the physical far left: the last child of the row, which is the left in Arabic.
        val bar = View(this)
        bar.setBackgroundColor(themeColor(R.attr.maatAccent2))
        val barLp = LinearLayout.LayoutParams(dp(20), dp(3))
        barLp.marginEnd = dp(5)
        barLp.gravity = Gravity.CENTER_VERTICAL
        row.addView(bar, barLp)
    }

    row.setOnClickListener {
        closeDrawer()
        if (r.tab != null) select(r.tab) else r.open?.invoke()
    }
    return row
}

/**
 * السطر اللي بيفتح ويقفل باقي القائمة. الاسم بيقول الحالة اللي هو عليها، والوصف المسموع بيقول
 * كام بند مستخبي، فمستخدم قارئ الشاشة بيعرف إن فيه حاجات تحت قبل ما يدوس.
 * The row that opens and closes the rest of the list. Its name says which state it is in and the
 * spoken description says how many rows are hidden, so a screen-reader user knows there is more
 * before tapping.
 */
internal fun MainActivity.menuToggleView(hidden: Int): View {
    val label = if (menuExpanded) getString(R.string.menu_less) else getString(R.string.menu_more)
    val row = menuRowView(MenuRow(label, 0), false)
    row.tag = TAG_MENU_TOGGLE
    row.contentDescription = if (menuExpanded) {
        getString(R.string.menu_less_desc)
    } else {
        getString(R.string.menu_more_desc, hidden.toArabicDigits())
    }
    row.setOnClickListener {
        menuExpanded = !menuExpanded
        buildMenu()
        val box = binding.drawerItems
        val target = if (menuExpanded) box.findViewWithTag<View>(TAG_MENU_FIRST_EXTRA) else box.findViewWithTag<View>(TAG_MENU_TOGGLE)
        target?.post { target.requestFocus() }
        AccessibilityHelper.announce(
            this,
            getString(if (menuExpanded) R.string.menu_expanded else R.string.menu_collapsed)
        )
    }
    return row
}

internal fun MainActivity.themeColor(attr: Int): Int {
    val a = theme.obtainStyledAttributes(intArrayOf(attr))
    val c = a.getColor(0, 0)
    a.recycle()
    return c
}

/** Called when the account changes, so the teacher and admin rows appear or disappear. */
internal fun MainActivity.refreshMenu() {
    buildMenu()
}
