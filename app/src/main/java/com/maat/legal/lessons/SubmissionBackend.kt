package com.maat.legal.lessons

import android.content.Context
import android.net.ConnectivityManager

/**
 * One document per student per lesson in the Firestore collection "submissions", id =uid_lessonId.
 * The first write also carries createdAt. Exam and essay writes merge into the same document.
 */
object SubmissionPayload {
    const val COLLECTION = "submissions"

    fun docId(uid: String, lessonId: String) = "${uid}_$lessonId"

    /**
     * معرّف محاولة برقمها: الأولى بلا لاحقة زي ما كانت بالحرف، واللي بعدها `_a2` و`_a3`. المحاولة
     * الأولى مابتتغيّرش عشان بيانات الناس اللي موجودة تفضل مقروءة من غير أي هجرة.
     *
     * An attempt's id: the first carries no suffix, exactly as before, and the ones after it are
     * `_a2`, `_a3`. The first attempt never changes shape, so the data already in the database stays
     * readable with no migration.
     */
    fun docId(uid: String, lessonId: String, attempt: Int): String =
        if (attempt <= 1) docId(uid, lessonId) else docId(uid, lessonId) + "_a" + attempt

    /** رقم المحاولة من معرّفها: 1 للمعرّف الأساسي، و0 لمعرّف مش بتاع الدرس ده. */
    /** An attempt's number from its id: 1 for the base id, and 0 for an id that is not this lesson's. */
    fun attemptOf(uid: String, lessonId: String, docId: String): Int {
        val base = docId(uid, lessonId)
        if (docId == base) return 1
        val tail = docId.removePrefix(base + "_a")
        if (tail == docId) return 0
        return tail.toIntOrNull() ?: 0
    }

    /** أعلى رقم محاولة موجود، و1 لو مفيش أي محاولة بعد. / The highest attempt there is, 1 when there is none yet. */
    fun newestAttempt(uid: String, lessonId: String, ids: Collection<String>): Int =
        ids.map { attemptOf(uid, lessonId, it) }.filter { it > 0 }.maxOrNull() ?: 1

    /**
     * المحاولة اللي الكتابة تروحلها: المحاولة اللي المعلم صححها مابتتكتبش تاني، فالكتابة بعدها بتروح
     * محاولة جديدة، والنص القديم والتصحيح بتاعه بيفضلوا زي ما هما.
     *
     * The attempt a write lands on: the one the teacher graded is never written again, so a write
     * after it opens a new attempt, and the old text with its grade stays exactly as it was.
     */
    fun targetAttempt(newest: Int, newestIsGraded: Boolean): Int =
        if (newestIsGraded) newest + 1 else newest

    /** Fields every write carries. userId is exactly the signed-in uid. */
    private fun base(userId: String, lessonId: String, email: String): MutableMap<String, Any> =
        linkedMapOf("userId" to userId, "lessonId" to lessonId, "email" to email)

    fun exam(userId: String, lessonId: String, email: String, answers: List<AnswerRecord>):Map<String, Any> =
        base(userId, lessonId, email).apply {
            put("answers", answers.map { it.toMap() })
        }

    fun essay(userId: String, lessonId: String, email: String, essay: String): Map<String, Any> =
        base(userId, lessonId, email).apply { put("essay", essay) }
}

/** A short code for a failed call, so the screen can say what actually went wrong instead of a generic message. */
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

data class SignedInUser(
    val uid: String,
    val email: String,
    val name: String = "",
    /** "male" أو "female". */
    val gender: String = "",
    /** تاريخ الميلاد بصيغة yyyy-mm-dd. */
    val birthdate: String = "",
    /** "blind" أو "sighted". */
    val blind: String = ""
)

