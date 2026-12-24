plugins {
    id("com.android.library")
}

// The Switch 2 engine nx2marquee carries, Swap2-Native (swap2/README.md): the release's Java and resources, vendored at one tag
// under names of their own by swap2/update.py, built here as a library; its compiled engine and assets come from the same release's
// APK, which swap2/stage.py stages in packaging/android-apk/.cache/swap2. GPL-3.0-or-later; Swap2-Native is mamcjr/Swap2-Native.
val swap2 = rootProject.layout.projectDirectory.dir("../swap2")
val staged = rootProject.layout.projectDirectory.dir("../packaging/android-apk/.cache/swap2")

android {
    // not the release's own (dev.nxnative.android), which is the Switch engine's here
    namespace = "dev.swap2nat.android"
    compileSdk = 37
    ndkVersion = "29.0.14206865"

    defaultConfig {
        // the release's own is 33: Marquee offers nothing of it on an older phone (Swap2Embed.runsHere)
        minSdk = 28
        ndk { abiFilters += listOf("arm64-v8a") }
    }

    // its BuildConfig is generated from the release APK's own (swap2/gen), not by AGP
    buildFeatures { buildConfig = false }

    sourceSets {
        getByName("main") {
            manifest.srcFile(swap2.file("AndroidManifest.xml"))
            java.srcDirs(swap2.dir("src/main/java"), swap2.dir("src/ondevice/java"), swap2.dir("gen/java"), swap2.dir("embed/java"))
            res.srcDirs(swap2.dir("src/main/res"), swap2.dir("gen/res"))
            assets.srcDir(swap2.dir("gen/assets"))
            if (staged.dir("jniLibs").asFile.exists()) jniLibs.srcDir(staged.dir("jniLibs"))
            if (staged.dir("assets").asFile.exists()) assets.srcDir(staged.dir("assets"))
        }
    }

    externalNativeBuild {
        cmake {
            version = "3.22.1"
            path = swap2.file("embed/cpp/CMakeLists.txt").asFile
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}
