package com.maat.legal.guide

import com.maat.legal.R

/**
 * نصوص الدليل وأرقامه، مفصولة عن السجل حتى يبقى السجل صغيرًا ويُقرأ في صفحة واحدة. كل نص هنا مفتاح
 * مورد، لا جملة مكتوبة، فمافيش نص بيتكرر في مكانين.
 *
 * The guide's text and numbers, kept apart from the registry so the registry stays small enough to
 * read on one page. Every string here is a resource key, never a written sentence, so no text lives
 * in two places.
 */

/**
 * جولة أول التشغيل: خمس شاشات، هدفها أربع مهارات في أول خمس دقائق: يفتح قانونًا، ويبحث، ويحفظ،
 * ويسمع. الجولة تُعاد من الإعدادات، ونصها كله في موارد النصوص.
 *
 * The first-run tour: five screens whose goal is four skills in the first five minutes: open a law,
 * search, save, and listen. It can be replayed from settings, and all its text lives in string
 * resources.
 */
internal val GUIDE_TOUR: List<GuidePage> = listOf(
    GuidePage(
        title = R.string.guide_tour_1_title,
        sentence = R.string.guide_tour_1_sentence,
        points = listOf(
            R.string.guide_tour_1_point_1,
            R.string.guide_tour_1_point_2,
            R.string.guide_tour_1_point_3
        )
    ),
    GuidePage(
        title = R.string.guide_tour_2_title,
        sentence = R.string.guide_tour_2_sentence,
        points = listOf(
            R.string.guide_tour_2_point_1,
            R.string.guide_tour_2_point_2,
            R.string.guide_tour_2_point_3,
            R.string.guide_tour_2_point_4
        )
    ),
    GuidePage(
        title = R.string.guide_tour_3_title,
        sentence = R.string.guide_tour_3_sentence,
        points = listOf(
            R.string.guide_tour_3_point_1,
            R.string.guide_tour_3_point_2,
            R.string.guide_tour_3_point_3
        )
    ),
    GuidePage(
        title = R.string.guide_tour_4_title,
        sentence = R.string.guide_tour_4_sentence,
        points = listOf(
            R.string.guide_tour_4_point_1,
            R.string.guide_tour_4_point_2,
            R.string.guide_tour_4_point_3
        )
    ),
    GuidePage(
        title = R.string.guide_tour_5_title,
        sentence = R.string.guide_tour_5_sentence,
        points = listOf(
            R.string.guide_tour_5_point_1,
            R.string.guide_tour_5_point_2,
            R.string.guide_tour_5_point_3
        )
    )
)