/** What the cloud says about this account: suspended, approved as a teacher, and the state of its teacher request. */
data class AccountState(
    val suspended: Boolean,
    val approvedTeacher: Boolean,
    val requestStatus: String?,
    /** الدور بييجي من مستند صلاحية محمي في Firestore، مش من إيميل مكتوب في الكود. */
    val admin: Boolean = false,
    /** النوع زي ما هو مكتوب على مستند الحساب: male أو female، وفاضي لو المستند قديم أو ناقص. */
    val gender: String = "",
    /** الاسم والبريد وتاريخ الميلاد وكفيف/مبصر زي ما هما مكتوبين على مستند الحساب. */
    val name: String = "",
    val email: String = "",
    val birthdate: String = "",
    val blind: String = "",
    /** المحافظة والجامعة زي ما هما مكتوبين على مستند المستخدم. */
    val governorate: String = "",
    val university: String = "",
    /** موثّق بكود ولا لأ، ونوع الكود، والكود. الحساب القديم اللي مالوش حقل بيتقري موثّق. */
    val verified: Boolean = true,
    val codeType: String = "",
    val code: String = "",
    /** الكلية زي ما هي مكتوبة على مستند المستخدم. / The faculty as written on the user document. */
    val faculty: String = ""
) {
    /**
     * الستة اللي بيسأل عنهم التسجيل موجودين على المستند: الاسم والنوع وتاريخ الميلاد وكفيف أو مبصر،
     * والمحافظة والجامعة. حساب جوجل بيدخل من غيرهم، فده اللي بيقرر هل خطوة تكميل البيانات لازم
     * تسبق فتح التطبيق.
     */
    val hasProfile: Boolean
        get() = name.isNotEmpty() && gender.isNotEmpty() && birthdate.isNotEmpty() && blind.isNotEmpty()
                && governorate.isNotEmpty() && university.isNotEmpty()
}

/** One registered student as the admin dashboard shows them. */
data class UserRow(
    val uid: String,
    val email: String,
    val name: String,
    val suspended: Boolean,
    val lastSeenMillis: Long?,
    /** المحافظة والجامعة والكلية زي ما الطالب اختارهم. */
    val governorate: String = "",
    val university: String = "",
    val faculty: String = "",
    /** الحساب موثّق بكود، والحسابات القديمة بتتقري موثّقة من غير كود. */
    val verified: Boolean = true,
    /** نوع الكود: student أو graduate، وفاضي للحسابات القديمة. */
    val codeType: String = "",
    /** الكود نفسه زي ما هو محفوظ على المستند. / The code itself as stored on the document. */
    val code: String = ""
)

/**
 * كود دخول: بيتولّد من لوحة الإدارة، ونوعه بيحدد نوع الحساب. كود الخريج مش مربوط بجامعة.
 * An access code: generated from the admin dashboard, and its type sets the account's type. A
 * graduate's code is not tied to a university.
 */
