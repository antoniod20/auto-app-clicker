import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// Text of the hidden reminder: personal, so it lives in a git-ignored file. Without it a generic text is used.
val reminder = Properties().apply {
    val file = rootProject.file("reminder.properties")
    if (file.exists()) file.reader(Charsets.UTF_8).use(::load)
}

fun javaString(text: String) =
    text.map { if (it.code in 32..126 && it != '"' && it != '\\') it.toString() else "\\u%04x".format(it.code) }
        .joinToString("", "\"", "\"")

android {
    namespace = "com.windclicker"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.windclicker"
        minSdk = 26
        targetSdk = 36
        versionCode = 2
        versionName = "1.1"
        buildConfigField("String", "REMINDER_NAME", javaString(reminder.getProperty("name", "Promemoria")))
        buildConfigField("String", "REMINDER_MESSAGE", javaString(reminder.getProperty("message", "Promemoria")))
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.mlkit.text.recognition)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.compose.ui.tooling)
    testImplementation(libs.junit)
}
