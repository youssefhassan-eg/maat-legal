package com.maat.legal

import com.maat.legal.ui.AuthGoogle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * طلب جوجل: بيتفتح بمعرّف عميل الويب بتاع التطبيق، المكتوب في الكود في مكان واحد، وبيطلب توكن
 * هوية — من غيره فايربيز مش بتستلم توكن والدخول بيقف.
 *
 * The Google request: it is built with the app's own web client id, written in one place in the
 * code, and it asks for an identity token — without which Firebase receives no token and sign-in
 * stops.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AuthGoogleTest {

    @Test fun theGoogleRequestAsksForAnIdentityTokenWithTheAppWebClient() {
        val options = AuthGoogle.options()
        assertTrue("الطلب بيطلب توكن هوية", options.isIdTokenRequested)
        assertEquals(
            "والمعرّف هو عميل الويب بتاع التطبيق",
            AuthGoogle.WEB_CLIENT_ID,
            options.serverClientId
        )
    }

    @Test fun theWebClientIdIsAGoogleWebClientIdOfThisProject() {
        assertTrue(
            "المعرّف شكله معرّف عميل ويب من جوجل: " + AuthGoogle.WEB_CLIENT_ID,
            AuthGoogle.WEB_CLIENT_ID.endsWith(".apps.googleusercontent.com")
        )
        assertTrue(
            "ومن نفس مشروع التطبيق: " + AuthGoogle.WEB_CLIENT_ID,
            AuthGoogle.WEB_CLIENT_ID.startsWith("384589885325-")
        )
    }
}
