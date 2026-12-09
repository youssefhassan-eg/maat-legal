# قواعد الحفظ لـR8: الأسماء اللي بتتنادى من كود مش كوتلن، فمينفعش تتشال أو تتغيّر.
# Keep rules for R8: names that are called from outside Kotlin, so they cannot be removed or renamed.

# sherpa-onnx: الجافا بتتنادى من الكود الأصلي بالاسم الكامل.
# sherpa-onnx: the native library calls these classes by their full name.
-keep class com.k2fsa.sherpa.onnx.** { *; }
-keepclassmembers class com.k2fsa.sherpa.onnx.** { *; }

# Firebase: مكتبة فايربيز بتشحن قواعد R8 بتاعتها (consumer rules) جوه الـAAR، وده اللي بيحمي
# اللي بيتنادى بالانعكاس. القاعدتين الواسعتين اللي كانوا هنا (-keep لكل com.google.firebase.**
# وcom.google.android.gms.**) كانوا بيمنعوا التصغير من شغلهم وبيكبّروا الـAPK من غير داعي.
# Firebase ships its own R8 consumer rules inside the AARs, and those are what protect the reflectively
# reached members. The two broad rules that used to sit here (-keep on all of com.google.firebase.**
# and com.google.android.gms.**) stopped the shrinker from doing its job and grew the APK for nothing.
-dontwarn com.google.firebase.**
-dontwarn com.google.android.gms.**

# الأخطاء اللي بتتسجل باسم الكلاس، فالأسماء بتفضل مفهومة في السجل.
# Logged errors carry the class name, so the names stay readable in the log.
-keepnames class com.maat.legal.** { *; }

# أي حاجة بتتنادى من XML أو بالاسم في المانيفست.
# Anything reached from XML or by name from the manifest.
-keep class * extends android.app.Activity
-keep class * extends android.app.Application
-keep class * extends android.app.Service
-keep class * extends android.content.BroadcastReceiver
-keep class * extends android.content.ContentProvider

# مكتبات اختيارية بتظهر في التحذيرات وبنتعامل معاها لو موجودة.
# Optional libraries that show up in the warnings and are handled when present.
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
