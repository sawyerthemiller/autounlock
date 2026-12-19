plugins {
    id("com.android.application")
}

android {
    namespace = "com.autounlock.aa"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.autounlock.aa"
        minSdk = 27
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        release {
            // Kept whole: R8 must not rename the hook class named in assets/xposed_init.
            isMinifyEnabled = false
            // Signed with the debug key so the release APK installs by sideload, like the Leopard apps.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    // Xposed API — provided by the LSPosed/Vector framework at runtime, so compileOnly.
    compileOnly("de.robv.android.xposed:api:82")
}
