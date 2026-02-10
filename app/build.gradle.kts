import org.gradle.kotlin.dsl.implementation
import java.io.FileInputStream
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.example.herenavigation"
    compileSdk {
        version = release(36)
    }

    buildFeatures {
        buildConfig = true
    }

    defaultConfig {
        applicationId = "com.example.herenavigation"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner =
            "androidx.test.runner.AndroidJUnitRunner"

        val localProps = Properties()
        val localPropsFile =
            rootProject.file("local.properties")

        if (localPropsFile.exists()) {
            localProps.load(
                FileInputStream(localPropsFile)
            )
        }

        buildConfigField(
            "String",
            "HERE_ACCESS_KEY_ID",
            "\"${localProps.getProperty("HERE_ACCESS_KEY_ID")}\""
        )
        buildConfigField(
            "String",
            "HERE_ACCESS_KEY_SECRET",
            "\"${localProps.getProperty("HERE_ACCESS_KEY_SECRET")}\""
        )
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
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.appcompat)
    implementation(files("libs/heresdk-navigate-android-4.25.1.0.255631.aar"))
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)

}