data class AccessCode(
    val code: String,
    val type: String,
    val university: String = "",
    val status: String = STATUS_UNUSED,
    val usedBy: String = "",
    /** إيميل الطالب اللي الكود بتاعه، عشان الأدمن يشوفه وقت التوليد. */
    val email: String = ""
) {
    companion object {
        const val TYPE_STUDENT = "student"
        const val TYPE_GRADUATE = "graduate"
        /** كود المدرّس نوعه teacher. / A teacher's code carries the type teacher. */
        const val TYPE_TEACHER = "teacher"
        /**
         * بادئة كود المدرّس: ٦٠٠. مفيش جامعة واخدة الرقم ده، فكود المدرّس مايتقريش كود طالب،
         * والباقي في ٩xx محجوز للجامعات الجديدة زي ما هو.
         */
        const val TEACHER_PREFIX = "600"
        const val STATUS_UNUSED = "unused"
        const val STATUS_USED = "used"
        /** الكود مش موجود خالص. / The code does not exist at all. */
        const val NOT_FOUND = "CODE_NOT_FOUND"
        /** الكود مستعمل قبل كده. / The code was used before. */
        const val USED = "CODE_USED"
        /** الكود محجوز لحساب تاني. / The code is reserved for another account. */
        const val RESERVED = "CODE_RESERVED"
        /** شكل الكود غلط: كلمة نوع مش من التلاتة. / The code's shape is wrong: a type word that is not one of the three. */
        const val BAD_CODE = "CODE_SHAPE"

        /**
         * اللاحقة اللي في آخر الكود: student أو teacher أو graduate، وفاضية لو الكود أرقام بس.
         * الحروف الكبيرة والصغيرة واحد، والمقارنة بترجّع الكلمة القياسية الصغيرة.
         */
        fun suffixOf(code: String): String {
            val c = code.trim()
            return when {
                c.endsWith(TYPE_TEACHER, ignoreCase = true) -> TYPE_TEACHER
                c.endsWith(TYPE_GRADUATE, ignoreCase = true) -> TYPE_GRADUATE
                c.endsWith(TYPE_STUDENT, ignoreCase = true) -> TYPE_STUDENT
                else -> ""
            }
        }

        /** الكود من غير لاحقته: الأربعتاشر رقم بس. / The code without its suffix: the fourteen digits alone. */
        fun digitsOf(code: String): String {
            val c = code.trim()
            val suffix = suffixOf(c)
            return if (suffix.isEmpty()) c else c.dropLast(suffix.length)
        }

        /**
         * شكل الكود صح ولا لأ: أربعتاشر رقم وبعدهم كلمة من التلاتة، أو أربعتاشر رقم بس (كود قديم).
         * أي كلمة تانية بترجّع false، فاللي بيتكتب بالغلط بيتقال له بدل ما يدور في السحابة على كود
         * مش موجود.
         */
        fun shapeOk(code: String): Boolean {
            val c = code.trim()
            if (suffixOf(c).isEmpty() && c.length != 14) return false
            val digits = digitsOf(c)
            return digits.length == 14 && digits.all { it.isDigit() }
        }
    }
}

/**
 * مستند الصلاحية roles/{uid}: الدور أدمن بس لما admin يكون بوليان true.
 * أي حاجة تانية — المستند مش موجود، أو الحقل نص أو رقم — معناها مش أدمن.
 */
fun adminRoleOf(data: Map<String, Any?>?): Boolean = data?.get("admin") == true

/** مكان دراسة الطالب زي ما هو مكتوب على مستنده. */
data class UserPlace(val governorate: String = "", val university: String = "", val faculty:String = "")

/**
 * طالب الأدمن بيولّد له كود: معرّفه وإيميله ونوع الكود والجامعة. النوع والجامعة بيتحددوا من ملف
 * الطالب نفسه، لأن الكود بقى لكل طالب مش لكل مقعد.
 */
data class CodeTarget(val uid: String, val email: String, val type: String, val university: String)

/** A teacher request waiting for the admin. */
data class TeacherRequest(val uid: String, val email: String, val name: String)

/**
 * رسالة بين طالب ومعلم. [threadId] هو رقم أول رسالة في المحادثة، فالردود كلها بتتجمع تحته،
 * و[toEmail] هو المستلم الوحيد للرد: الرد بيروح لصاحب الرسالة بس.
 */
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
interface SubmissionBackend {

    /**
     * ميثود قراءة مش متعملة في الباك إند بترجع فشل واضح بكود، مش نجاح فاضي. النجاح الفاضي كان
     * بيخلي الشاشة تقول «مفيش حاجة» وهي أصلًا مش عارفة تسأل.
     */
    fun <T> noBackend(done: (Result<T>) -> Unit) {
        done(Result.failure(UnsupportedOperationException(NO_BACKEND)))
    }

