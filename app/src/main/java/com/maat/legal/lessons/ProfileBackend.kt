package com.maat.legal.lessons

/**
 * الملف الشخصي: تسجيل المستخدم، واسمه، وبياناته، ومكان دراسته، وإعداداته.
 * The profile: registering the user, their name, their details, where they study, and their settings.
 *
 * التنفيذ الافتراضي اللي بيرجع فشل واضح جاي من [BackendBase]، فالواجهة دي بتتنفذ لوحدها.
 * The default that returns a clear failure comes from [BackendBase], so this interface stands alone.
 */
interface ProfileBackend : BackendBase {

    /** Writes this account into the users collection (created on first call, last-seen and name afterwards). */
    fun registerUser(user: SignedInUser, done: (Result<Unit>) -> Unit)

    /** Sets the account display name. */
    fun setDisplayName(name: String, done: (Result<Unit>) -> Unit)

    /** بيكتب النوع وتاريخ الميلاد وكفيف/مبصر على مستند المستخدم. */
    fun saveProfile(gender: String, birthdate: String, blind: String, done: (Result<Unit>) -> Unit)

    /** بيكتب المحافظة والجامعة والكلية على مستند المستخدم علشان تظهر في ملف الطالب. */
    fun saveStudyPlace(governorate: String, university: String, faculty: String, done:(Result<Unit>) -> Unit)

    /** Suspended flag, teacher approval and teacher-request state for the signed-in account.*/
    fun fetchAccount(user: SignedInUser, done: (Result<AccountState>) -> Unit) = noBackend(done)

    // ------------------------------------------------------------- settings

    /**
     * إعدادات المستخدم من مستنده على Firebase، أو null لو لسه محفوظش حاجة.
     * The user's settings from their Firebase document, or null when nothing is stored yet.
     */
    fun getUserSettings(user: SignedInUser, done: (Result<Map<String, Any>?>) -> Unit) = noBackend(done)

    /** بيحفظ إعدادات المستخدم على مستنده هو بس. / Saves the settings on the user's own document. */
    fun saveUserSettings(user: SignedInUser, values: Map<String, Any>, done: (Result<Unit>) -> Unit)
}
