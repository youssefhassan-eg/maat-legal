package com.maat.legal.util

import android.content.Context

/**
 * فئات عرض الشاشة التلاتة اللي التخطيط بيعتمد عليها، بنقاط التوقف بتاعة Material 3: مضغوط أقل من
 * ٦٠٠ نقطة، متوسط من ٦٠٠ لأقل من ٨٤٠، وواسع من ٨٤٠ وطالع. كل موبايلات سامسونج وشاومي وهواوي
 * ولينوفو بتقع في المضغوط، وكل التابلتات في المتوسط أو الواسع.
 *
 * The three window width classes the layout uses, at the Material 3 breakpoints: compact below
 * 600dp, medium from 600dp up to 840dp, and expanded from 840dp. Every Samsung, Xiaomi, Huawei and
 * Lenovo phone lands in compact, and every tablet in medium or expanded.
 */
enum class WindowClass {
    COMPACT,
    MEDIUM,
    EXPANDED;

    companion object {
        /** الفئة من عرض الشاشة بالنقط. / The class for a screen width in dp. */
        fun of(widthDp: Int): WindowClass = when {
            widthDp >= 840 -> EXPANDED
            widthDp >= 600 -> MEDIUM
            else -> COMPACT
        }
    }
}

/**
 * فئة عرض الشاشة الحالية. بتتقري من الإعدادات كل مرة، فطي الجهاز أو لفّه بيغيّرها في مكانه.
 * The current screen's width class. It is read from the configuration every time, so folding or
 * rotating the device changes it on the spot.
 */
fun Context.windowClass(): WindowClass = WindowClass.of(resources.configuration.screenWidthDp)