/** المهام كما تُعرض، مجموعة تحت بعضها في الفهرس. / The tasks, grouped in the index. */
internal val GUIDE_TOPICS: List<GuideTopic> = listOf(
    GuideTopic(
        id = "account",
        group = GuideGroup.START,
        screens = setOf(GuideScreen.AUTH, GuideScreen.ACCESS_CODE, GuideScreen.PROFILE, GuideScreen.EDIT_PROFILE),
        roles = GuideRole.ALL,
        title = R.string.guide_account_title,
        start = R.string.guide_account_start,
        steps = listOf(
            R.string.guide_account_step_1,
            R.string.guide_account_step_2,
            R.string.guide_account_step_3,
            R.string.guide_account_step_4,
            R.string.guide_account_step_5,
            R.string.guide_account_step_6,
        ),
        heard = listOf(
            R.string.guide_account_heard_1,
            R.string.guide_account_heard_2,
            R.string.guide_account_heard_3,
            R.string.guide_account_heard_4,
            R.string.guide_account_heard_5,
        ),
        problems = listOf(
            GuideProblem(R.string.guide_account_problem_1, R.string.guide_account_fix_1),
            GuideProblem(R.string.guide_account_problem_2, R.string.guide_account_fix_2),
            GuideProblem(R.string.guide_account_problem_3, R.string.guide_account_fix_3),
        ),
        rolesText = R.string.guide_account_roles
    ),
    GuideTopic(
        id = "search",
        group = GuideGroup.START,
        screens = setOf(GuideScreen.HOME),
        roles = GuideRole.ALL,
        title = R.string.guide_search_title,
        start = R.string.guide_search_start,
        steps = listOf(
            R.string.guide_search_step_1,
            R.string.guide_search_step_2,
            R.string.guide_search_step_3,
            R.string.guide_search_step_4,
            R.string.guide_search_step_5,
            R.string.guide_search_step_6,
        ),
        heard = listOf(
            R.string.guide_search_heard_1,
            R.string.guide_search_heard_2,
            R.string.guide_search_heard_3,
            R.string.guide_search_heard_4,
        ),
        problems = listOf(
            GuideProblem(R.string.guide_search_problem_1, R.string.guide_search_fix_1),
            GuideProblem(R.string.guide_search_problem_2, R.string.guide_search_fix_2),
        ),
        rolesText = R.string.guide_search_roles
    ),
    GuideTopic(
        id = "browse",
        group = GuideGroup.START,
        screens = setOf(GuideScreen.SECTIONS, GuideScreen.ARTICLE),
        roles = GuideRole.ALL,
        title = R.string.guide_browse_title,
        start = R.string.guide_browse_start,
        steps = listOf(
            R.string.guide_browse_step_1,
            R.string.guide_browse_step_2,
            R.string.guide_browse_step_3,
            R.string.guide_browse_step_4,
            R.string.guide_browse_step_5,
        ),
        heard = listOf(
            R.string.guide_browse_heard_1,
            R.string.guide_browse_heard_2,
            R.string.guide_browse_heard_3,
            R.string.guide_browse_heard_4,
        ),
        problems = listOf(
            GuideProblem(R.string.guide_browse_problem_1, R.string.guide_browse_fix_1),
        ),
        rolesText = R.string.guide_browse_roles
    ),
    GuideTopic(
        id = "read_article",
        group = GuideGroup.READ,
        screens = setOf(GuideScreen.ARTICLE),
        roles = GuideRole.ALL,
        title = R.string.guide_read_article_title,
        start = R.string.guide_read_article_start,
        steps = listOf(
            R.string.guide_read_article_step_1,
            R.string.guide_read_article_step_2,
            R.string.guide_read_article_step_3,
            R.string.guide_read_article_step_4,
            R.string.guide_read_article_step_5,
            R.string.guide_read_article_step_6,
            R.string.guide_read_article_step_7,
            R.string.guide_read_article_step_8,
        ),
        heard = listOf(
            R.string.guide_read_article_heard_1,
            R.string.guide_read_article_heard_2,
            R.string.guide_read_article_heard_3,
            R.string.guide_read_article_heard_4,
            R.string.guide_read_article_heard_5,
        ),
        problems = listOf(
            GuideProblem(R.string.guide_read_article_problem_1, R.string.guide_read_article_fix_1),
            GuideProblem(R.string.guide_read_article_problem_2, R.string.guide_read_article_fix_2),
        ),
        rolesText = R.string.guide_read_article_roles
    ),
    GuideTopic(
        id = "save",
        group = GuideGroup.READ,
        screens = setOf(GuideScreen.FAVORITES),
        roles = GuideRole.ALL,
        title = R.string.guide_save_title,
        start = R.string.guide_save_start,
        steps = listOf(
            R.string.guide_save_step_1,
            R.string.guide_save_step_2,
            R.string.guide_save_step_3,
            R.string.guide_save_step_4,
            R.string.guide_save_step_5,
            R.string.guide_save_step_6,
        ),
        heard = listOf(
            R.string.guide_save_heard_1,
            R.string.guide_save_heard_2,
            R.string.guide_save_heard_3,
            R.string.guide_save_heard_4,
        ),
        problems = listOf(
            GuideProblem(R.string.guide_save_problem_1, R.string.guide_save_fix_1),
            GuideProblem(R.string.guide_save_problem_2, R.string.guide_save_fix_2),
        ),
        rolesText = R.string.guide_save_roles
    ),
    GuideTopic(
        id = "memo",
        group = GuideGroup.READ,
        screens = setOf(GuideScreen.MEMO),
        roles = GuideRole.ALL,
        title = R.string.guide_memo_title,
        start = R.string.guide_memo_start,
        steps = listOf(
            R.string.guide_memo_step_1,
            R.string.guide_memo_step_2,
            R.string.guide_memo_step_3,
            R.string.guide_memo_step_4,
            R.string.guide_memo_step_5,
            R.string.guide_memo_step_6,
        ),
        heard = listOf(
            R.string.guide_memo_heard_1,
            R.string.guide_memo_heard_2,
            R.string.guide_memo_heard_3,
        ),
        problems = listOf(
            GuideProblem(R.string.guide_memo_problem_1, R.string.guide_memo_fix_1),
        ),
        rolesText = R.string.guide_memo_roles
    ),
    GuideTopic(
        id = "precedents",
        group = GuideGroup.READ,
        screens = setOf(GuideScreen.CASES, GuideScreen.DEFINITIONS),
        roles = GuideRole.ALL,
        title = R.string.guide_precedents_title,
        start = R.string.guide_precedents_start,
        steps = listOf(
            R.string.guide_precedents_step_1,
            R.string.guide_precedents_step_2,
            R.string.guide_precedents_step_3,
            R.string.guide_precedents_step_4,
            R.string.guide_precedents_step_5,
        ),
        heard = listOf(
            R.string.guide_precedents_heard_1,
            R.string.guide_precedents_heard_2,
            R.string.guide_precedents_heard_3,
            R.string.guide_precedents_heard_4,
        ),
        problems = listOf(
            GuideProblem(R.string.guide_precedents_problem_1, R.string.guide_precedents_fix_1),
        ),
        rolesText = R.string.guide_precedents_roles
    ),
    GuideTopic(
        id = "foreign",
        group = GuideGroup.READ,
        screens = setOf(GuideScreen.FOREIGN_LAW, GuideScreen.US_CONSTITUTION, GuideScreen.CONSTITUTION),
        roles = GuideRole.ALL,
        title = R.string.guide_foreign_title,
        start = R.string.guide_foreign_start,
        steps = listOf(
            R.string.guide_foreign_step_1,
            R.string.guide_foreign_step_2,
            R.string.guide_foreign_step_3,
            R.string.guide_foreign_step_4,
            R.string.guide_foreign_step_5,
            R.string.guide_foreign_step_6,
            R.string.guide_foreign_step_7,
        ),
        heard = listOf(
            R.string.guide_foreign_heard_1,
            R.string.guide_foreign_heard_2,
            R.string.guide_foreign_heard_3,
            R.string.guide_foreign_heard_4,
            R.string.guide_foreign_heard_5,
        ),
        problems = listOf(
            GuideProblem(R.string.guide_foreign_problem_1, R.string.guide_foreign_fix_1),
            GuideProblem(R.string.guide_foreign_problem_2, R.string.guide_foreign_fix_2),
            GuideProblem(R.string.guide_foreign_problem_3, R.string.guide_foreign_fix_3),
        ),
        rolesText = R.string.guide_foreign_roles
    ),
    GuideTopic(
        id = "study",
        group = GuideGroup.STUDY,
        screens = setOf(GuideScreen.LESSONS, GuideScreen.LESSON),
        roles = setOf(GuideRole.STUDENT),
        title = R.string.guide_study_title,
        start = R.string.guide_study_start,
        steps = listOf(
            R.string.guide_study_step_1,
            R.string.guide_study_step_2,
            R.string.guide_study_step_3,
            R.string.guide_study_step_4,
            R.string.guide_study_step_5,
            R.string.guide_study_step_6,
            R.string.guide_study_step_7,
        ),
        heard = listOf(
            R.string.guide_study_heard_1,
            R.string.guide_study_heard_2,
            R.string.guide_study_heard_3,
            R.string.guide_study_heard_4,
            R.string.guide_study_heard_5,
        ),
        problems = listOf(
            GuideProblem(R.string.guide_study_problem_1, R.string.guide_study_fix_1),
            GuideProblem(R.string.guide_study_problem_2, R.string.guide_study_fix_2),
        ),
        rolesText = R.string.guide_study_roles
    ),
    GuideTopic(
        id = "ask",
        group = GuideGroup.STUDY,
        screens = setOf(GuideScreen.QBANK, GuideScreen.ASSISTANT),
        roles = GuideRole.ALL,
        title = R.string.guide_ask_title,
        start = R.string.guide_ask_start,
        steps = listOf(
            R.string.guide_ask_step_1,
            R.string.guide_ask_step_2,
            R.string.guide_ask_step_3,
            R.string.guide_ask_step_4,
            R.string.guide_ask_step_5,
        ),
        heard = listOf(
            R.string.guide_ask_heard_1,
            R.string.guide_ask_heard_2,
            R.string.guide_ask_heard_3,
            R.string.guide_ask_heard_4,
        ),
        problems = listOf(
            GuideProblem(R.string.guide_ask_problem_1, R.string.guide_ask_fix_1),
            GuideProblem(R.string.guide_ask_problem_2, R.string.guide_ask_fix_2),
        ),
        rolesText = R.string.guide_ask_roles
    ),
    GuideTopic(
        id = "listen",
        group = GuideGroup.STUDY,
        screens = setOf(GuideScreen.LECTURES, GuideScreen.LECTURE_PLAYER),
        roles = GuideRole.ALL,
        title = R.string.guide_listen_title,
        start = R.string.guide_listen_start,
        steps = listOf(
            R.string.guide_listen_step_1,
            R.string.guide_listen_step_2,
            R.string.guide_listen_step_3,
            R.string.guide_listen_step_4,
            R.string.guide_listen_step_5,
        ),
        heard = listOf(
            R.string.guide_listen_heard_1,
            R.string.guide_listen_heard_2,
            R.string.guide_listen_heard_3,
            R.string.guide_listen_heard_4,
        ),
        problems = listOf(
            GuideProblem(R.string.guide_listen_problem_1, R.string.guide_listen_fix_1),
            GuideProblem(R.string.guide_listen_problem_2, R.string.guide_listen_fix_2),
        ),
        rolesText = R.string.guide_listen_roles
    ),
    GuideTopic(
        id = "record",
        group = GuideGroup.STUDY,
        screens = setOf(GuideScreen.RECORDER),
        roles = setOf(GuideRole.TEACHER, GuideRole.ADMIN),
        title = R.string.guide_record_title,
        start = R.string.guide_record_start,
        steps = listOf(
            R.string.guide_record_step_1,
            R.string.guide_record_step_2,
            R.string.guide_record_step_3,
            R.string.guide_record_step_4,
            R.string.guide_record_step_5,
        ),
        heard = listOf(
            R.string.guide_record_heard_1,
            R.string.guide_record_heard_2,
            R.string.guide_record_heard_3,
        ),
        problems = listOf(
            GuideProblem(R.string.guide_record_problem_1, R.string.guide_record_fix_1),
            GuideProblem(R.string.guide_record_problem_2, R.string.guide_record_fix_2),
        ),
        rolesText = R.string.guide_record_roles
    ),
    GuideTopic(
        id = "talk",
        group = GuideGroup.WORK,
        screens = setOf(GuideScreen.CONTACTS, GuideScreen.TEACHERS, GuideScreen.MESSAGES, GuideScreen.CALL, GuideScreen.CALL_ADD),
        roles = GuideRole.ALL,
        title = R.string.guide_talk_title,
        start = R.string.guide_talk_start,
        steps = listOf(
            R.string.guide_talk_step_1,
            R.string.guide_talk_step_2,
            R.string.guide_talk_step_3,
            R.string.guide_talk_step_4,
            R.string.guide_talk_step_5,
            R.string.guide_talk_step_6,
        ),
        heard = listOf(
            R.string.guide_talk_heard_1,
            R.string.guide_talk_heard_2,
            R.string.guide_talk_heard_3,
            R.string.guide_talk_heard_4,
            R.string.guide_talk_heard_5,
        ),
        problems = listOf(
            GuideProblem(R.string.guide_talk_problem_1, R.string.guide_talk_fix_1),
            GuideProblem(R.string.guide_talk_problem_2, R.string.guide_talk_fix_2),
        ),
        rolesText = R.string.guide_talk_roles
    ),
    GuideTopic(
        id = "assignments",
        group = GuideGroup.WORK,
        screens = setOf(GuideScreen.ASSIGNMENTS, GuideScreen.NEW_ASSIGNMENTS, GuideScreen.NOTIFICATIONS, GuideScreen.STUDENT_FILE, GuideScreen.TEACHER_PANEL, GuideScreen.ADMIN_PANEL),
        roles = GuideRole.ALL,
        title = R.string.guide_assignments_title,
        start = R.string.guide_assignments_start,
        steps = listOf(
            R.string.guide_assignments_step_1,
            R.string.guide_assignments_step_2,
            R.string.guide_assignments_step_3,
            R.string.guide_assignments_step_4,
            R.string.guide_assignments_step_5,
            R.string.guide_assignments_step_6,
        ),
        heard = listOf(
            R.string.guide_assignments_heard_1,
            R.string.guide_assignments_heard_2,
            R.string.guide_assignments_heard_3,
            R.string.guide_assignments_heard_4,
            R.string.guide_assignments_heard_5,
        ),
        problems = listOf(
            GuideProblem(R.string.guide_assignments_problem_1, R.string.guide_assignments_fix_1),
            GuideProblem(R.string.guide_assignments_problem_2, R.string.guide_assignments_fix_2),
        ),
        rolesText = R.string.guide_assignments_roles
    ),
    GuideTopic(
        id = "deadline",
        group = GuideGroup.WORK,
        screens = setOf(GuideScreen.DEADLINE),
        roles = GuideRole.ALL,
        title = R.string.guide_deadline_title,
        start = R.string.guide_deadline_start,
        steps = listOf(
            R.string.guide_deadline_step_1,
            R.string.guide_deadline_step_2,
            R.string.guide_deadline_step_3,
            R.string.guide_deadline_step_4,
            R.string.guide_deadline_step_5,
        ),
        heard = listOf(
            R.string.guide_deadline_heard_1,
            R.string.guide_deadline_heard_2,
            R.string.guide_deadline_heard_3,
            R.string.guide_deadline_heard_4,
        ),
        problems = listOf(
            GuideProblem(R.string.guide_deadline_problem_1, R.string.guide_deadline_fix_1),
            GuideProblem(R.string.guide_deadline_problem_2, R.string.guide_deadline_fix_2),
        ),
        rolesText = R.string.guide_deadline_roles
    ),
    GuideTopic(
        id = "fees",
        group = GuideGroup.WORK,
        screens = setOf(GuideScreen.FEES),
        roles = GuideRole.ALL,
        title = R.string.guide_fees_title,
        start = R.string.guide_fees_start,
        steps = listOf(
            R.string.guide_fees_step_1,
            R.string.guide_fees_step_2,
            R.string.guide_fees_step_3,
            R.string.guide_fees_step_4,
        ),
        heard = listOf(
            R.string.guide_fees_heard_1,
            R.string.guide_fees_heard_2,
            R.string.guide_fees_heard_3,
        ),
        problems = listOf(
            GuideProblem(R.string.guide_fees_problem_1, R.string.guide_fees_fix_1),
        ),
        rolesText = R.string.guide_fees_roles
    ),
    GuideTopic(
        id = "lawyer",
        group = GuideGroup.WORK,
        screens = setOf(GuideScreen.LAWYER, GuideScreen.CLIENT_FILE, GuideScreen.CASE),
        roles = GuideRole.ALL,
        title = R.string.guide_lawyer_title,
        start = R.string.guide_lawyer_start,
        steps = listOf(
            R.string.guide_lawyer_step_1,
            R.string.guide_lawyer_step_2,
            R.string.guide_lawyer_step_3,
            R.string.guide_lawyer_step_4,
            R.string.guide_lawyer_step_5,
        ),
        heard = listOf(
            R.string.guide_lawyer_heard_1,
            R.string.guide_lawyer_heard_2,
            R.string.guide_lawyer_heard_3,
            R.string.guide_lawyer_heard_4,
        ),
        problems = listOf(
            GuideProblem(R.string.guide_lawyer_problem_1, R.string.guide_lawyer_fix_1),
        ),
        rolesText = R.string.guide_lawyer_roles
    ),
    GuideTopic(
        id = "wtd",
        group = GuideGroup.WORK,
        screens = setOf(GuideScreen.WTD),
        roles = GuideRole.ALL,
        title = R.string.guide_wtd_title,
        start = R.string.guide_wtd_start,
        steps = listOf(
            R.string.guide_wtd_step_1,
            R.string.guide_wtd_step_2,
            R.string.guide_wtd_step_3,
            R.string.guide_wtd_step_4,
        ),
        heard = listOf(
            R.string.guide_wtd_heard_1,
            R.string.guide_wtd_heard_2,
        ),
        problems = listOf(
            GuideProblem(R.string.guide_wtd_problem_1, R.string.guide_wtd_fix_1),
        ),
        rolesText = R.string.guide_wtd_roles
    ),
    GuideTopic(
        id = "settings",
        group = GuideGroup.ACCOUNT,
        screens = setOf(GuideScreen.SETTINGS),
        roles = GuideRole.ALL,
        title = R.string.guide_settings_title,
        start = R.string.guide_settings_start,
        steps = listOf(
            R.string.guide_settings_step_1,
            R.string.guide_settings_step_2,
            R.string.guide_settings_step_3,
            R.string.guide_settings_step_4,
            R.string.guide_settings_step_5,
        ),
        heard = listOf(
            R.string.guide_settings_heard_1,
            R.string.guide_settings_heard_2,
            R.string.guide_settings_heard_3,
            R.string.guide_settings_heard_4,
        ),
        problems = listOf(
            GuideProblem(R.string.guide_settings_problem_1, R.string.guide_settings_fix_1),
            GuideProblem(R.string.guide_settings_problem_2, R.string.guide_settings_fix_2),
        ),
        rolesText = R.string.guide_settings_roles
    ),
    GuideTopic(
        id = "update",
        group = GuideGroup.ACCOUNT,
        screens = setOf(GuideScreen.SETTINGS, GuideScreen.UPDATE, GuideScreen.UPDATE_PROMPT),
        roles = GuideRole.ALL,
        title = R.string.guide_update_title,
        start = R.string.guide_update_start,
        steps = listOf(
            R.string.guide_update_step_1,
            R.string.guide_update_step_2,
            R.string.guide_update_step_3,
            R.string.guide_update_step_4,
            R.string.guide_update_step_5,
            R.string.guide_update_step_6,
        ),
        heard = listOf(
            R.string.guide_update_heard_1,
            R.string.guide_update_heard_2,
            R.string.guide_update_heard_3,
            R.string.guide_update_heard_4,
            R.string.guide_update_heard_5,
            R.string.guide_update_heard_6,
        ),
        problems = listOf(
            GuideProblem(R.string.guide_update_problem_1, R.string.guide_update_fix_1),
            GuideProblem(R.string.guide_update_problem_2, R.string.guide_update_fix_2),
            GuideProblem(R.string.guide_update_problem_3, R.string.guide_update_fix_3),
        ),
        rolesText = R.string.guide_update_roles
    ),
    GuideTopic(
        id = "about",
        group = GuideGroup.ACCOUNT,
        screens = setOf(GuideScreen.SOURCES, GuideScreen.ABOUT),
        roles = GuideRole.ALL,
        title = R.string.guide_about_title,
        start = R.string.guide_about_start,
        steps = listOf(
            R.string.guide_about_step_1,
            R.string.guide_about_step_2,
            R.string.guide_about_step_3,
            R.string.guide_about_step_4,
        ),
        heard = listOf(
            R.string.guide_about_heard_1,
            R.string.guide_about_heard_2,
            R.string.guide_about_heard_3,
        ),
        problems = listOf(
            GuideProblem(R.string.guide_about_problem_1, R.string.guide_about_fix_1),
        ),
        rolesText = R.string.guide_about_roles
    ),
    GuideTopic(
        id = "screen_reader",
        group = GuideGroup.START,
        screens = emptySet(),
        roles = GuideRole.ALL,
        title = R.string.guide_screen_reader_title,
        start = R.string.guide_screen_reader_start,
        steps = listOf(
            R.string.guide_screen_reader_step_1,
            R.string.guide_screen_reader_step_2,
            R.string.guide_screen_reader_step_3,
            R.string.guide_screen_reader_step_4,
            R.string.guide_screen_reader_step_5,
            R.string.guide_screen_reader_step_6,
        ),
        heard = listOf(
            R.string.guide_screen_reader_heard_1,
        ),
        problems = listOf(
            GuideProblem(R.string.guide_screen_reader_problem_1, R.string.guide_screen_reader_fix_1),
        ),
        rolesText = R.string.guide_screen_reader_roles
    ),
    GuideTopic(
        id = "sessions",
        group = GuideGroup.WORK,
        screens = setOf(GuideScreen.SESSION_TABLE),
        roles = GuideRole.ALL,
        title = R.string.guide_sessions_title,
        start = R.string.guide_sessions_start,
        steps = listOf(
            R.string.guide_sessions_step_1,
            R.string.guide_sessions_step_2b,
            R.string.guide_sessions_step_3,
            R.string.guide_sessions_step_4,
            R.string.guide_sessions_step_5,
            R.string.guide_sessions_step_6,
        ),
        heard = listOf(
            R.string.guide_sessions_heard_1,
            R.string.guide_sessions_heard_2,
            R.string.guide_sessions_heard_3,
        ),
        problems = listOf(
            GuideProblem(R.string.guide_sessions_problem_1, R.string.guide_sessions_fix_1),
        ),
        rolesText = null
    ),
)

/**
 * شاشات محجوزة لميزتي ١.٢: «جدول الجلسات» و«أرشيف الموكلين». الترتيب تحت مراجعة الدكتور، فلا شرح
 * لهما بعد، والفحص لا يفشل بسببهما، ولا يظهران في الفهرس.
 *
 * Screens reserved for the 1.2 features: the session table and the client archive. Their order is
 * still being reviewed, so they carry no explanation, the check does not fail on them, and they never
 * appear in the index.
 */
internal val GUIDE_RESERVED: List<GuideReserved> = listOf(
    GuideReserved(GuideScreen.CLIENT_ARCHIVE, "الترتيب تحت مراجعة الدكتور", 49)
)

/**
 * شاشات لا تُشرح داخل الدليل لأنها الدليل نفسه، والسبب مكتوب لكل واحدة.
 * Screens the guide does not explain because they are the guide itself, each with its reason.
 */
internal val GUIDE_EXEMPT: Map<GuideScreen, String> = mapOf(
    GuideScreen.GUIDE_TOUR to "الشاشة هي الجولة نفسها، لا تُشرح داخل الدليل",
    GuideScreen.GUIDE_INDEX to "الشاشة هي فهرس الدليل نفسه"
)
