package com.maat.legal.lessons

data class TeacherMessage(
    val id: String,
    val threadId: String,
    val fromUid: String,
    val fromEmail: String,
    val fromName: String,
    val toUid: String,
    val toEmail: String,
    /** الدرس اللي الرسالة عنه، أو فاضي لو مش عن درس. / The lesson it is about, or empty. */
    val lessonId: String,
    val body: String,
    val sentAt: Long,
    val readAt: Long?,
    /** الكاتب معلم؟ / Whether the writer is the teacher. */
    val fromTeacher: Boolean,
    /**
     * «teacher» لما الطالب يبعت لصندوق المعلمين من غير ما يختار معلم بعينه، وفاضي في كل حالة تانية.
     * "teacher" when a student writes to the teachers' inbox without naming one, empty otherwise.
     */
    val toRole: String = ""
)


/**
 * بطاقة الطالب في دليل الطلبة: الاسم والكلية والجامعة بس، من غير بريد ولا أي حاجة تانية.
 * A student's card in the student directory: name, faculty and university only, no address and
 * nothing else.
 */
/**
 * أقصى درجة للمقال، زي ما المعلم بيصحح على ٠٠١ في شاشة التصحيح.
 * The essay's maximum, the same 100 the teacher grades out of on the grading screen.
 */
const val ESSAY_MAX_SCORE = 100

/**
 * معلم في دليل المعلمين: اسمه وكليته. المستند بيتكتب عند دخوله، والقايمة عند الطالب بتقراه، والطالب
 * بيوصل له بمعرّف حسابه مش ببريده، فالكارت مالوش بريد.
 * A teacher in the teachers' directory: the name and the faculty. The document is written at their
 * sign-in, and the student's list reads it. A student reaches the teacher by the account id, not by
 * the address, so the card carries no address.
 */
data class TeacherCard(
    val uid: String,
    val name: String,
    val faculty: String
)

data class StudentCard(
    val uid: String,
    val name: String,
    val faculty: String,
    val university: String
)

/**
 * علاقة بين طالبين: طلب صداقة لسه مستني، أو صداقة قائمة. [a] و[b] هما الطرفين، و[a] هو الأصغر
 * دايمًا عشان الصف يبقى واحد مهما كان اللي بدأ.
 */
data class Connection(
    val id: String,
    val a: String,
    val b: String,
    val status: String,
    val requestedBy: String,
    val createdAt: Long
) {
    companion object { const val PENDING = "pending"; const val FRIENDS = "friends" }

    /** الطرف التاني. / The other side. */
    fun otherThan(uid: String): String = if (a == uid) b else a
}

/**
 * Work the teacher gives to chosen students. [kind] is "lesson" (finished when the student has submitted that lesson's exam)
 * or "articles" (finished when the student marks it done). [articles] holds "lawId|articleNumber" entries.
 */
data class Assignment(
    val id: String,
    val title: String,
    val kind: String,
    val lessonId: String,
    val articles: List<String>,
    val dueMillis: Long,
    val assignedTo: List<String>
) {
    companion object { const val KIND_LESSON = "lesson"; const val KIND_ARTICLES = "articles" }
}
/** One submission as the teacher list needs it. */
data class SubmissionRow(
    val docId: String,
    val userId: String,
    val lessonId: String,
    val email: String,
    val essay: String?,
    val note: String?,
    /** The exam answers the student gave. The score is worked out from them by [ExamScorer].*/
    val answers: List<SubmittedAnswer>,
    val essayScore: Int?,
    /** When the student first wrote this document. Null when the cloud carries no timestamp.*/
    val createdAtMillis: Long? = null,
    /** When the teacher graded the essay. Null when it was never graded. */
    val gradedAtMillis: Long? = null
)

/** What the student's document holds that the screen shows back. */
data class RemoteSubmission(val essay: String?, val feedback: String?)

/** Everything the lesson screen needs from the cloud. All calls are asynchronous and never throw. */
