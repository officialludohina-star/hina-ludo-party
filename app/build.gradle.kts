plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    // Firebase (Google/Facebook login) — app/google-services.json isi plugin se padhi jati hai
    id("com.google.gms.google-services")
}

// ---- AUTO VERSION ----
// GitHub Actions har run par GITHUB_RUN_NUMBER barhata hai (1, 2, 3 ...). Isi se versionCode aur
// versionName har build par khud upgrade hote hain. Local build (AndroidIDE/Termux) par run number
// nahi hota, to neeche wali fallback values use hoti hain.
// Agar Play Console mein pehle se isse bara versionCode upload ho chuka ho to
// gradle.properties mein VERSION_CODE_OFFSET=<number> daal do (code = run number + offset).
val baseVersionName = "1.1"
val ciRunNumber: Int? = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull()
val versionCodeOffset: Int = (project.findProperty("VERSION_CODE_OFFSET") as String?)?.toIntOrNull() ?: 0
val autoVersionCode: Int = if (ciRunNumber != null) ciRunNumber + versionCodeOffset else 3
val autoVersionName: String = if (ciRunNumber != null) "$baseVersionName.$ciRunNumber" else "$baseVersionName-local"

android {
    namespace = "com.voiceludo.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.voiceludo.app"
        minSdk = 24
        targetSdk = 36
        versionCode = autoVersionCode
        versionName = autoVersionName
    }

    // FIXED debug key: GitHub Actions har build par nayi debug key banata hai, jis se SHA-1
    // badal jata aur Google login "error 10"/"no credentials" dene lagta. Ab har build isi
    // app/debug.keystore se sign hota hai, to SHA-1 hamesha ek hi rehta hai (Firebase mein
    // iska SHA-1 add hona zaroori hai). Yeh sirf DEBUG key hai (public), release key nahi.
    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    // RELEASE key: Play Store ke liye. Keystore GitHub Secrets se aati hai (repo mein commit nahi hoti).
    signingConfigs {
        create("release") {
            val ksPath = System.getenv("KEYSTORE_PATH")
            if (ksPath != null && file(ksPath).exists()) {
                storeFile = file(ksPath)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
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

    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.14"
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
    // Admin panel se aane wali .svga animation files chalane ke liye
    implementation("com.github.yyued:SVGAPlayer-Android:2.6.1")

    // ---- Google login (Firebase Authentication + Credential Manager) ----
    implementation(platform("com.google.firebase:firebase-bom:33.5.1"))
    implementation("com.google.firebase:firebase-auth")
    implementation("androidx.credentials:credentials:1.3.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
}
