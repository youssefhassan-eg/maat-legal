package com.maat.legal.model

/** Metadata for one law in the encyclopedia (Constitution, Code, Regulation). */
data class LawDocument(
    val lawId: String,
    val lawTitle: String,
    val hierarchyLevel: Int,
    val hierarchyLabel: String,
    val lastUpdated: String,
    /** "قانون رقم ١٣١ لسنة ١٩٤٨". Blank when the file does not give one. */
    val instrument: String = "",
    val section: String = "",
    val sectionOrder: Int = 99,
    /** Articles in the real instrument; 0 when unknown. */
    val totalArticles: Int = 0,
    /** Articles actually bundled in the app. */
    val articleCount: Int = 0,
    val sourceNote: String = "",
    val sourceUrl: String = "",
    /** 1 official, 0 unofficial, -1 not stated. */
    val sourceOfficial: Int = -1,
    val lastVerifiedAt: String = "",
    val statusLine: String = "",
    val statusWarn: Boolean = false,
    /**
     * القانون ساري فعلًا؟ الحقل ده هو اللي بيحدد لافتة «لم يبدأ سريانه»، مش [statusWarn]، لأن
     * [statusWarn] بيتشال كمان لما يكون النص نفسه مش مقابَل والقانون ساري.
     * Is the law actually in force? This field, not [statusWarn], decides the "not yet in force"
     * badge: [statusWarn] is also set when the law is in force but its text was never compared.
     */
    val inForce: Boolean = true,
    /** Provenance lines separated by newlines. */
    val notices: String = "",
    val verification: String = ""
)

/** A top-level group in the encyclopedia, derived from the law files. */
data class LawSection(val title: String, val lawCount: Int)
