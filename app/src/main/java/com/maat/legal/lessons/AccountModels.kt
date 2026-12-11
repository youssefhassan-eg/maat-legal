package com.maat.legal.lessons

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
