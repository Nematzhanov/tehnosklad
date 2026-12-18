plugins { id("com.android.application") }
android {
    namespace = "ru.tehnosklad"
    compileSdk = 36
    defaultConfig {
        applicationId = "ru.tehnosklad"
        minSdk = 28
        targetSdk = 36
        versionCode = 4
        versionName = "0.4"
    }
    buildFeatures { buildConfig = true } // VERSION_NAME в «О приложении»
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }
    testOptions { unitTests.isReturnDefaultValues = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
dependencies {
    implementation("androidx.appcompat:appcompat:1.7.1")
    implementation("com.google.android.material:material:1.12.0")
    testImplementation("junit:junit:4.13.2")
}
