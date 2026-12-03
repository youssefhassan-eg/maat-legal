package com.maat.legal.model

/** A landmark ruling, split into the four screen-reader sections. */
data class LegalCase(
    val caseId: String,
    val court: String,
    val year: String,
    val category: String,
    val title: String,
    val facts: String,
    val defenses: String,
    val legalBasis: String,
    val ruling: String
)
