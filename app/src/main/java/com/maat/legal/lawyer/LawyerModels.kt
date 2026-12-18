package com.maat.legal.lawyer

/**
 * صف الموكل في شاشة الموكلين: الاسم والكود وعدد القضايا. الملاحظات مش هنا، عشان القايمة تفضل
 * خفيفة وماتقراش نص طويل على كل صف.
 *
 * A client row on the clients screen: the name, the code and how many cases. The notes are not
 * here, so the list stays light and does not read a long text on every row.
 */
data class ClientRow(
    val id: String,
    val name: String,
    val code: String,
    val phone: String,
    val caseCount: Int,
    val updatedAt: Long
)

/** ملف الموكل كامل: بياناته ونوتة المحامي عليه. / A client's whole file: their details and the lawyer's note on them. */
data class ClientFile(
    val id: String,
    val name: String,
    val code: String,
    val phone: String,
    val note: String,
    val updatedAt: Long
)

/**
 * اللي بيتكتب في خانات القضية قبل الحفظ: العنوان والنوع والمحكمة والرقم والشرح والملاحظات. بيتجمّع
 * مرة واحدة، فالمخزن ما بياخدش سبعة باراميترات.
 *
 * What is written in a case's fields before saving: the title, the type, the court, the number, the
 * description and the notes. It is put together once, so the store never takes seven parameters.
 */
data class CaseDraft(
    val title: String,
    val caseType: String = "",
    val court: String = "",
    val number: String = "",
    val description: String = "",
    val note: String = ""
)

/** صف القضية في ملف الموكل. / A case row inside a client's file. */
data class CaseRow(
    val id: String,
    val clientId: String,
    val title: String,
    val caseType: String,
    val court: String,
    val number: String,
    val updatedAt: Long
)

/**
 * القضية كاملة: شرح القضية وخانة الملاحظات اللي طلبها الدكتور يوسف (١٣ ديسمبر ٢٠٢٦)، ومعاهم رقم
 * القضية والمحكمة.
 *
 * A whole case: the case description and the notes field Dr. Youssef asked for (13 December 2026),
 * with the case number and the court.
 */
data class CaseFile(
    val id: String,
    val clientId: String,
    val title: String,
    val caseType: String,
    val court: String,
    val number: String,
    val description: String,
    val note: String,
    val updatedAt: Long
)
