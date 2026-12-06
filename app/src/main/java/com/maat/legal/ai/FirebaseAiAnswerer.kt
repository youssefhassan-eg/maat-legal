package com.maat.legal.ai

import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig

/**
 * المساعد على Firebase AI Logic مع Gemini Developer API. المفتاح مش في الكود: النداء بيعدي على
 * الخدمة والتحقق بيحصل من App Check، والموديل بييجي من [AiConfig.MODEL] في مكان واحد.
 *
 * The assistant on Firebase AI Logic with the Gemini Developer API. No key sits in the code: the call
 * goes through the service and App Check does the checking, and the model comes from [AiConfig.MODEL]
 * in one place.
 *
 * الملف ده هو الوحيد اللي بيعرف الـSDK. أي تغيير في الـAPI أو في الموديل بيحصل هنا.
 * This file is the only one that knows the SDK. Any API or model change happens here.
 */
class FirebaseAiAnswerer : AiAnswerer {

    override suspend fun answer(question: String, context: String): String {
        val model = Firebase.ai.generativeModel(
            modelName = AiConfig.MODEL,
            // حرارة منخفضة: إجابة قريبة من النص، مش إنشاء حر.
            // A low temperature: an answer close to the text, not free invention.
            generationConfig = generationConfig { temperature = 0.2f; maxOutputTokens = 900 },
            systemInstruction = content { text(AiPrompt.system()) }
        )
        val response = model.generateContent(AiPrompt.user(question, context))
        return response.text?.trim().orEmpty()
    }
}
