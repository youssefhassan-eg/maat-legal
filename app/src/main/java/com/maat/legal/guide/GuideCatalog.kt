package com.maat.legal.guide

import com.maat.legal.R

/**
 * أدوار الحساب كما تظهر في الدليل: طالب، ومعلم، ومدير. والخريج مذكور في نص «فروق الأدوار»
 * بدل تصفية منفصلة، لأن شاشة الدليل لا تقرأ الملف الشخصي كله لمجرد عرض فهرس.
 *
 * The account roles as the guide shows them: student, teacher and admin. A graduate is named in the
 * "role differences" text instead of being filtered separately, because the guide screen does not
 * read the whole profile just to draw an index.
 */
enum class GuideRole {
    STUDENT, TEACHER, ADMIN;

    companion object {
        /** كل الأدوار: للفهرس الذي يظهر للجميع. / Every role: for an index that everyone sees. */
        val ALL: Set<GuideRole> = setOf(STUDENT, TEACHER, ADMIN)
    }
}

/**
 * كل سطح يذكره الدليل. الاسم هنا هو المفتاح الذي يربط الشرح بالشاشة، والفحص يقارنه بالنشاطات
 * الموجودة فعلًا في البيان، فأي شاشة جديدة تُضاف بلا مدخل تُفشل الفحص.
 *
 * Every surface the guide can name. The name here is the key that ties an explanation to a screen,
 * and the check compares it with the activities actually present in the manifest, so a new screen
 * added with no entry fails the check.
 */
enum class GuideScreen {
    HOME, SECTIONS, ARTICLE, FAVORITES, MEMO, LESSONS, LESSON, DEFINITIONS, CASES,
    FOREIGN_LAW, US_CONSTITUTION, CONSTITUTION, QBANK,
    ASSISTANT, WTD, DEADLINE, FEES, LAWYER, CLIENT_FILE, CASE, LECTURES, LECTURE_PLAYER, RECORDER,
    CONTACTS, TEACHERS, MESSAGES, CALL, CALL_ADD, ASSIGNMENTS, NEW_ASSIGNMENTS, NOTIFICATIONS,
    STUDENT_FILE, TEACHER_PANEL, ADMIN_PANEL, ACCESS_CODE, PROFILE, EDIT_PROFILE, SETTINGS,
    SOURCES, ABOUT, UPDATE, UPDATE_PROMPT, AUTH, SESSION_TABLE, CLIENT_ARCHIVE, GUIDE_TOUR, GUIDE_INDEX
}

/** مجموعات الفهرس الخمس، ولكل واحدة عنوانها من موارد النصوص. / The index's five groups. */
enum class GuideGroup(val titleRes: Int) {
    START(R.string.guide_group_START),
    READ(R.string.guide_group_READ),
    STUDY(R.string.guide_group_STUDY),
    WORK(R.string.guide_group_WORK),
    ACCOUNT(R.string.guide_group_ACCOUNT)
}

/** خطأ في التطبيق وحلّه، كما يُقرآن في شاشة الموضوع. / One problem and its fix. */
data class GuideProblem(val what: Int, val fix: Int)

/**
 * مهمة واحدة في الدليل. النصوص كلها مفاتيح موارد، لا نصوص مكتوبة هنا، فالاسم الذي يتغيّر في
 * التطبيق يتغيّر في الدليل معه.
 *
 * One task in the guide. Every string is a resource key, never text written here, so a name that
 * changes in the app changes in the guide with it.
 */
data class GuideTopic(
    val id: String,
    val group: GuideGroup,
    val screens: Set<GuideScreen>,
    val roles: Set<GuideRole>,
    val title: Int,
    val start: Int,
    val steps: List<Int>,
    val heard: List<Int>,
    val problems: List<GuideProblem>,
    val rolesText: Int?
)

/** شاشة واحدة في جولة أول التشغيل. / One screen of the first-run tour. */
data class GuidePage(val title: Int, val sentence: Int, val points: List<Int>)

/** شاشة محجوزة لميزة لم تُقرَّر بعد: تُذكر بلا شرح، والفحص يقبلها بشرط السبب. */
/** A screen reserved for a feature that is not settled: named with no explanation, accepted with a reason. */
data class GuideReserved(val screen: GuideScreen, val reason: String, val sinceVersion: Int)

