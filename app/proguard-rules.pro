# قواعد الحفظ لـR8: الأسماء اللي بتتنادى من كود مش كوتلن، فمينفعش تتشال أو تتغيّر.
# Keep rules for R8: names that are called from outside Kotlin, so they cannot be removed or renamed.

# sherpa-onnx: الجافا بتتنادى من الكود الأصلي بالاسم الكامل.
# sherpa-onnx: the native library calls these classes by their full name.
-keep class com.k2fsa.sherpa.onnx.** { *; }
-keepclassmembers class com.k2fsa.sherpa.onnx.** { *; }

# Firebase: بيتنادى بالانعكاس من الـSDK، وقواعده بتيجي مع المكتبة، وده احتياط.
# Firebase is reached reflectively by its own SDK; its consumer rules ship with the library, this is a belt.
-keep class com.google.firebase.** { *; }
-keep class com.google.android.gms.** { *; }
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
