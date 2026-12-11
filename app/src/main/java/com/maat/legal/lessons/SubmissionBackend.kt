package com.maat.legal.lessons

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
