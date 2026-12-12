plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    // Firebase (Google/Facebook login) — app/google-services.json isi plugin se padhi jati hai
    id("com.google.gms.google-services")
}

android {
    namespace = "com.voiceludo.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.voiceludo.app"
        minSdk = 24
        targetSdk = 36
        // Har build par version khud badhta hai (APK debug aur AAB dono mein): GitHub Actions ka run number
        // har push/build par +1 hota hai -> versionCode = N + 500, versionName = "1.N" (1.2, 1.3, 1.4 ...).
        // +500 is liye: Play Store track par pehle se version 599 hai, naya versionCode us se upar chahiye
        // warna Play release ko shadow/block kar deta hai.
        // buld.py / build.py se push karne par har dafa naya run banta hai, isliye kuch haath se badalna nahi.
        // Local (bina GitHub) build mein purani value rehti hai.
        val ciRun = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull()
        versionCode = (ciRun ?: 2) + 500
        versionName = if (ciRun != null) "1.$ciRun" else "1.1"

        // appguard (.so): signature/package check native code mein — app/src/main/cpp/appguard.c
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
        externalNativeBuild { cmake { cppFlags += "" } }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    // FIXED debug key: GitHub Actions har build par nayi debug key banata hai, jis se SHA-1
    // badal jata aur Google login "error 10"/"no credentials" dene lagta. Ab har build isi
    // app/debug.keystore se sign hota hai, to SHA-1 hamesha ek hi rehta hai (Firebase mein
    // iska SHA-1 add hona zaroori hai). Yeh sirf DEBUG key hai (public), release key nahi.
    signingConfigs {
        create("upload") {
            val ksPath = System.getenv("UPLOAD_KEYSTORE_FILE")
            if (!ksPath.isNullOrEmpty()) {
                storeFile = file(ksPath)
                storePassword = System.getenv("UPLOAD_STORE_PASSWORD")
                keyAlias = System.getenv("UPLOAD_KEY_ALIAS")
                keyPassword = System.getenv("UPLOAD_KEY_PASSWORD")
            }
        }
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        debug {
            // PartyRoomScreen (bahut bada composable) debug-mode dexing (D8 --debug) mein VerifyError deta tha
            // ("copy-reference ... PositiveByteConstant") aur app khulte hi crash ho jati thi.
            // isDebuggable = false se D8 release mode mein dex karta hai (wahi bug nahi aata).
            // Signing wahi fixed debug.keystore rehti hai, isliye Google login SHA-1 nahi badalta.
            isDebuggable = false
            // R8 debug APK par bhi (jo APK bhi logon tak jaye, chhota + obfuscate + tez ho). Rules: proguard-rules.pro
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        release {
            // R8: poore app ka code chhota + obfuscate (jadx se parhna mushkil = modding hard). Rules: proguard-rules.pro.
            // Resource shrinking ab ON: naam se dhoondi jane wali tasveerein (room_tier_N) res/raw/keep.xml mein bachi hain.
            // Masla ho to: isMinifyEnabled = false / isShrinkResources = false.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = if (!System.getenv("UPLOAD_KEYSTORE_FILE").isNullOrEmpty()) signingConfigs.getByName("upload") else signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }

    kotlinOptions {
        jvmTarget = "1.8"
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.0")
    implementation(platform("androidx.compose:compose-bom:2024.06.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.navigation:navigation-compose:2.7.7")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.2")
    implementation("io.coil-kt:coil-compose:2.6.0")
    // GIF animate karne ke liye zaroori hai — warna dice-roll-animation.gif sirf ek static
    // frame dikhata hai, chalta nahi (Coil GIF frames ko by default decode nahi karta).
    implementation("io.coil-kt:coil-gif:2.6.0")
    // Admin panel se aane wali SVG files dikhane ke liye
    implementation("io.coil-kt:coil-svg:2.6.0")
    // Bekend (Go WebSocket server) se connect karne aur EmailJS ko real OTP email
    // bhejne ke liye — dono hi plain HTTP/WS calls hain, isliye halki si OkHttp
    // library kaafi hai (koi bhaari Retrofit/Ktor waghera nahi chahiye).
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    // Google Play Integrity: Google khud batata hai ke app asli hai aur Play Store se aayi hai (AppGate.kt / server integrity.go)
    implementation("com.google.android.play:integrity:1.4.0")
    // YouTube player WebView: iframe ke andar H.264 ko tarjeeh dene wali script (document-start) ke liye
    implementation("androidx.webkit:webkit:1.11.0")
    // Admin panel se aane wali .svga animation files chalane ke liye
    implementation("com.github.yyued:SVGAPlayer-Android:2.6.1")

    // Opus codec (OpusCodec.kt) — Concentus, pure Java (koi NDK nahi). Package: org.concentus. Maven Central se aata hai.
    implementation("io.github.jaredmdobson:concentus:1.0.2")

    // Google Play Billing (in-app purchases: packs / bills)
    implementation("com.android.billingclient:billing-ktx:8.0.0")

    // ---- Google login (Firebase Authentication + Credential Manager) ----
    implementation(platform("com.google.firebase:firebase-bom:33.5.1"))
    implementation("com.google.firebase:firebase-auth")
    implementation("androidx.credentials:credentials:1.3.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
    // Purana Google login (GoogleSignIn) — jin phones par Credential Manager nahi (GoogleSignInHelper.legacySignIn)
    implementation("com.google.android.gms:play-services-auth:21.2.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
}
