package com.maat.legal.lessons

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.SetOptions

/**
 * دليل الطلبة والمعلمين: نشر البطاقة وقائمة الدليل وإزالة البطاقة.
 *
 * The students and teachers directory: publishing a card, listing the directory and
 * removing a card.
 */
class FirebaseDirectoryBackend : DirectoryBackend {

    /** مجموعة دليل الطلبة. / The student directory collection. */
    private val directory get() = "directory"

    override fun publishDirectoryCard(user: SignedInUser, faculty: String, university: String, done: (Result<Unit>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            // البطاقة فيها الاسم والكلية والجامعة بس: مفيش بريد ولا تاريخ ميلاد ولا أي حاجة تانية.
            // The card holds name, faculty and university only: no address, no birthdate, nothing else.
            val data = mapOf("uid" to user.uid, "name" to user.name, "faculty" to faculty, "university" to university)
            d.collection(directory).document(user.uid).set(data, SetOptions.merge())
                .addOnCompleteListener { t -> done(if (t.isSuccessful) Result.success(Unit) else fail(t)) }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    /** مجموعة دليل المعلمين. / The teachers' directory collection. */
    private val teacherDirectory get() = "teacher_directory"

    override fun publishTeacherCard(user: SignedInUser, faculty: String, done: (Result<Unit>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            // الكارت فيه الاسم والكلية بس. رقم المستند هو معرّف الحساب، فمفيش حقل زيادة. والبريد اللي
            // كانت الكروت القديمة شايلاه بيتمسح بالكتابة دي نفسها، عشان مستند قديم مايفضلش شايل بريد
            // صاحبه والناس بتقرا الدليل كله.
            // The card holds the name and the faculty only. The document id is the account id, so
            // there is no extra field. The address older cards carried is deleted by this same write,
            // so an old document never keeps its owner's address while everyone reads the directory.
            val data = mapOf(
                "name" to user.name,
                "faculty" to faculty,
                "email" to FieldValue.delete()
            )
            d.collection(teacherDirectory).document(user.uid).set(data, SetOptions.merge())
                .addOnCompleteListener { t -> done(if (t.isSuccessful) Result.success(Unit) else fail(t)) }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    override fun listTeachers(done: (Result<List<TeacherCard>>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            d.collection(teacherDirectory).get().addOnCompleteListener { t ->
                if (!t.isSuccessful) return@addOnCompleteListener done(Result.failure(t.exception ?: IllegalStateException("failed")))
                done(Result.success(t.result?.documents?.map { doc ->
                    TeacherCard(
                        uid = doc.id,
                        name = doc.getString("name").orEmpty(),
                        faculty = doc.getString("faculty").orEmpty()
                    )
                }.orEmpty()))
            }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    override fun removeDirectoryCard(uid: String, done: (Result<Unit>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            d.collection(directory).document(uid).delete()
                .addOnCompleteListener { t -> done(if (t.isSuccessful) Result.success(Unit) else fail(t)) }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }

    override fun listDirectory(done: (Result<List<StudentCard>>) -> Unit) {
        try {
            val d = db() ?: return done(Result.failure(IllegalStateException("no db")))
            d.collection(directory).get().addOnCompleteListener { t ->
                if (!t.isSuccessful) return@addOnCompleteListener done(Result.failure(t.exception ?: IllegalStateException("failed")))
                done(Result.success(t.result?.documents?.map { doc ->
                    StudentCard(
                        uid = doc.getString("uid").orEmpty().ifEmpty { doc.id },
                        name = doc.getString("name").orEmpty(),
                        faculty = doc.getString("faculty").orEmpty(),
                        university = doc.getString("university").orEmpty()
                    )
                }.orEmpty()))
            }
        } catch (e: Throwable) { done(Result.failure(e)) }
    }
}
