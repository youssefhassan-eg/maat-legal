package com.maat.legal.model

/** A pre-built Egyptian legal memo skeleton with {{PLACEHOLDER}} slots. */
data class MemoTemplate(
    val templateId: String,
    val category: String,
    val title: String,
    val defaultRecipientHint: String,
    val headerFormula: String,
    val bodyStructure: String,
    val closingFormula: String
)
