package com.maat.legal.model

/**
 * A memo the user drafted and saved. [attachedArticles] holds the full rendered
 * citation text of every attached article, so a saved memo survives a content
 * re-seed that changes article ids.
 */
data class SavedMemo(
    val id: Long = 0L,
    val templateId: String,
    val title: String,
    val senderName: String,
    val senderCapacity: String = "",
    val organization: String,
    val recipient: String,
    val facts: String,
    val attachedArticles: String,
    val datePrefix: String,
    val dateDay: String,
    val dateMonth: String,
    val dateYear: String,
    val fullRenderedText: String,
    val pdfFilePath: String? = null,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)