/**
 * السجل الواحد: منه يُبنى فهرس الدليل، وبه يقارن الفحص الشاشات والوظائف والنصوص. والنصوص نفسها في
 * `GuideContent.kt` حتى يبقى هذا الملف صغيرًا.
 *
 * The one registry: the guide's index is built from it, and the check compares screens, functions and
 * strings against it. The text itself lives in `GuideContent.kt`, so this file stays small.
 */
object GuideCatalog {

    /**
     * رقم نسخة الدليل. يُرفع كلما تغيّر نص أو مسار، ويُخزَّن في التفضيلات بعد أول عرض للجولة،
     * فمعرفة النسخة التي رآها المستخدم تبقى ممكنة.
     *
     * The guide's version. It rises whenever text or a path changes, and it is stored after the tour
     * is shown, so which version the person saw stays known.
     */
    const val VERSION = 3

    /** حدود الجولة: أربع شاشات على الأقل، وست على الأكثر. / The tour's bounds: four at least, six at most. */
    const val MIN_TOUR = 4
    const val MAX_TOUR = 6

    /** جولة أول التشغيل. / The first-run tour. */
    val tour: List<GuidePage> = GUIDE_TOUR

    /**
     * نصوص أزرار الجولة نفسها: تخطي، والسابق، والتالي، وإنهاء، ورقم الخطوة، وإعلانها لقارئ الشاشة.
     * دي أجزاء من شاشات الجولة مش مواضيع، وكل اسم هنا لازم يبقى موجودًا في موارد النصوص، وإلا فشل
     * الفحص: جولة بلا زر تخطي أو بلا رقم خطوة ما ينفعش تظهر.
     *
     * The tour's own control texts: skip, previous, next, finish, the step counter and the spoken step
     * announcement. These are parts of the tour screens, not topics, and every name here must exist in
     * the string resources or the check fails: a tour with no skip button or no step number must not ship.
     */
    val tourChrome: List<String> = listOf(
        "guide_common_skip",
        "guide_common_prev",
        "guide_common_next",
        "guide_common_finish",
        "guide_step_counter",
        "guide_step_announce"
    )

    /** المهام التي يشرحها الدليل، بترتيبها في الفهرس. / The tasks the guide explains, in index order. */
    val topics: List<GuideTopic> = GUIDE_TOPICS

    /** شاشات محجوزة لميزتي ١.٢، بلا شرح وبسبب مكتوب. / Screens reserved for 1.2, no text and a reason. */
    val reserved: List<GuideReserved> = GUIDE_RESERVED

    /** شاشات لا تُشرح لأنها الدليل نفسه. / Screens not explained because they are the guide itself. */
    val exempt: Map<GuideScreen, String> = GUIDE_EXEMPT

    /**
     * شاشة التطبيق ومكانها من السجل: اسم النشاط كما في البيان، أو اسم المدخل لسطح ليس نشاطًا.
     * المدخل الذي لا ينتهي بـActivity لا يُفحص في البيان.
     *
     * The app's surface and its registry entry: the activity's name as the manifest writes it, or the
     * entry point's name for a surface that is not an activity. An entry not ending in Activity is not
     * checked against the manifest.
     */
    val surfaces: Map<String, GuideScreen> = mapOf(
        "MainActivity" to GuideScreen.HOME,
        "AboutActivity" to GuideScreen.ABOUT,
        "AccessCodeActivity" to GuideScreen.ACCESS_CODE,
        "AdminActivity" to GuideScreen.ADMIN_PANEL,
        "ArticleActivity" to GuideScreen.ARTICLE,
        "AssignmentsActivity" to GuideScreen.ASSIGNMENTS,
        "AssistantActivity" to GuideScreen.ASSISTANT,
        "CallActivity" to GuideScreen.CALL,
        "CallAddActivity" to GuideScreen.CALL_ADD,
        "CaseActivity" to GuideScreen.CASE,
        "ClientFileActivity" to GuideScreen.CLIENT_FILE,
        "ConstitutionActivity" to GuideScreen.CONSTITUTION,
        "ContactsActivity" to GuideScreen.CONTACTS,
        "DeadlineActivity" to GuideScreen.DEADLINE,
        "FeeActivity" to GuideScreen.FEES,
        "DefinitionActivity" to GuideScreen.DEFINITIONS,
        "EditProfileActivity" to GuideScreen.EDIT_PROFILE,
        "ForeignLawActivity" to GuideScreen.FOREIGN_LAW,
        "GuideActivity" to GuideScreen.GUIDE_INDEX,
        "GuideTourActivity" to GuideScreen.GUIDE_TOUR,
        "LawyerActivity" to GuideScreen.LAWYER,
        "SessionActivity" to GuideScreen.SESSION_TABLE,
        "LecturePlayerActivity" to GuideScreen.LECTURE_PLAYER,
        "LecturesActivity" to GuideScreen.LECTURES,
        "LessonActivity" to GuideScreen.LESSON,
        "MemoEditorActivity" to GuideScreen.MEMO,
        "MessagesActivity" to GuideScreen.MESSAGES,
        "NewAssignmentActivity" to GuideScreen.NEW_ASSIGNMENTS,
        "NotificationsActivity" to GuideScreen.NOTIFICATIONS,
        "ProfileActivity" to GuideScreen.PROFILE,
        "QbankActivity" to GuideScreen.QBANK,
        "RecorderActivity" to GuideScreen.RECORDER,
        "SettingsActivity" to GuideScreen.SETTINGS,
        "SourcesActivity" to GuideScreen.SOURCES,
        "StudentFileActivity" to GuideScreen.STUDENT_FILE,
        "TeacherActivity" to GuideScreen.TEACHER_PANEL,
        "TeachersActivity" to GuideScreen.TEACHERS,
        "UpdateActivity" to GuideScreen.UPDATE,
        "UpdatePromptActivity" to GuideScreen.UPDATE_PROMPT,
        "UsConstitutionActivity" to GuideScreen.US_CONSTITUTION,
        "WhatToDoActivity" to GuideScreen.WTD,
        "AuthPrompt" to GuideScreen.AUTH
    )

