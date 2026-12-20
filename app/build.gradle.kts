plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.roll20app.vttvault"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.roll20app.vttvault"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(libs.appcompat)
    implementation(libs.material)
    implementation(libs.activity)
    testImplementation(libs.junit)
    // Vraie implémentation org.json pour les tests JVM (android.jar n'en fournit que des stubs).
    testImplementation(libs.json)
    androidTestImplementation(libs.ext.junit)
    androidTestImplementation(libs.espresso.core)
    implementation(libs.pdfbox.android)
    // OCR hors ligne (modèle latin embarqué dans l'APK) pour les PDF sans texte
    implementation(libs.mlkit.text.recognition)
}