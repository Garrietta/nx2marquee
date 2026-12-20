plugins {
    id("com.android.library")
}

// LibretroDroid by Filippo Scognamiglio (Swordfish90), GPL-3.0, as forked by NX Redux (nx-redux/nx-mobile,
// GPL-3.0): the runner nx2marquee's built-in emulation plays games with. See README.md and NOTICE.md.

// The native deps are git submodules; without them CMake fails deep in add_subdirectory with no hint.
listOf(
    "src/main/cpp/oboe/CMakeLists.txt",
    "src/main/cpp/libretro/libretro-common/include/libretro.h",
    "src/main/cpp/rcheevos/include/rc_client.h",
    "src/main/cpp/libchdr/CMakeLists.txt",
    "src/main/cpp/glslang/CMakeLists.txt",
    "src/main/cpp/SPIRV-Cross/CMakeLists.txt",
).firstOrNull { !file(it).exists() }?.let {
    throw GradleException(
        "libretrodroid's native dependencies are git submodules ($it is missing): " +
            "run git submodule update --init --recursive"
    )
}
android {
    namespace = "com.swordfish.libretrodroid"
    compileSdk = 37
    // The NDK the cores are built with (emulation/cores/ndk.mk, the Android app workflow); AGP's default moves with AGP.
    ndkVersion = "29.0.14206865"

    defaultConfig {
        minSdk = 26
        // nx2marquee ships arm64-v8a only (the app's abiFilters; the cores are arm64 builds): the other ABIs would only
        // cost build time.
        ndk { abiFilters += listOf("arm64-v8a") }
        consumerProguardFiles("consumer-rules.pro")
        externalNativeBuild {
            cmake {
                // Available arguments are inside ${SDK}/cmake/.../android.toolchain.cmake file
                arguments += "-DANDROID_STL=c++_static"
            }
        }
    }

    buildTypes {
        debug {
            externalNativeBuild {
                cmake {
                    // Release's optimisation (AGP builds it as RelWithDebInfo: -O2) with asserts kept: at -O0 the resampler
                    // and the renderer cost several times what players pay, so device measurements on a dev build misled.
                    // -O3 measured no faster than -O2 in this library.
                    arguments += listOf("-DCMAKE_C_FLAGS_DEBUG=-O2 -g", "-DCMAKE_CXX_FLAGS_DEBUG=-O2 -g")
                }
            }
        }
        release {
            isMinifyEnabled = false
        }
    }

    externalNativeBuild {
        cmake {
            version = "3.22.1"
            path = file("src/main/cpp/CMakeLists.txt")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

// Kotlin is AGP's built-in Kotlin, as in the app: its JVM target follows compileOptions (17).

dependencies {
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.11.0")
    testImplementation("junit:junit:4.13.2")
}
