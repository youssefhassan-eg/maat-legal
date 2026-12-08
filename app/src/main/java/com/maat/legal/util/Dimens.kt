package com.maat.legal.util

import android.content.Context

/** حجم بالـdp متحوّل لبكسل على كثافة الشاشة دي، وبيتقرّب لتحت. */
fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
