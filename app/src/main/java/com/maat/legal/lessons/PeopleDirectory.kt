package com.maat.legal.lessons

import java.util.Locale

/**
 * الدليل اللي المعلم بيبعت منه: كل حساب مش معلم ومش هو نفسه — الطلبة والخريجين.
 * قراءة القايمة من السحابة بتقرا مستند لكل حساب، فبتتم مرة واحدة والنتيجة بتفضل عشر دقايق؛ عشرين
 * فتحة للقايمة في عشر دقايق بيبقوا قراءة واحدة. الحساب المعلم بيتعرف بطريقتين: مستند في مجموعة
 * المعلمين، أو نوع الكود بتاعه — عشان حساب معلم لسه ما اتضافش للمجموعة ما يظهرش كطالب.
 *
 * The directory a teacher writes from: every account that is not a teacher and not himself, students
 * and graduates alike. Reading the list costs one document per account, so it happens once and the
 * result is kept for ten minutes; twenty openings of the list in ten minutes are one read. A teacher
 * account is recognised two ways: a document in the teachers collection, or its own code type, so a
 * teacher whose document is not there yet does not show up as a student.
 */
object PeopleDirectory {

    /** المدة اللي القراءة بتفضل صالحة فيها. / How long a read stays good. */
    const val TTL_MS = 10 * 60 * 1000L

    /** حساب في الدليل: المعرّف والاسم والبريد. / One account in the directory: id, name, address. */
    data class Person(val uid: String, val name: String, val email: String)

    /** الاختبار بيحط بديل هنا بدل السحابة. / Tests put a stand-in here instead of the cloud. */
    @Volatile
    var loadOverride: ((SignedInUser, (Result<List<Person>>) -> Unit) -> Unit)? = null

    private var kept: List<Person>? = null
    private var keptFor = ""
    private var keptAt = 0L

    /** الدليل المحفوظ لو لسه في المدة ولنفس المعلم، وإلا null. */
    /** The kept directory while it is still fresh and belongs to the same teacher, else null. */
    fun cached(forUid: String): List<Person>? {
        val list = kept ?: return null
        if (keptFor != forUid) return null
        // الدليل بيتسلّم للحساب اللي اتقرا له بس: لو اللي مسجّل دخول دلوقتي حد تاني، المحفوظ
        // بيتجاهل حتى لو لسه في المدة، فحساب تاني على نفس الجهاز ما يشوفش أسماء وإيميلات.
        // The directory is handed only to the account it was read for: when the person signed in now
        // is somebody else, the kept copy is ignored even inside the ten minutes, so another account
        // on the same device never sees the names and addresses.
        if (SubmissionService.backend.currentUser()?.uid != forUid) return null
        if (System.currentTimeMillis() - keptAt >= TTL_MS) return null
        return list
    }

    /** بيفرّغ المحفوظ، فالقراءة الجاية تروح للسحابة. / Drops the kept copy, so the next read goes to the cloud. */
    fun clear() {
        kept = null
        keptFor = ""
        keptAt = 0L
    }

    /**
     * بيجيب الدليل: الحسابات كلها ناقص المعلمين وناقص [me]، مرتبة بالاسم.
     * Fetches the directory: every account except teachers and except [me], ordered by name.
     */
    fun load(me: SignedInUser, done: (Result<List<Person>>) -> Unit) {
        loadOverride?.let { it(me, done); return }
        cached(me.uid)?.let { done(Result.success(it)); return }
        val b = SubmissionService.backend
        b.adminListTeacherEmails { teachers ->
            val teacherEmails = teachers.getOrDefault(emptySet())
                .map { it.trim().lowercase(Locale.US) }
                .toSet()
            b.adminListUsers { users ->
                users.fold({ rows ->
                    val people = rows.asSequence()
                        .filter { it.uid.isNotBlank() && it.uid != me.uid }
                        .filter { it.email.trim().lowercase(Locale.US) !in teacherEmails }
                        .filter { it.codeType != AccessCode.TYPE_TEACHER }
                        .map { Person(it.uid, it.name.ifBlank { it.email }, it.email) }
                        .sortedBy { it.name }
                        .toList()
                    kept = people
                    keptFor = me.uid
                    keptAt = System.currentTimeMillis()
                    done(Result.success(people))
                }, { error -> done(Result.failure(error)) })
            }
        }
    }
}
