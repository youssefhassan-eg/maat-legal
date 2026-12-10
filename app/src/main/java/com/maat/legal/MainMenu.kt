package com.maat.legal

import android.content.Intent
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.maat.legal.util.dp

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
    val open: (() -> Unit)? = null
)

internal fun MainActivity.openDrawer() {
    buildMenu()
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
    rows += MenuRow(getString(R.string.drawer_home), R.drawable.ic_home, tab = MainActivity.HOME)
    rows += MenuRow(getString(R.string.drawer_sections), R.drawable.ic_grid, tab = 0)
    // Recording belongs to the teacher account. The screen and the Firestore rules refuse a
    // student as well, so this row is convenience, never the check.
    if (isTeacher) rows += MenuRow(getString(R.string.drawer_record), R.drawable.ic_mic) {
        requireAccount { startActivity(Intent(this, com.maat.legal.ui.RecorderActivity::class.java)) }
    }
    rows += MenuRow(getString(R.string.drawer_cases), R.drawable.ic_gavel, tab = 2)
    rows += MenuRow(getString(R.string.drawer_memo), R.drawable.ic_note, tab = 1)
    rows += MenuRow(getString(R.string.drawer_lessons), R.drawable.ic_lesson, tab = 3)
    rows += MenuRow(getString(R.string.drawer_defs), R.drawable.ic_book, tab = 5)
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
    rows += MenuRow(getString(R.string.drawer_favorites), R.drawable.ic_bookmark, tab = 4)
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
    rows.forEach { r ->
        val active = r.tab != null && r.tab == current
        box.addView(menuRowView(r, active))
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
    // Icon first so it sits on the right in Arabic, then the label.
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
