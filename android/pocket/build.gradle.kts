plugins {
    id("com.android.library")
}

// The Pocket Native engine nx2marquee carries for 3DS games (pocket/README.md): the release's Java, vendored at one tag by
// pocket/update.py, built here as a library; its compiled engine and assets come from the same release's APK, which
// pocket/stage.py stages in packaging/android-apk/.cache/pocket. MIT and, for its multiplayer code, GPL-3.0;
// Pocket Native is whovian64/pocket-native.
val pocket = rootProject.layout.projectDirectory.dir("../pocket")
val staged = rootProject.layout.projectDirectory.dir("../packaging/android-apk/.cache/pocket")

android {
    namespace = "io.github.pocketnative"
    compileSdk = 37

    // the release's own is 30: Marquee offers nothing of it on an older phone (PocketEmbed.runsHere)
    defaultConfig { minSdk = 28 }

    buildFeatures { buildConfig = false }

    sourceSets {
        getByName("main") {
            manifest.srcFile(pocket.file("AndroidManifest.xml"))
            java.srcDirs(pocket.dir("src/main/java"), pocket.dir("gen/java"), pocket.dir("embed/java"))
            res.srcDirs(pocket.dir("embed/res"))
            assets.srcDir(pocket.dir("gen/assets"))
            if (staged.dir("jniLibs").asFile.exists()) jniLibs.srcDir(staged.dir("jniLibs"))
            if (staged.dir("assets").asFile.exists()) assets.srcDir(staged.dir("assets"))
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