    companion object {
        /** كود الفشل اللي بيتعرض على الشاشة وسجل الأخطاء. / The failure code the screen and log show. */
        const val NO_BACKEND = "NO_BACKEND"
        /** جوجل رجّع من غير توكن هوية، فمفيش بيانات اعتماد تتكوّن. */
        const val GOOGLE_NO_TOKEN = "GOOGLE_NO_TOKEN"
    }
    fun currentUser(): SignedInUser?
    fun signIn(email: String, password: String, done: (Result<SignedInUser>) -> Unit)
    fun signUp(email: String, password: String, done: (Result<SignedInUser>) -> Unit)
    /**
     * دخول بحساب جوجل: شاشة جوجل بترجع توكن الهوية، والباك إند بيحوله لبيانات اعتماد ويدخل بيه.
     * زي باقي كتابات الباك إند، مفيش ديفولت: كل باك إند لازم يعملها.
     */
    fun signInWithGoogle(idToken: String, done: (Result<SignedInUser>) -> Unit)
    fun signOut()
    /** Merges [fields] into the student's document; adds createdAt only when the document does not exist yet. */
    fun upsert(user: SignedInUser, lessonId: String, fields: Map<String, Any>, done:(Result<Unit>) -> Unit)
    /** The student's document for the lesson, or null when none. */
    fun fetch(user: SignedInUser, lessonId: String, done: (Result<RemoteSubmission?>) -> Unit)
    /** Whether the signed-in account has a verified email. The teacher rules require it. */
    fun isEmailVerified(): Boolean
    /** Sends the Firebase verification mail to the signed-in account. */
    fun sendVerification(done: (Result<Unit>) -> Unit)
    /** Reloads the signed-in user so a just-verified email is seen without signing out. */
    fun reloadUser(done: (Result<SignedInUser>) -> Unit)
    /** Every submission. Only a teacher account is allowed to read these by the security rules. */
    /**
     * تسليمات المستخدم نفسه بس، ومعاها ملاحظة المعلم والدرجة — دي مادة صندوق إشعارات الطالب.
     * The user's own submissions, with the teacher's note and the essay grade: the material the
     * student's notifications page shows.
     */
    fun listMySubmissions(user: SignedInUser, done: (Result<List<SubmissionRow>>) -> Unit) = noBackend(done)

    fun listSubmissions(done: (Result<List<SubmissionRow>>) -> Unit)
    /** Sets the account display name. */
    fun setDisplayName(name: String, done: (Result<Unit>) -> Unit)
    /** Writes this account into the users collection (created on first call, last-seen and name afterwards). */
    fun registerUser(user: SignedInUser, done: (Result<Unit>) -> Unit)
    /** بيكتب النوع وتاريخ الميلاد وكفيف/مبصر على مستند المستخدم. */
    fun saveProfile(gender: String, birthdate: String, blind: String, done: (Result<Unit>) -> Unit)
    /** بيكتب المحافظة والجامعة والكلية على مستند المستخدم علشان تظهر في ملف الطالب. */
    fun saveStudyPlace(governorate: String, university: String, faculty: String, done:(Result<Unit>) -> Unit)
    /** Suspended flag, teacher approval and teacher-request state for the signed-in account.*/
    fun fetchAccount(user: SignedInUser, done: (Result<AccountState>) -> Unit) = noBackend(done)
    /** Files a pending teacher request for the signed-in account. */
    fun requestTeacher(user: SignedInUser, done: (Result<Unit>) -> Unit)
    /** Admin only (enforced by the rules): every registered student. */
    fun adminListUsers(done: (Result<List<UserRow>>) -> Unit) = noBackend(done)
    /**
     * الأدمن بس، ومستمع مش قراءة مرة واحدة: كل تغيير في المجموعة بيوصل لوحده.
     * بيرجّع دالة بتفصل المستمع. الافتراضي بيقرا مرة واحدة ويسلّم، وبعدها مفيش تحديث.
     */
    fun watchAdminUsers(onData: (Result<List<UserRow>>) -> Unit): () -> Unit {
        adminListUsers(onData); return { }
    }
    fun watchAdminSubmissions(onData: (Result<List<SubmissionRow>>) -> Unit): () -> Unit {
        listSubmissions(onData); return { }
    }
    fun watchAdminRequests(onData: (Result<List<TeacherRequest>>) -> Unit): () -> Unit {
        adminListRequests(onData); return { }
    }
    fun watchAdminTeacherEmails(onData: (Result<Set<String>>) -> Unit): () -> Unit {
        adminListTeacherEmails(onData); return { }
    }

