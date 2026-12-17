plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.personal.padmapper"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.personal.padmapper"
        minSdk = 28
        targetSdk = 35
        versionCode = 8
        versionName = "1.7.0"
    }

    // 릴리스 서명 키 우선순위:
    //   1) CI(release 워크플로)가 GitHub Secrets 로 내려준 키스토어 (RELEASE_KEYSTORE_PATH 등 환경변수)
    //   2) 로컬 개발용 키스토어 (프로젝트 루트의 keystore/padmapper.jks, git에는 올리지 않음)
    //   3) 디버그 키스토어 (PR/push CI의 "빌드가 되는지만 확인" 용도 — 서명 비밀이 없어도 항상 빌드는 통과해야 한다)
    signingConfigs {
        create("release") {
            val ciKeystorePath = System.getenv("RELEASE_KEYSTORE_PATH")
            val localKeystore = file("../keystore/padmapper.jks")
            when {
                !ciKeystorePath.isNullOrBlank() && file(ciKeystorePath).exists() -> {
                    storeFile = file(ciKeystorePath)
                    storePassword = System.getenv("RELEASE_KEYSTORE_PASSWORD") ?: ""
                    keyAlias = System.getenv("RELEASE_KEY_ALIAS") ?: ""
                    keyPassword = System.getenv("RELEASE_KEY_PASSWORD") ?: ""
                }
                localKeystore.exists() -> {
                    storeFile = localKeystore
                    storePassword = "padmapper"
                    keyAlias = "padmapper"
                    keyPassword = "padmapper"
                }
                else -> {
                    val debugKeystore = file(System.getProperty("user.home") + "/.android/debug.keystore")
                    storeFile = debugKeystore
                    storePassword = "android"
                    keyAlias = "androiddebugkey"
                    keyPassword = "android"
                }
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
        }
    }

    buildFeatures {
        aidl = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
    implementation("org.lsposed.hiddenapibypass:hiddenapibypass:4.3")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
