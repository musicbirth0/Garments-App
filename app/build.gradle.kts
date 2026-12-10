plugins { id("com.android.application") }
android {
    namespace = "com.garments.app"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.garments.app"
        minSdk = 28
        targetSdk = 35
        versionCode = 4
        versionName = "1.0.3"
    }
    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-test"
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
dependencies { implementation("androidx.core:core:1.15.0") }
