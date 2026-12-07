plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("com.google.gms.google-services")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.maat.legal"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.maat.legal"
        minSdk = 24
        targetSdk = 36
        // رقم الإصدار هو المصدر الوحيد، والاسم بيتولد منه فمش ممكن يتفرقوا.
        // The version code is the only source; the name is derived from it so they cannot drift.
        versionCode = 31
        versionName = "0.1." + versionCode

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

dependencies {
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.recyclerview:recyclerview:1.3.2")

    // Screens move to Jetpack Compose one at a time; the XML versions stay until each is proven.
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui-tooling-preview")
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
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")

    // On-device speech denoising (DPDFNet2 48 kHz HR). Local AAR, see NOTICE.
    implementation(files("libs/sherpa-onnx-2.0.3.aar"))

    implementation(platform("com.google.firebase:firebase-bom:33.7.0"))
    implementation("com.google.firebase:firebase-auth-ktx")
    // الدخول بجوجل: play-services-auth بيرجع توكن الهوية، وفايربيز بيحوله لبيانات اعتماد.
    // Google sign-in: play-services-auth returns the identity token, and Firebase turns it into a credential.
    implementation("com.google.android.gms:play-services-auth:21.3.0")
    implementation("com.google.firebase:firebase-firestore-ktx")
    implementation("com.google.firebase:firebase-messaging-ktx")
    // Firebase AI Logic: النداء على Gemini بيعدي على الخدمة، والمفتاح مش في الكود.
    // Firebase AI Logic: the Gemini call goes through the service, and no key sits in the code.
    implementation("com.google.firebase:firebase-ai:16.2.0")
    // App Check: التوكن بيتبعت مع كل نداء للخدمة، وقيمته بتجيله من البناء مش من الكود.
    // App Check: the token rides with every service call, and its value comes from the build, not the code.
    implementation("com.google.firebase:firebase-appcheck")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test:core:1.6.1")
}