    /**
     * الأدمن بس: إيميلات المعلمين المعتمدين. الدور مصدره مستند teachers، مش حساب الطالب.
     * Admin only: the approved teacher emails. The role comes from the teachers documents, not
     * from the student's own record.
     */
    fun adminListTeacherEmails(done: (Result<Set<String>>) -> Unit) = noBackend(done)
    /** Admin only: pending teacher requests. */
    fun adminListRequests(done: (Result<List<TeacherRequest>>) -> Unit) = noBackend(done)

    /**
     * بيبعت رسالة، ويرجّع رقم المحادثة اللي بقت موجودة. أول رسالة بتفتح محادثة جديدة، والرد
     * بياخد نفس رقم المحادثة.
     * Sends a message and returns the conversation it landed in: the first message opens a new
     * conversation, and a reply carries the same conversation id.
     */
    fun sendMessage(m: TeacherMessage, done: (Result<String>) -> Unit)

    /**
     * كل رسائل المستخدم، اللي بعتها واللي جاتله، أول بأول. بيرجّع دالة بتوقف الاستماع.
     * Every message the user sent or received, oldest first. Returns a function that stops listening.
     */
    fun watchMyMessages(user: SignedInUser, teacherInbox: Boolean, onData:(Result<List<TeacherMessage>>) -> Unit): () -> Unit {
        onData(Result.failure(UnsupportedOperationException(NO_BACKEND)))
        return { }
    }

    /**
     * بينشر بطاقة المستخدم في دليل الطلبة (الاسم والكلية والجامعة)، عشان زمايله يلاقوه.
     * Publishes the user's card in the student directory (name, faculty, university) so classmates
     * can find them.
     */
    fun publishDirectoryCard(user: SignedInUser, faculty: String, university: String, done:(Result<Unit>) -> Unit)

    /** بيشيل بطاقة الطالب من الدليل لما يقفل الظهور. / Removes the card when the student opts out. */
    fun removeDirectoryCard(uid: String, done: (Result<Unit>) -> Unit)

    /** دليل الطلبة، والباقي بيتفلتر عند العرض. / The student directory; filtering happens on screen. */
    fun listDirectory(done: (Result<List<StudentCard>>) -> Unit) = noBackend(done)

    /**
     * بينشر كارت المعلم في دليل المعلمين (الاسم والبريد والكلية)، والدليل ده هو اللي قايمة الطالب
     * بتقراه. البريد بيتكتب من الحساب نفسه، والقواعد بتشترط إنه يبقى بريده الموثّق.
     *
     * Publishes the teacher's card into the teachers' directory (name, address, faculty), which is
     * what the student's list reads. The address comes from the account itself, and the rules require
     * it to be that account's own verified address.
     */
    fun publishTeacherCard(user: SignedInUser, faculty: String, done: (Result<Unit>) -> Unit)

    /** دليل المعلمين: كل المعلمين مهما كانت كليتهم. / The teachers' directory: every teacher, whatever their faculty. */
    fun listTeachers(done: (Result<List<TeacherCard>>) -> Unit) = noBackend(done)

    /** علاقاتي: صداقات وطلبات في الاتجاهين. بيرجّع دالة بتوقف الاستماع. */
    fun watchMyConnections(uid: String, onData: (Result<List<Connection>>) -> Unit): () -> Unit {
        onData(Result.failure(UnsupportedOperationException(NO_BACKEND)))
        return { }
    }

    /** بيبعت طلب صداقة. / Sends a friend request. */
    fun sendFriendRequest(fromUid: String, toUid: String, done: (Result<Unit>) -> Unit)

    /** بيقبل الطلب أو يرفضه. / Accepts or rejects the request. */
    fun respondToConnection(id: String, accept: Boolean, done: (Result<Unit>) -> Unit)

    /** متابعة طالب من غير صداقة. / Following a student without friendship. */
    fun setFollowing(followerUid: String, followeeUid: String, following: Boolean, done:(Result<Unit>) -> Unit)

    /** اللي بيتابعهم المستخدم. / The students the user follows. */
    fun watchFollowing(uid: String, onData: (Result<Set<String>>) -> Unit): () -> Unit {
        onData(Result.failure(UnsupportedOperationException(NO_BACKEND)))
        return { }
    }

