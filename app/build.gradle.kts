plugins {
    id("com.android.application")
    kotlin("android")
}
android {
    namespace = "io.github.rexstarbsv.netwatch"
    compileSdk = 36
    defaultConfig {
        applicationId = "io.github.rexstarbsv.netwatch"
        minSdk = 29
        targetSdk = 35
        versionCode = 19
        versionName = "1.0.4"
    }
    // Release signing comes from the environment or ~/.gradle/gradle.properties:
    // NETWATCH_KEYSTORE, NETWATCH_KEY_ALIAS, NETWATCH_STORE_PASSWORD, NETWATCH_KEY_PASSWORD.
    // Without all four the release build is unsigned, so a fresh clone still builds.
    fun setting(name: String): String? = System.getenv(name)?.takeIf { it.isNotBlank() } ?: (findProperty(name) as String?)?.takeIf { it.isNotBlank() }
    val ks = setting("NETWATCH_KEYSTORE")
    val ksAlias = setting("NETWATCH_KEY_ALIAS")
    val ksStorePw = setting("NETWATCH_STORE_PASSWORD")
    val ksKeyPw = setting("NETWATCH_KEY_PASSWORD")
    val canSign = ks != null && ksAlias != null && ksStorePw != null && ksKeyPw != null
    if (canSign) {
        signingConfigs {
            create("release") {
                storeFile = file(ks!!)
                storePassword = ksStorePw
                keyAlias = ksAlias
                keyPassword = ksKeyPw
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            if (canSign) signingConfig = signingConfigs.getByName("release")
        }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    lint { abortOnError = false }
    testOptions { unitTests.isReturnDefaultValues = true }
}
dependencies {
    testImplementation("junit:junit:4.13.2")
}
