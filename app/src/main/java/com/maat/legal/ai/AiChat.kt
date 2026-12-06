package com.maat.legal.ai

import android.content.Context
import com.maat.legal.data.LegalDatabaseHelper

/**
 * إعدادات المساعد في مكان واحد: الموديل والحد اليومي. تغيير الموديل أو إضافة مفتاح مدفوع بعدين
 * بيحصل من هنا بس، والشاشة مش بتعرف حاجة عن الأسماء دي.
 *
 * The assistant's settings in one place: the model and the daily limit. Changing the model, or adding
 * a paid key later, happens here alone; the screen knows nothing about these names.
 */
object AiConfig {
    /**
     * الموديل الوحيد المستخدم. Flash-Lite هو اللي سقفه المجاني معقول (٥٠٠ طلب يوميًا على مستوى
     * المشروع، مقابل ٢٠ لـFlash).
     * The only model used. Flash-Lite is the one with a workable free tier (500 requests a day at
     * project level, against 20 for Flash).
     */
    const val MODEL = "gemini-2.5-flash-lite"

    /** حد الأسئلة اليومي لكل مستخدم. / The daily question limit for one user. */
    const val DAILY_LIMIT = 10

    /** أقصى عدد مواد بتتحط في سياق السؤال. / The most articles put into one question's context. */
    const val MAX_CONTEXT_ARTICLES = 6

    /** أقصى طول لسياق المواد، عشان الطلب يفضل صغير. / The longest article context, keeping a request small. */
    const val MAX_CONTEXT_CHARS = 9000
}

/** رسالة في المحادثة: من المستخدم أو من المساعد. / One turn: from the user, or from the assistant. */
data class AiTurn(val fromUser: Boolean, val text: String)

/** إجابة المساعد، أو سبب تعذّرها. / The assistant's answer, or why it could not come. */
interface AiAnswerer {
    suspend fun answer(question: String, context: String): String
}

/**
 * اللي بيدوّر في محتوى التطبيق قبل أي سؤال: مواد من قاعدة البيانات بنفس محرك البحث والمرادفات.
 * النتيجة نص السياق وسطور المصادر اللي بتتقال للمستخدم.
 *
 * What searches the app's own content before any question: articles from the database through the
 * same search engine and synonyms. The result is the context text and the source lines shown to the
 * user.
 */
object AiGrounding {

    data class Grounded(val context: String, val sources: List<String>)

    fun find(context: Context, question: String): Grounded {
        val articles = try {
            LegalDatabaseHelper.getInstance(context).searchArticles(question, null, AiConfig.MAX_CONTEXT_ARTICLES)
        } catch (e: Throwable) {
            emptyList()
        }
        if (articles.isEmpty()) return Grounded("", emptyList())
        val text = StringBuilder()
        val sources = ArrayList<String>()
        for (a in articles) {
            val title = a.lawTitle.ifBlank { a.lawId }
            val line = title + " — المادة " + a.articleNumber
            if (sources.none { it == line }) sources.add(line)
            if (text.length < AiConfig.MAX_CONTEXT_CHARS) {
                text.append("[").append(line).append("]\n")
                text.append(a.text.take(1200)).append("\n\n")
            }
        }
        return Grounded(text.toString().trim(), sources)
    }
}

/**
 * نص التعليمات الثابت للمساعد: يجاوب من المصادر بس، ويقول «مش لاقي ده في المصادر» لو مفيش،
 * وممنوع يألّف مادة أو رقم أو نص حكم. ده شرط الدكتور من أول يوم.
 *
 * The assistant's fixed instruction: answer from the sources only, say "not found in the sources"
 * when there is nothing, and never invent an article, a number or a ruling's text. That has been the
 * doctor's condition from the first day.
 */
object AiPrompt {
    const val NOT_FOUND = "مش لاقي ده في المصادر"

    fun system(): String = buildString {
        append("أنت مساعد داخل تطبيق ماعت للقانون المصري. ")
        append("جاوب بالعربي الفصيح المختصر، من النصوص اللي في «المصادر» بس. ")
        append("ممنوع تألّف مادة أو رقم مادة أو نص حكم أو شرحًا قانونيًا من عندك. ")
        append("كل جملة قانونية لازم يكون معاها اسم القانون ورقم المادة كما هما في المصادر. ")
        append("لو الإجابة مش موجودة في المصادر، اكتب الجملة دي وحدها: «").append(NOT_FOUND).append("». ")
        append("مفيش استشارة قانونية شخصية: اشرح النص فقط، ومتقلش للمستخدم يعمل إيه في حالته.")
    }

    fun user(question: String, context: String): String = buildString {
        append("المصادر المتاحة من التطبيق:\n")
        append(context.ifBlank { "(مفيش مصادر مطابقة)" })
        append("\n\nسؤال المستخدم: ")
        append(question)
        append("\n\nلو المصادر مش كفاية، اكتب: ").append(NOT_FOUND)
    }
}
