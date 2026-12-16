package com.maat.legal.record

/**
 * Closes or releases something the pass is done with, and lets it fail quietly.
 *
 * الكوديك والمستخرج بعد ما خلص شغلهم: لو رفضوا يقفلوا، مفيش حاجة نقدر نعملها، والاستثناء اللي
 * بيرموه ما بيوصلش للمستخدم وما بيوقفش العملية. الاسم `ignored` مقصود: بيقول للقارئ وللـdetekt إن
 * السكوت هنا قرار مش سهو.
 *
 * A codec and an extractor after their work is done: if they refuse to close there is nothing to be
 * done about it, and the exception they throw reaches neither the user nor the rest of the pass. The
 * name `ignored` is deliberate: it tells the reader, and detekt, that the silence here is a decision
 * and not an oversight.
 */
internal inline fun quietly(close: () -> Unit) {
    try {
        close()
    } catch (ignored: Throwable) {
    }
}
