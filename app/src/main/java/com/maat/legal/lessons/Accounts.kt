package com.maat.legal.lessons

import android.content.Context

/**
 * Who this account is, as last read from the cloud: the admin (whoever holds the role document in
 * Firestore), an approved teacher, and whether the admin suspended it. The answers are cached on the
 * device so the screens do not wait for the network.
 * The Firestore rules are what enforce all of it; this cache only decides what the app shows.
 */
object Accounts {
    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("maat_account", Context.MODE_PRIVATE)

    /**
     * الأدمن هو اللي عنده مستند صلاحية في Firestore، والكاش بيحتفظ بالإجابة علشان التطبيق يشتغل أوفلاين.
     * The admin is whoever holds a permission document in Firestore; the cache keeps the answer so the app works offline.
     */
    fun isAdmin(c: Context, uid: String?): Boolean = uid != null &&prefs(c).getBoolean("admin_$uid", false)

    /** الدور محفوظ كمان بالإيميل، علشان الشاشات اللي معاها إيميل بس تعرف مين الأدمن. */
    private fun isAdminEmail(c: Context, email: String?): Boolean =
        email != null && prefs(c).getBoolean("admin_email_" + email.lowercase(), false)

    /**
     * مالكا التطبيق بيعرفوا من قائمة إيميلات في البناء (`MAAT_OWNER_EMAILS`)، مش من مستند في
     * السحابة، عشان الحساب يبان «معلم» من أول تسجيل من غير ما حد يفتح الكونسول. مفيش إيميل مكتوب
     * في الكود، والقايمة الفاضية معناها مفيش مالكين مضافين.
     */
    internal fun isOwnerIn(list: String, email: String?): Boolean {
        if (email.isNullOrBlank() || list.isBlank()) return false
        val mine = email.trim().lowercase()
        return list.split(',', ';').any { it.trim().lowercase() == mine }
    }

    private fun isOwnerEmail(email: String?): Boolean =
        isOwnerIn(com.maat.legal.BuildConfig.MAAT_OWNER_EMAILS, email)

    fun isTeacher(c: Context, email: String?): Boolean =
        isOwnerEmail(email) || isAdminEmail(c, email) ||
            (email != null && prefs(c).getBoolean("teacher_" +email.lowercase(), false))

    fun isSuspended(c: Context, uid: String): Boolean = prefs(c).getBoolean("suspended_$uid", false)

    /**
     * الحساب موثّق بكود ولا لأ. الافتراضي موثّق، لأن أي حساب موجود قبل نظام الأكواد مالوش كود
     * ومش المفروض يتقفل؛ السحابة هي اللي بتقول غير كده لما تلاقي الحقل false.
     * Whether the account is verified by a code. The default is verified, because any account that
     * existed before the code system has no code and must not be locked out; the cloud says otherwise
     * only when it carries the field as false.
     */
    fun verified(c: Context, uid: String?): Boolean = uid == null || prefs(c).getBoolean("verified_$uid", true)

    /** نوع الكود: student أو graduate، وفاضي للحسابات القديمة. / The code's type, empty on old accounts. */
    fun codeType(c: Context, uid: String?): String {
        if (uid == null) return ""
        // اللاحقة اللي في آخر الكود بتحكي النوع، وحقل codeType هو الاحتياطي للأكواد القديمة اللي
        // أرقام بس، فالأكواد القديمة لسه بتتقرا بنوعها.
        // The suffix at the end of the code says the type, and the codeType field is the fallback for old
        // codes that are digits only, so an old code still reads with its own type.
        val fromCode = AccessCode.suffixOf(prefs(c).getString("code_$uid", "").orEmpty())
        return if (fromCode.isNotEmpty()) fromCode else prefs(c).getString("code_type_$uid", "").orEmpty()
    }

    /** الجامعة اللي على مستند الحساب من آخر قراءة، وفاضية لو مفيش. */
    fun university(c: Context, uid: String?): String =
        if (uid == null) "" else prefs(c).getString("university_$uid", "").orEmpty()

    /** الكلية اللي على مستند الحساب من آخر قراءة، وفاضية لو مفيش. */
    fun faculty(c: Context, uid: String?): String =
        if (uid == null) "" else prefs(c).getString("faculty_$uid", "").orEmpty()

    /** الكود المحفوظ على الحساب، وفاضي لو مفيش. / The code stored on the account, empty when none. */
    fun code(c: Context, uid: String?): String =
        if (uid == null) "" else prefs(c).getString("code_$uid", "").orEmpty()

