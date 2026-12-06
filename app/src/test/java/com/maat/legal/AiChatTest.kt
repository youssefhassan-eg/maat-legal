package com.maat.legal

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.ai.AiConfig
import com.maat.legal.ai.AiGrounding
import com.maat.legal.ai.AiPrompt
import com.maat.legal.ai.AiUsage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * المساعد: التعليمات بتمنع التأليف وتقول «مش لاقي ده في المصادر»، والسطر اللي فوق الشاشة بيقول
 * الحقيقة بس (المحادثة بتتبعت لجوجل)، والتأريض بيرجّع مصادر من محتوى التطبيق أو مفيش.
 *
 * The assistant: the instruction forbids invention and carries "not found in the sources", the line
 * above the screen says only the truth (the conversation is sent to Google), and grounding returns
 * sources from the app's own content or none at all.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ar-rEG")
class AiChatTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    @Test fun theInstructionForbidsInventionAndCarriesTheNotFoundLine() {
        val s = AiPrompt.system()
        assertTrue(s.contains(AiPrompt.NOT_FOUND))
        assertTrue(s.contains("ممنوع"))
        assertTrue(s.contains("المصادر"))
        // الطلب نفسه بيحمل المصادر والسؤال، وبيفضل بيقول للموديل ميقولش حاجة من غيرها.
        val u = AiPrompt.user("إيه حكم المحاماة؟", "قانون المحاماة — المادة 1: ...")
        assertTrue(u.contains("إيه حكم المحاماة؟"))
        assertTrue(u.contains(AiPrompt.NOT_FOUND))
    }

    @Test fun theDisclosureLineSaysOnlyThatTheConversationIsSentToGoogle() {
        // السطر إفصاح عن الحقيقة، من غير أي نصيحة للمستخدم.
        // The line is a statement of fact, with no advice to the user.
        assertEquals("المحادثة بتتبعت لجوجل", ctx.getString(R.string.ai_banner))
    }

    @Test fun groundingComesFromTheAppsOwnArticlesOrIsEmpty() {
        com.maat.legal.data.AssetJsonLoader(ctx).seedIfNeeded()
        val found = AiGrounding.find(ctx, "المحاماة")
        assertTrue("a known subject has sources", found.sources.isNotEmpty())
        assertTrue("the context carries the text", found.context.isNotBlank())
        assertTrue("the context is capped", found.context.length <= AiConfig.MAX_CONTEXT_CHARS + 2000)

        val none = AiGrounding.find(ctx, "زززززززززز")
        assertEquals(0, none.sources.size)
        assertEquals("", none.context)
    }

    @Test fun theDailyKeyIsADayAndTheLimitIsStated() {
        assertTrue(AiUsage.today().matches(Regex("\\d{4}-\\d{2}-\\d{2}")))
        assertTrue(AiConfig.DAILY_LIMIT > 0)
        assertTrue(AiConfig.MODEL.isNotBlank())
    }
}
