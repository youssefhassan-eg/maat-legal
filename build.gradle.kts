plugins {
    id("com.android.application") version "8.10.1" apply false
    id("org.jetbrains.kotlin.android") version "2.0.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21" apply false
    id("com.google.gms.google-services") version "4.4.2" apply false
    // KSP بدل KAPT: أسرع في البناء وبيمشي مع نسخة الكوتلن نفسها.
    // KSP instead of KAPT: faster builds, and it moves with the Kotlin version.
}
