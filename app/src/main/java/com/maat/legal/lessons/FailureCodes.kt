package com.maat.legal.lessons

fun failureCode(t: Throwable): String {
    // الرفض بيتسجل مرة واحدة في «سجل الأخطاء» قبل ما يتحوّل لكود بيتعرض على الشاشة.
    // A refusal is written once into "سجل الأخطاء" before it becomes a code shown on a screen.
    com.maat.legal.ai.AppCheckSetup.noteRejection(t)
    return when (t) {
        is com.google.firebase.firestore.FirebaseFirestoreException -> t.code.name
        is com.google.firebase.auth.FirebaseAuthException -> t.errorCode
        is com.google.firebase.FirebaseNetworkException -> "NETWORK"
        else -> t.message?.takeIf { it.isNotBlank() && it.length < 40 } ?: t.javaClass.simpleName
    }
}

fun adminRoleOf(data: Map<String, Any?>?): Boolean = data?.get("admin") == true

/** مكان دراسة الطالب زي ما هو مكتوب على مستنده. */