    /**
     * بنود القائمة الجانبية ومكانها. الفحص يتأكد أن كل بند في `MainMenu.kt` له مدخل هنا، وأن كل
     * مدخل هنا موجود في القائمة، فلا يبقى باب من أبواب التطبيق بلا شرح.
     *
     * The side menu's rows and their entry. The check makes sure every row in `MainMenu.kt` has an
     * entry here and every entry here exists in the menu, so no door of the app stays unexplained.
     */
    val drawerRows: Map<String, GuideScreen> = mapOf(
        "drawer_home" to GuideScreen.HOME,
        "drawer_sections" to GuideScreen.SECTIONS,
        "drawer_cases" to GuideScreen.CASES,
        "drawer_memo" to GuideScreen.MEMO,
        "drawer_lessons" to GuideScreen.LESSONS,
        "drawer_defs" to GuideScreen.DEFINITIONS,
        "foreign_title" to GuideScreen.FOREIGN_LAW,
        "drawer_favorites" to GuideScreen.FAVORITES,
        "drawer_records" to GuideScreen.LECTURES,
        "drawer_record" to GuideScreen.RECORDER,
        "drawer_message_teacher" to GuideScreen.TEACHERS,
        "drawer_messages_teacher" to GuideScreen.MESSAGES,
        "drawer_assign" to GuideScreen.ASSIGNMENTS,
        "drawer_notifications" to GuideScreen.NOTIFICATIONS,
        "drawer_contacts" to GuideScreen.CONTACTS,
        "drawer_code" to GuideScreen.ACCESS_CODE,
        "drawer_teacher_panel" to GuideScreen.TEACHER_PANEL,
        "drawer_admin_panel" to GuideScreen.ADMIN_PANEL,
        "qbank_title" to GuideScreen.QBANK,
        "assistant_title" to GuideScreen.ASSISTANT,
        "wtd_button" to GuideScreen.WTD,
        "deadline_title" to GuideScreen.DEADLINE,
        "drawer_fees" to GuideScreen.FEES,
        "lawyer_title" to GuideScreen.LAWYER,
        "drawer_sessions" to GuideScreen.SESSION_TABLE,
        "settings_button" to GuideScreen.SETTINGS,
        "sources_title" to GuideScreen.SOURCES,
        "about_button" to GuideScreen.ABOUT
    )

    /** المهام التي يراها دور معيّن، بترتيبها في الفهرس. / The tasks a role sees, in index order. */
    fun topicsFor(role: GuideRole): List<GuideTopic> = topics.filter { role in it.roles }

    /** مهمة بمعرّفها، أو لا شيء. / A task by its id, or nothing. */
    fun topic(id: String): GuideTopic? = topics.firstOrNull { it.id == id }
}
