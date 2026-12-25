plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("com.google.gms.google-services")
    id("org.jetbrains.kotlin.plugin.compose")
    id("jacoco")
    id("com.google.devtools.ksp")
    id("com.google.dagger.hilt.android")
}

// ملف واحد للناس كلها: التطبيق بيتشحن كـAPK موحّد واحد فيه كود المعماريتين، ومفيش نسخة لكل
// معمارية خالص. المعماريات اللي بتتشحن بتتحدد من `ndk { abiFilters }` تحت، والـAAB بيقرا نفس القائمة.
// One file for everyone: the app ships as a single universal APK that carries both architectures'
// code, and there are no per-ABI variants at all. Which ABIs ship is decided by `ndk { abiFilters }`
// below, and the AAB reads the same list.
android {
    namespace = "com.maat.legal"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.maat.legal"
        minSdk = 24
        targetSdk = 36
        // versionCode رقم بناء داخلي بيزيد واحد كل مرة، والتاج على جيت هب (vNN) بيساويه، ومنه التطبيق بيعرف
        // فيه تحديث ولا لأ. versionName هو الاسم الظاهر للناس: 1.0 ثم 1.1 ثم 1.2.
        // versionCode is an internal build number that goes up by one each time; the GitHub tag (vNN) equals
        // it, and the app tells whether there is an update from it. versionName is the name people see:
        // 1.0, then 1.1, then 1.2.
        versionCode = 51
        versionName = "1.1.4"
        // اختبار الجهاز (androidTest) بيشتغل على المحاكي أو التليفون بنفس الrunner ده.
        // The on-device test (androidTest) runs on an emulator or a phone with this runner.
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // إيميلات مالكي التطبيق (مفصولة بفواصل) بتيجي من متغيّر في المستودع، عشان حساباتهم تبان
        // «معلم» من غير مستند في الكونسول. القيمة الفاضية معناها مفيش مالكين مضافين.
        // The app owners' emails (comma-separated) come from a repository variable, so their accounts
        // read as "teacher" without a console document. An empty value adds no owners.
        buildConfigField(
            "String",
            "MAAT_OWNER_EMAILS",
            "\"${project.findProperty("MAAT_OWNER_EMAILS") ?: ""}\""
        )

        // توكن App Check مالوش وجود في نسخة الإصدار: الحقل بيتولد فاضي هناك، والقيمة بتتحط في
        // بناء الـdebug بس (تحت في buildTypes). توكن ديبج في الإصدار معناه توكن بيتوزّع مع التطبيق.
        // The App Check token has no place in a release: the field is empty there, and the value is
        // set for debug builds only (in buildTypes below). A debug token in a release is a token
        // shipped with the app.
        buildConfigField("String", "MAAT_APP_CHECK_DEBUG_TOKEN", "\"\"")

        // DSN بتاع مشروع Sentry (maat-legal / maat-android). ده مش سر: كل تطبيق أندرويد بيشيل الـDSN
        // جواه، وهو مجرد عنوان بيوجّه الكراشات للمشروع. اللي بيسيب التطبيق هو تقارير الكراش نفسها،
        // ومن غير بيانات شخصية. القيمة الفاضية بتقفل الإرسال خالص.
        // The DSN of the Sentry project (maat-legal / maat-android). It is not a secret: every Android
        // app carries its DSN, and it only routes crashes to the project. What leaves the app is the
        // crash report itself, with no personal data. An empty value turns sending off completely.
        buildConfigField(
            "String",
            "SENTRY_DSN",
            "\"https://1992b29a0c6020c83878ebaea1ee5aa0@o4512567668965376.ingest.de.sentry.io/4512594958942288\""
        )

        // عنوان خدمة المساعد: بيتقرا من خاصية بناء (-PMAAT_ASSISTANT_ENDPOINT) أو من متغير بيئة بنفس
        // الاسم وقت البناء، ومفيش عنوان مكتوب في الكود. العنوان مش سر، فبيتشحن في نسخة الإصدار كمان؛
        // والبناء اللي مابيمررش القيمة بيطلع من غير عنوان، والشاشة بتقول كده بدل ما تبعت لمكان غلط.
        // The assistant service address: read from a build property (-PMAAT_ASSISTANT_ENDPOINT) or an
        // environment variable of the same name at build time; no address is written in the code. The
        // address is not a secret, so a release build carries it too; a build that passes nothing gets
        // no address, and the screen says so instead of sending somewhere wrong.
        buildConfigField(
            "String",
            "MAAT_ASSISTANT_ENDPOINT",
            "\"${project.findProperty("MAAT_ASSISTANT_ENDPOINT") ?: System.getenv("MAAT_ASSISTANT_ENDPOINT") ?: ""}\""
        )

        // ده اللي بيحدد المعماريات اللي بتتشحن في الملف الموحّد وفي الـAAB.
        // This is what decides which ABIs ship inside the universal APK and the AAB.
        ndk {
            // Both phone ABIs: a family member's device is 32-bit, so armeabi-v7a must ship.
            // x86/x86_64 are dropped (~57 MB unpacked); no phone uses them.
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }

    // التوقيع بيجي من متغيرات بيئة وقت النشر، ومفيش أي مفتاح في المستودع.
    // The release is signed from environment variables at publish time; no key lives in the repo.
    // لما MAAT_KEYSTORE_PATH يكون فاضي، نسخة الإصدار بتتبني غير موقّعة ولا بيفشل البناء.
    // When MAAT_KEYSTORE_PATH is empty the release builds unsigned and nothing fails.
    signingConfigs {
        create("publish") {
            val storePath = System.getenv("MAAT_KEYSTORE_PATH")
            if (!storePath.isNullOrBlank()) {
                storeFile = file(storePath)
                storePassword = System.getenv("MAAT_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("MAAT_KEY_ALIAS")
                keyPassword = System.getenv("MAAT_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            // التوكن بيتقرا من خاصية البناء (secret عند الناشر) في الـdebug بس.
            // The token is read from the build property (a secret on the publisher's side) in debug only.
            buildConfigField(
                "String",
                "MAAT_APP_CHECK_DEBUG_TOKEN",
                "\"${project.findProperty("MAAT_APP_CHECK_DEBUG_TOKEN") ?: ""}\""
            )
            // المحاكي اللي الـCI بيشغّل عليه الفحص x86_64، والحزمة بتشحن arm64-v8a وarmeabi-v7a بس،
            // فالتثبيت بيرفض بـINSTALL_FAILED_NO_MATCHING_ABIS. النسخة التجريبية بس بتاخد x86_64 كمان،
            // والمكتبة الأصلية فيها x86_64 فعلًا (jni/x86_64/libsherpa-onnx-jni.so جوه الـAAR).
            // نسخة الإصدار اللي الدكتور بينزّلها بتفضل على معماريات التليفونات، فحجمها ما بيتغيّرش.
            // The emulator CI runs the check on is x86_64 while the package ships arm64-v8a and
            // armeabi-v7a only, so the install is refused with INSTALL_FAILED_NO_MATCHING_ABIS. The
            // debug build takes x86_64 as well, and the native library really carries it
            // (jni/x86_64/libsherpa-onnx-jni.so inside the AAR). The release the doctor downloads
            // stays on the phone ABIs, so its size does not change.
            ndk {
                abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
            }
        }
        release {
            // R8: تصغير الكود وإخفاء الأسماء، مع قواعد حفظ للي بيتنادى من الكود الأصلي أو بالانعكاس.
            // R8: smaller code and obfuscation, with keep rules for what native code or reflection calls by name.
            // R8 بيتشغل افتراضيًا، وبيتقفل بـ-Pmaat.noMinify لما جهاز البناء ميكونش عنده ذاكرة كفاية.
            // R8 runs by default and is switched off with -Pmaat.noMinify on a low-memory builder.
            isMinifyEnabled = !project.hasProperty("maat.noMinify")
            isShrinkResources = !project.hasProperty("maat.noMinify")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // التوقيع بيتطبق بس لما المفتاح يكون موجود في البيئة.
            // Signing is applied only when the key is present in the environment.
            if (!System.getenv("MAAT_KEYSTORE_PATH").isNullOrBlank()) {
                signingConfig = signingConfigs.getByName("publish")
            }
        }
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        // جرة الاختبارات بتشتغل جوه ذاكرة محدودة، وبلا حدود واضحة بتتقتل (731) في نص الطقم.
        // The test JVM runs inside a small memory box; with no explicit limits it gets killed (137)
        // halfway through the suite.
        unitTests.all {
            // كل كلاس اختبار في جرة لوحده: الشاشات اللي بتسيب أنيميشن أو مؤقت شغال بتخلّي
            // إسبريسو ما يوصلش للسكون، وده بيفصل الكلاسات عن بعض من غير ما نلمس تأكيدات.
            // One JVM per test class: a screen that leaves an animation or timer running keeps
            // Espresso from ever idling, and this separates the classes without touching assertions.
            it.forkEvery = 1
            it.maxHeapSize = "320m"
            it.jvmArgs("-XX:MaxMetaspaceSize=160m", "-XX:+UseSerialGC")
            // Robolectric بينزّل جرة أندرويد ١٤ من Maven وقت تشغيل الاختبارات. لو الشبكة وقعت
            // في اللحظة دي، الطقم كله بيفشل بـIOException مش عشان الكود. الـCI بينزّل الجرة
            // مرة واحدة ويحدد مكانها هنا، فRobolectric بيقراها من القرص.
            // Robolectric downloads the Android 14 runtime jar from Maven while the tests run. If
            // the network drops at that moment the whole suite fails with an IOException that has
            // nothing to do with the code. CI stages the jar once and points here, so Robolectric
            // reads it from disk instead.
            val robolectricDir = System.getenv("ROBOLECTRIC_OFFLINE_DIR")
            if (!robolectricDir.isNullOrBlank()) {
                it.systemProperty("robolectric.offline", "true")
                it.systemProperty("robolectric.dependency.dir", robolectricDir)
            }
        }
    }

    // مكتبات النيتف (WebRTC وsherpa) بتتخزن مضغوطة جوه الـAPK: الملف بيصغر حوالي ٢٢ ميجا، والتثبيت
    // بيفك الضغط على الجهاز. من غير كده الـAPK بيعدّي حد تليجرام ٥٠ ميجا.
    // The native libraries (WebRTC and sherpa) are stored compressed inside the APK: the file shrinks by
    // about 22 MB and the install unpacks them on the device. Without this the APK passes Telegram's 50 MB limit.
    packaging {
        jniLibs {
            useLegacyPackaging = true
            // مكتبات x86 وx86_64 بتتخزن جوه النسخة الموحّدة بس (النسخ المفصولة أصلاً مش بتشحنهم)،
            // وكانوا حوالي ٣٣ ميجا من ٧٧، يعني ٤٢٪ من الملف لمعماريات مفيش تليفون بيستخدمها.
            // الاستثناء هنا بيمنعهم من كل نسخة، وبيعتمد على packaging لأن splits.include مش بتأثر
            // على الـuniversal APK.
            // x86 وx86_64 بيتشالوا من كل نسخة إلا الـdebug، والاستثناء نفسه بقى لكل نسخة على حدة تحت
            // في `androidComponents`: نسخة الإصدار بتوفر حوالي ٣٣ ميجا زي الأول، والـdebug محتاج
            // x86_64 عشان المحاكي اللي الـCI بيشغّل عليه الفحص.
            // x86 and x86_64 are dropped from every variant except debug, and the exclusion itself is
            // per variant in `androidComponents` below: the release still saves about 33 MB, and the
            // debug needs x86_64 for the emulator CI runs the check on.
        }
    }

    buildFeatures {
        viewBinding = true
        buildConfig = true
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    // البوابة: أي مشكلة جديدة بتفشّل البناء، والقديم كله متسجّل في lint-baseline.xml.
    // The gate: a new problem fails the build, and everything that exists today is recorded in
    // lint-baseline.xml.
    lint {
        abortOnError = true
        checkReleaseBuilds = true
        baseline = file("lint-baseline.xml")
        // النص اللي ليه توأم في values-en لازم يبقى له توأم، وإلا البناء بيفشل.
        // A string with a twin in values-en must keep its twin, or the build fails.
        error += setOf("MissingTranslation", "MissingDefaultResource")
        // تقارير بالعربي والإنجليزي في نفس الملف، ومفيش داعي تحذير على كل سطر.
        // Reports come in Arabic and English in the same file, so no per-line warning about that.
        disable += setOf("TyposInComments")
    }
}

// استثناء مكتبات x86 وx86_64 من كل نسخة إلا الـdebug.
// The x86 and x86_64 libraries are excluded from every variant except debug.
//
// نسخة الإصدار بتفضل على معماريات التليفونات (arm64-v8a وarmeabi-v7a)، فحجم اللي بينزّله الدكتور ما
// بيتغيّرش. الـdebug بس هو اللي بياخد x86_64، عشان محاكي الـCI اللي بيشغّل فحص الجهاز x86_64.
// The release stays on the phone ABIs (arm64-v8a and armeabi-v7a), so the size the doctor downloads
// does not change. Only debug takes x86_64, because the CI emulator that runs the on-device check is
// x86_64.
androidComponents {
    onVariants { variant ->
        if (variant.buildType != "debug") {
            variant.packaging.jniLibs.excludes.addAll(listOf("lib/x86/**", "lib/x86_64/**"))
        }
    }
}

// ---------------------------------------------------------------- التغطية / coverage
// تغطية الاختبارات (JaCoCo) على اختبارات الوحدة بس، ومقفولة افتراضيًا: تشغيل الاختبارات على جهاز
// المطوّر بيفضل بنفس السرعة، والـCI هو اللي بيفتحها مرة واحدة بـ-Pmaat.coverage=true وبعدها بيكتب
// تقرير XML بيروح لـCodecov. اللي بيتقاس كود التطبيق، مش الكود المتولّد ولا الاختبارات نفسها.
// Unit-test coverage (JaCoCo), off by default: a developer's test run stays as fast as it is today,
// and CI is what turns it on once with -Pmaat.coverage=true and then writes the XML report that goes
// to Codecov. What gets measured is app code, not generated code and not the tests themselves.
val coverageEnabled: Boolean = providers.gradleProperty("maat.coverage").orNull?.toBoolean() ?: false

jacoco {
    toolVersion = "0.8.12"
}

tasks.withType<Test>().configureEach {
    configure<org.gradle.testing.jacoco.plugins.JacocoTaskExtension> {
        // مقفول افتراضيًا: الـagent بيضيف وقت على كل جرة اختبار، والتشغيل العادي مش محتاجه.
        // Off by default: the agent adds time to every test JVM and an ordinary run does not need it.
        isEnabled = coverageEnabled
        // Robolectric بيعمل shadow لكلاسات من الـJDK نفسه، والـagent بيرمي عليهم من غير السطر ده.
        // Robolectric shadows some of the JDK's own classes, and the agent throws on them without this.
        isIncludeNoLocationClasses = true
        excludes = listOf("jdk.internal.*")
    }
}

tasks.register<org.gradle.testing.jacoco.tasks.JacocoReport>("jacocoTestReport") {
    group = "verification"
    description = "تقرير تغطية XML وHTML لاختبارات الوحدة، وبيحتاج -Pmaat.coverage=true / XML and HTML coverage for the unit tests, needs -Pmaat.coverage=true"
    dependsOn("testDebugUnitTest")
    // من غير التغطية مفيش بيانات تنفيذ، وتقرير 0% بيضلل بدل ما يفيد.
    // Without coverage there is no execution data, and a 0% report misleads instead of helping.
    onlyIf { coverageEnabled }
    reports {
        xml.required.set(true)
        html.required.set(true)
        csv.required.set(false)
    }
    // كود التطبيق بس: المتولّد (R وBuildConfig) والاختبارات مش داخلين في الحساب. الوحدة كلها كوتلن،
    // فمخرجات الكوتلن هي كل الكود. / App code only: generated classes (R, BuildConfig) and the tests
    // are left out. The module is all Kotlin, so the Kotlin output is the whole app code.
    classDirectories.setFrom(
        files(layout.buildDirectory.dir("tmp/kotlin-classes/debug")).asFileTree.matching {
            exclude(
                "**/R.class",
                "**/R\$*.class",
                "**/BuildConfig.*",
                "**/Manifest*.*",
                "**/*Test*.*",
                "**/*\$*\$Companion.class"
            )
        }
    )
    sourceDirectories.setFrom(files("src/main/java"))
    executionData.setFrom(layout.buildDirectory.file("jacoco/testDebugUnitTest.exec"))
}

dependencies {
    // تقارير الكراش بس. sentry-android-core من غير الـNDK ومن غير حارس الـANR، فمفيش مكتبات أصلية
    // ولا خيط زيادة على الجهاز. / Crash reports only. sentry-android-core carries no NDK and no ANR
    // watchdog, so no native libraries and no extra thread on the device.
    implementation("io.sentry:sentry-android-core:8.68.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.recyclerview:recyclerview:1.3.2")

    // Screens move to Jetpack Compose one at a time; the XML versions stay until each is proven.
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    // A once-a-day update check in the background, so a user who never opens the app still hears
    // about a release. WorkManager only runs it when the phone has a network.
    implementation("androidx.work:work-runtime-ktx:2.9.1")

    // Coroutines: الشغل في الخلفية بقى بـsuspend بدل Thread وHandler.
    // Coroutines: background work is suspend-based instead of Thread and Handler.
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    // On-device speech denoising (DPDFNet2 48 kHz HR). Local AAR, see NOTICE.
    implementation(files("libs/sherpa-onnx-2.0.3.aar"))

    implementation(platform("com.google.firebase:firebase-bom:33.7.0"))
    implementation("com.google.firebase:firebase-auth-ktx")
    // الدخول بجوجل: play-services-auth بيرجع توكن الهوية، وفايربيز بيحوله لبيانات اعتماد.
    // Google sign-in: play-services-auth returns the identity token, and Firebase turns it into a credential.
    implementation("com.google.android.gms:play-services-auth:21.3.0")
    implementation("com.google.firebase:firebase-firestore-ktx")
    implementation("com.google.firebase:firebase-messaging-ktx")

    // صوت المكالمة (WebRTC): النسخة اللي بتتصان من Stream بدل مكتبة جوجل المتوقفة، من Maven Central.
    // Call audio (WebRTC): the maintained Stream build instead of Google's retired library, from Maven Central.
    implementation("io.getstream:stream-webrtc-android:1.3.10")
    // App Check: التوكن بيتبعت مع كل نداء للخدمة، وقيمته بتجيله من البناء مش من الكود.
    // App Check: the token rides with every service call, and its value comes from the build, not the code.
    implementation("com.google.firebase:firebase-appcheck")

    // تسريب الذاكرة في نسخة التطوير: LeakCanary بيركب نفسه عند البدء، ومابيدخلش نسخة الإصدار أصلاً.
    // Memory leaks in debug builds: LeakCanary installs itself at startup and never enters a release.
    debugImplementation("com.squareup.leakcanary:leakcanary-android:2.14")

    // Baseline Profile: الملف اللي بيوصف مسار الإقلاع، وprofileinstaller هو اللي بيتركبه على الجهاز.
    // Baseline Profile: the file that describes the startup path, installed on the device by profileinstaller.
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")

    // Hilt: كل اعتمادية بتتعرّف في مكان واحد، والشاشة بتاخد اللي بتستخدمه بس.
    // Hilt: every dependency is declared once, and a screen takes only what it uses.
    implementation("com.google.dagger:hilt-android:2.52")
    ksp("com.google.dagger:hilt-android-compiler:2.52")
    // hiltViewModel() للشاشات اللي بقت Compose.
    // hiltViewModel() for the screens that are Compose now.
    implementation("androidx.hilt:hilt-navigation-compose:1.2.0")

    // ViewModels: الحالة بتعيش أطول من إعادة الرسم، والشاشة بتستقبلها زي ما هي.
    // ViewModels: the state outlives a redraw, and the screen receives it as it is.
    implementation("androidx.activity:activity-ktx:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test:core:1.6.1")

    // اختبار الجهاز: نفس مكتبات androidx.test، وCompose test بيتنفّذ على المحاكي أو التليفون.
    // The on-device test: the same androidx.test libraries, and the Compose test runs on an emulator
    // or a phone. The BOM comes again here because the implementation one does not reach this
    // configuration.
    androidTestImplementation(platform("androidx.compose:compose-bom:2024.12.01"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test:core:1.6.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
}
