package com.maat.legal.util

import com.maat.legal.R

/**
 * خريطة النصوص اللي ليها صيغة مؤنث: المفتاح هو النص المذكر والقيمة هي صيغة المؤنث.
 * القايمة مكتوبة صريحة (مش بالبحث بالاسم) عشان الموارد دي تفضل موجودة بعد تصغير الحجم في نسخة الإصدار.
 *
 * The map of strings that have a feminine form: the key is the masculine string and the value is the
 * feminine one. The list is explicit, not looked up by name, so these resources survive resource
 * shrinking in a release build.
 */
object GenderedStrings {
    val pairs: Map<Int, Int> = mapOf(
        R.string.auth_email_taken to R.string.auth_email_taken_female,
        R.string.auth_need_fields to R.string.auth_need_fields_female,
        R.string.cases_hint to R.string.cases_hint_female,
        R.string.choose_template to R.string.choose_template_female,
        R.string.disclaimer to R.string.disclaimer_female,
        R.string.essay_hint to R.string.essay_hint_female,
        R.string.essay_need_text to R.string.essay_need_text_female,
        R.string.exam_all_answered to R.string.exam_all_answered_female,
        R.string.lesson_locked_low to R.string.lesson_locked_low_female,
        R.string.lesson_status_locked to R.string.lesson_status_locked_female,
        R.string.lesson_status_open to R.string.lesson_status_open_female,
        R.string.lesson_status_open_signed to R.string.lesson_status_open_signed_female,
        R.string.memo_templates_hint to R.string.memo_templates_hint_female,
        R.string.review_advice to R.string.review_advice_female,
        R.string.search_bar_hint to R.string.search_bar_hint_female,
        R.string.search_empty to R.string.search_empty_female,
        R.string.search_hint to R.string.search_hint_female,
        R.string.send_need_text to R.string.send_need_text_female,
        R.string.settings_theme_hint to R.string.settings_theme_hint_female,
        R.string.smart_count to R.string.smart_count_female,
        R.string.smart_enter_query to R.string.smart_enter_query_female,
        R.string.smart_none to R.string.smart_none_female,
        R.string.smart_search_button to R.string.smart_search_button_female,
        R.string.smart_voice_empty to R.string.smart_voice_empty_female,
        R.string.smart_voice_unavailable to R.string.smart_voice_unavailable_female,
        R.string.sources_footer to R.string.sources_footer_female,
        R.string.sources_intro to R.string.sources_intro_female,
        R.string.sources_link_row to R.string.sources_link_row_female,
        R.string.contacts_message to R.string.contacts_message_female,
        R.string.qbank_search_hint to R.string.qbank_search_hint_female,
        R.string.lesson_summary_edit to R.string.lesson_summary_edit_female,
        R.string.lesson_summary_hint to R.string.lesson_summary_hint_female,
        R.string.ai_hint to R.string.ai_hint_female,
        R.string.ai_send to R.string.ai_send_female,
        R.string.ai_empty to R.string.ai_empty_female,
        R.string.rulings_site_desc to R.string.rulings_site_desc_female,
        R.string.case_mksegypt_desc to R.string.case_mksegypt_desc_female
    )
}
