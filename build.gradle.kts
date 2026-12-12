plugins {
    id("com.android.application") version "8.10.1" apply false
    id("org.jetbrains.kotlin.android") version "2.0.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21" apply false
    id("com.google.gms.google-services") version "4.4.2" apply false
    // Hilt بيولّد الاعتماديات بوقت البناء، وKSP هي اللي بتشغّل المعالج (مش kapt، فمفيش خطوة جافا زيادة).
    // Hilt generates the wiring at build time, and KSP runs the processor (not kapt, so no extra Java step).
    id("com.google.devtools.ksp") version "2.0.21-1.0.28" apply false
    id("com.google.dagger.hilt.android") version "2.52" apply false
}
