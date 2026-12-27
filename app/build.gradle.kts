plugins {
    id("com.android.application")
}

android {
    namespace = "com.thinh.gshockgeo"
    compileSdk = 36
    buildToolsVersion = "36.1.0"

    defaultConfig {
        applicationId = "com.thinh.gshockgeo"
        minSdk = 33
        targetSdk = 36
        versionCode = providers.gradleProperty("versionCode").orNull?.toInt() ?: 2
        versionName = providers.gradleProperty("versionName").getOrElse("0.2")
    }

    buildTypes {
        // Sideloaded only. The debug key lets a release build install over a debug one and keep its permissions.
        release {
            signingConfig = signingConfigs.getByName("debug")
        }
    }
}

dependencies {
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    testImplementation("junit:junit:4.13.2")
}