    /**
     * النوع من الكاش، والمذكر هو الاحتياطي لما المستند قديم أو ناقص أو مفيش حساب.
     * The gender from the cache, with the masculine as the fallback when the document is old,
     * missing the field, or there is no account at all.
     */
    fun gender(c: Context, uid: String?): String {
        if (uid == null) return "male"
        return when (prefs(c).getString("gender_$uid", null)) {
            "female" -> "female"
            else -> "male"
        }
    }

    /**
     * آخر نوع معروف على الجهاز، لأي حساب كان. بيتقرا في طبقة النصوص قبل ما الحساب يتحمّل من السحابة،
     * فالشاشة بتفتح بالصيغة الصح من أول رسم.
     * The last gender known on this device, for whichever account it was. The text layer reads it
     * before the account loads from the cloud, so a screen opens with the right form from the first draw.
     */
    fun genderLast(c: Context): String =
        when (prefs(c).getString("gender_last", null)) { "female" -> "female"; else -> "male" }

    fun setGenderLast(c: Context, gender: String) {
        if (gender.isNotEmpty()) prefs(c).edit().putString("gender_last", gender).apply()
    }

    /** "pending", "rejected", "approved" or null when no request was filed. */
    fun requestStatus(c: Context, uid: String): String? = prefs(c).getString("request_$uid", null)

    fun store(c: Context, user: SignedInUser, s: AccountState) {
        prefs(c).edit()
            .putBoolean("suspended_${user.uid}", s.suspended)
            .putBoolean("admin_${user.uid}", s.admin)
            .putBoolean("admin_email_" + user.email.lowercase(), s.admin)
            .putBoolean("teacher_" + user.email.lowercase(), s.approvedTeacher)
            .putBoolean("verified_${user.uid}", s.verified)
            .putString("code_type_${user.uid}", s.codeType)
            .putString("code_${user.uid}", s.code)
            // النوع بيتكتب بس لما المستند فيه قيمة، عشان مستند قديم من غير النوع ميمسحش آخر قيمة معروفة.
            // The gender is written only when the document carries one, so an old document without it
            // never wipes the last known value.
            .apply {
                if (s.gender.isNotEmpty()) {
                    putString("gender_${user.uid}", s.gender)
                    // آخر نوع معروف، عشان طبقة النصوص تشتغل قبل ما الحساب يتحمّل.
                    // The last known gender, so the text layer works before the account loads.
                    putString("gender_last", s.gender)
                }
                // الجامعة بتتكتب بس لما المستند فيها قيمة، عشان مستند قديم ناقص مايمسحش آخر جامعة
                // معروفة. والمفتاح لكل حساب لوحده، فحساب مابيقراش جامعة حساب تاني.
                // The university is written only when the document carries one, so an old document
                // missing it never wipes the last known university. The key is per account, so no
                // account reads another account's university.
                if (s.university.isNotEmpty()) putString("university_${user.uid}", s.university)
                // ونفس الشيء للكلية، عشان كارت الدليل يفضل شغال من غير شبكة.
                // The same for the faculty, so the directory card keeps working with no network.
                if (s.faculty.isNotEmpty()) putString("faculty_${user.uid}", s.faculty)
            }
            .apply { if (s.requestStatus == null) remove("request_${user.uid}") else putString("request_${user.uid}", s.requestStatus) }
            .apply()
    }

    /** Registers the account in the users collection, then reads its state. Quiet when offline or when a call fails. */
    fun sync(c: Context, done: (() -> Unit)? = null) {
        val backend = SubmissionService.backend
        val user = backend.currentUser()
        if (user == null || !SubmissionService.isOnline(c)) { done?.invoke(); return }
        backend.registerUser(user) {
            backend.fetchAccount(user) { r ->
                r.onSuccess { state ->
                    // الكلية بتتقرا قبل التخزين: لو المستند جه من غيرها، آخر كلية معروفة هي اللي
                    // بتتكتب، فالكارت مايتكتبش فاضي ويمسح اللي قبله.
                    // The faculty is read before storing: when the document comes without one, the last
                    // known faculty is what gets written, so a card is never written empty and never
                    // wipes the one before it.
                    val known = state.faculty.ifBlank { faculty(c, user.uid) }
                    store(c, user, state)
                    // المعلم بيكتب كارته في دليل المعلمين عند الدخول، فقايمة الطالب بتتكمل من غير ما
                    // المعلم يفتح قسم التواصل.
                    // A teacher writes their card into the teachers' directory at sign-in, so the
                    // student's list fills without the teacher opening the contacts section.
                    if (isTeacher(c, user.email)) backend.publishTeacherCard(user, known) { }
                }
                done?.invoke()
            }
        }
    }
}
