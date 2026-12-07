package com.maat.legal

import android.graphics.Bitmap
import java.io.File

/**
 * بيكتب اللقطة على الديسك وبعدها يتأكد إن فيها حاجة مرسومة: لون واحد على كل الصورة معناه إن الشاشة
 * ما رسمتش (تركيب وقع، أو شاشة فضلت فاضية)، واللقطة بتبان ناجحة وهي فاضية.
 *
 * Writes the shot to disk and then checks it carries something drawn: one colour across the whole
 * picture means the screen never drew (a composition that failed, or a screen left empty), and the
 * shot would look like a pass while being empty.
 */
internal fun saveShot(name: String, bmp: Bitmap) {
    val file = File("/tmp/$name.png")
    java.io.FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    org.junit.Assert.assertTrue("$name: اللقطة اتحفظت فاضية", file.length() > 0L)
    val first = bmp.getPixel(0, 0)
    var y = 0
    while (y < bmp.height) {
        var x = 0
        while (x < bmp.width) {
            if (bmp.getPixel(x, y) != first) return
            x += 4
        }
        y += 4
    }
    org.junit.Assert.fail("$name: لون واحد على طول الصورة، يعني الشاشة ما رسمتش")
}