    /** بيعلم الرسالة كمقروءة. / Marks a message as read. */
    fun markMessageRead(id: String, done: (Result<Unit>) -> Unit)
    /** Admin only: approve (stores the email in teachers) or reject a request. */
    fun adminDecide(req: TeacherRequest, approve: Boolean, adminEmail: String, done:(Result<Unit>) -> Unit)
    /** Admin only: sets or clears the suspended flag on the student's users document. */
    fun adminSetSuspended(uid: String, suspended: Boolean, done: (Result<Unit>) -> Unit)
    /** Admin only: deletes the student's Firestore data and results. The Auth account is not touched. */
    fun adminDeleteStudent(uid: String, email: String, done: (Result<Unit>) -> Unit)
    /**
     * توليد أكواد جديدة: الأدمن بس، والقواعد هي اللي بتمنع غيره. بيرجع الأكواد اللي اتولدت عشان
     * تتقرا وتتنسخ من الشاشة.
     */
    fun adminGenerateCodesFor(targets: List<CodeTarget>, adminEmail: String, done: (Result<List<AccessCode>>) -> Unit)

    /**
     * البحث بكود الطالب: الفهرس بيدي الإيميل، والإيميل بيدي الطالب في `users`. الكود مش موجود =
     * فشل بكود [AccessCode.NOT_FOUND].
     */
    fun adminFindByCode(code: String, done: (Result<UserRow>) -> Unit)
    /** أكواد لسه مااستعملتش. / The codes not used yet. */
    fun watchAdminCodes(onData: (Result<List<AccessCode>>) -> Unit): () -> Unit
    /** يتحقق من كود ويحجزه للحساب الحالي، ويكتب نوعه على مستند الحساب. */
    fun redeemCode(code: String, done: (Result<AccessCode>) -> Unit)

    /**
     * بيرجّع إيميل صاحب كود الطالب. الكود معرّف مش سر، والقراءة دي بتحصل قبل الدخول لأن الدخول
     * بالإيميل والباسورد، والفهرس فيه الإيميل بس. الكود مش موجود = فشل بكود [AccessCode.NOT_FOUND].
     */
    fun resolveStudentCode(code: String, done: (Result<String>) -> Unit)

    /** رابط إعادة تعيين كلمة المرور على إيميل الحساب. / The password-reset link sent to the account's address. */
    fun sendPasswordReset(email: String, done: (Result<Unit>) -> Unit)
    /** يعلّم كل حساب موجود قبل النسخة دي إنه موثّق من غير كود، وبيرجع العدد. */
    fun adminBackfillVerified(done: (Result<Int>) -> Unit)
    /**
     * توثيق طلاب بعينهم من لوحة الإدارة: verified=true على مستنداتهم هم بس، وبيرجع عدد اللي اتوثّق.
     * Verifying particular students from the admin dashboard: verified=true onto their documents
     * alone, returning how many were verified.
     */
    fun adminVerifyStudents(uids: List<String>, done: (Result<Int>) -> Unit) = noBackend(done)
    /**
     * تغيير جامعة طالب من لوحة الإدارة، لأن الجامعة هي اللي بتحدد بادئة كوده.
     * Changing a student's university from the admin dashboard, because the university is what sets
     * his code's prefix.
     */
    fun adminSetStudentUniversity(uid: String, university: String, done: (Result<Unit>) -> Unit) = noBackend(done)
    /** Teacher: creates an assignment. */
    fun createAssignment(a: Assignment, teacherEmail: String, done: (Result<Unit>) -> Unit)
    /** Teacher: every assignment, newest due date first. */
    fun listAssignments(done: (Result<List<Assignment>>) -> Unit) = noBackend(done)
    /** Teacher: deletes an assignment. */
    fun deleteAssignment(id: String, done: (Result<Unit>) -> Unit)
    /** Student: the assignments given to this account. */
    fun listMyAssignments(user: SignedInUser, done: (Result<List<Assignment>>) -> Unit) = noBackend(done)
    /** Student: marks an articles assignment as done. */
    fun markAssignmentDone(a: Assignment, user: SignedInUser, done: (Result<Unit>) -> Unit)
    /** Ids of the assignments this student has marked done. */
    fun listMyDone(user: SignedInUser, done: (Result<Set<String>>) -> Unit) = noBackend(done)
    /** Teacher: every done mark, as "assignmentId|uid". */
    fun listAllDone(done: (Result<Set<String>>) -> Unit) = noBackend(done)

