package com.maat.legal.calls

import java.util.Locale

/**
 * مدة المكالمة زي ما بتتعرض على الشاشة: دقايق وثواني، وبتزيد ساعة لما توصل لساعة.
 * The call's length as the screen shows it: minutes and seconds, with an hour once it gets there.
 */
object CallTime {

    /**
     * الثواني اللي عدت → «0:07» أو «12:05» أو «1:02:09». الأرقام لاتينية عشان تتقري واحد واحد
     * بقارئ الشاشة من غير لبس.
     *
     * Elapsed seconds to "0:07", "12:05" or "1:02:09". The digits are Latin so the screen reader
     * reads them one by one without confusion.
     */
    fun format(seconds: Long): String {
        val total = if (seconds < 0L) 0L else seconds
        val hours = total / 3600L
        val minutes = (total % 3600L) / 60L
        val rest = total % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, rest)
        } else {
            String.format(Locale.US, "%d:%02d", minutes, rest)
        }
    }
}
