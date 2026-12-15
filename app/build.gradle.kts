plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.roll20app.vttvault"
    compileSdk {
        version = release(36)
    }

    defaultConfig {
        applicationId = "com.roll20app.vttvault"
        minSdk = 24
        targetSdk = 36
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
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(libs.appcompat)
    implementation(libs.material)
    implementation(libs.activity)
    implementation(libs.constraintlayout)
    testImplementation(libs.junit)
    androidTestImplementation(libs.ext.junit)
    androidTestImplementation(libs.espresso.core)
    implementation("com.tom-roush:pdfbox-android:2.0.27.0")
    // OCR hors ligne (modèle latin embarqué dans l'APK) pour les PDF sans texte
    implementation("com.google.mlkit:text-recognition:16.0.1")
}