    // ------------------------------------------------------------- settings

    /**
     * إعدادات المستخدم من مستنده على Firebase، أو null لو لسه محفوظش حاجة.
     * The user's settings from their Firebase document, or null when nothing is stored yet.
     */
    fun getUserSettings(user: SignedInUser, done: (Result<Map<String, Any>?>) -> Unit) = noBackend(done)

    /** بيحفظ إعدادات المستخدم على مستنده هو بس. / Saves the settings on the user's own document. */
    fun saveUserSettings(user: SignedInUser, values: Map<String, Any>, done: (Result<Unit>) -> Unit)

    // ------------------------------------------------------------- lectures

    /**
     * Publishes one lecture: the audio is split into [Lecture.CHUNK_BYTES] chunks
     * and written under the lecture, and the lecture document itself is written
     * last, so a student never sees a lecture whose audio is incomplete.
     * [onProgress] gets (chunks written, chunks total).
     */
    fun publishLecture(
        title: String,
        audio: ByteArray,
        durationSeconds: Int,
        onProgress: ((Int, Int) -> Unit)?,
        done: (Result<Lecture>) -> Unit
    ) { done(Result.failure(UnsupportedOperationException("NO_CLOUD"))) }

    /**
     * نشر محاضرة من ملف على القرص من غير تحميله كله في الذاكرة مرة واحدة.
     * Publishes a lecture from a file without holding the whole audio in memory at once.
     * الافتراضي بيقرا الملف مرة واحدة ويستعمل مسار البايتات، فأي باك إند قديم يفضل شغال.
     * The default reads the file once and uses the byte path, so an older backend still works.
     */
    fun publishLectureFile(
        title: String,
        sizeBytes: Long,
        open: () -> java.io.InputStream,
        durationSeconds: Int,
        onProgress: ((Int, Int) -> Unit)?,
        done: (Result<Lecture>) -> Unit
    ) {
        val bytes = try { open().use { it.readBytes() } } catch (e: Throwable) { return done(Result.failure(e)) }
        publishLecture(title, bytes, durationSeconds, onProgress, done)
    }

    /** Newest first. */
    fun listLectures(done: (Result<List<Lecture>>) -> Unit) = noBackend(done)

    /** One chunk of a lecture's audio, by index. */
    fun fetchLectureChunk(lectureId: String, index: Int, done: (Result<ByteArray>) -> Unit) {
        done(Result.failure(UnsupportedOperationException("NO_CLOUD")))
    }

    fun deleteLecture(id: String, done: (Result<Unit>) -> Unit)

    /** One entry of the in-app error log, written to the "errorReports" collection. Read by the admin only. */
    fun submitErrorReport(fields: Map<String, Any>, done: (Result<Unit>) -> Unit)
    /** Writes the teacher note and the essay grade (never an exam score) with merge, so nothing else on the document changes. */
    fun saveGrade(row: SubmissionRow, note: String, essayScore: Int?, teacherEmail: String, done: (Result<Unit>) -> Unit)
}

object SubmissionService {
    @Volatile var backend: SubmissionBackend = FirebaseSubmissionBackend()

    /** Tests replace this; production leaves it null. */
    @Volatile var onlineOverride: Boolean? = null

    fun isOnline(context: Context): Boolean = onlineOverride ?: try {
        val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val net = cm.activeNetwork
        val caps = if (net == null) null else cm.getNetworkCapabilities(net)
        caps != null &&caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
    } catch (e: Throwable) { false }
}