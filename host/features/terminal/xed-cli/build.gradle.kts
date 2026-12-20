plugins {
    id("com.android.library")
}

val vdsSkipNative = providers.gradleProperty("vdsSkipNative").map(String::toBooleanStrict).orElse(false).get()


android {
    namespace = "com.rk.xed_cli"
    ndkVersion = "29.0.14206865"
    compileSdk = 36

    defaultConfig {
        minSdk = 26
        ndk {
            abiFilters += "arm64-v8a"
        }

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        if (!vdsSkipNative) {
            externalNativeBuild {
                cmake {
                    cppFlags("")
                }
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    if (!vdsSkipNative) {
        externalNativeBuild {
            cmake {
                path("src/main/cpp/CMakeLists.txt")
                version = "4.1.0"
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
}
