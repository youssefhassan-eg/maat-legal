package com.maat.legal.lessons

/**
 * دليل الطلبة والمعلمين: نشر الكارت، وشيله، وقوايم الدليل.
 * The student and teacher directories: publishing a card, removing it, and the directory lists.
 *
 * التنفيذ الافتراضي اللي بيرجع فشل واضح جاي من [BackendBase]، فالواجهة دي بتتنفذ لوحدها.
 * The default that returns a clear failure comes from [BackendBase], so this interface stands alone.
 */
interface DirectoryBackend : BackendBase {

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
}
