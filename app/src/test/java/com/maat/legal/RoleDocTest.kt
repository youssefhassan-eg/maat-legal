package com.maat.legal

import com.maat.legal.lessons.adminRoleOf
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * مستند الصلاحية اللي في Firestore: roles/{uid} وفيه admin = true بوليان.
 * الاختبار ده بيفحص قراءة المستند نفسه، لأن الفحص الآلي مش بيقدر يقرا Firestore حقيقي.
 *
 * The permission document in Firestore: roles/{uid} with admin = true as a boolean.
 * This checks how that document is read, because a unit test cannot reach a live Firestore.
 */
class RoleDocTest {

    @Test fun theRealDocumentShapeMeansAdmin() {
        // نفس شكل المستند الحقيقي: حقل واحد بس، بوليان.
        // The same shape as the real document: one field only, a boolean.
        assertTrue(adminRoleOf(mapOf("admin" to true)))
    }

    @Test fun aMissingOrWrongDocumentMeansNotAdmin() {
        assertFalse(adminRoleOf(null))
        assertFalse(adminRoleOf(emptyMap()))
        assertFalse(adminRoleOf(mapOf("admin" to false)))
        // نص أو رقم مكانش بوليان: مش أدمن، ومش بنفسرها بالنيابة.
        // Text or a number instead of a boolean: not admin, and not interpreted on their behalf.
        assertFalse(adminRoleOf(mapOf("admin" to "true")))
        assertFalse(adminRoleOf(mapOf("admin" to 1)))
    }
}
