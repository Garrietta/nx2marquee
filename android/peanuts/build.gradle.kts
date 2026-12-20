plugins {
    id("com.android.library")
}

// The Peanuts Native engine nx2marquee carries (peanuts/README.md): the release's Java and resources, vendored at
// one tag by peanuts/update.py, built here as a library; its compiled engine (lib/arm64-v8a) and assets come from the
// same release's APK, which the Android app workflow stages in packaging/android-apk/.cache/peanuts. GPL-3.0, like
// this app; Peanuts Native is igawa6/peanuts-native.
val peanuts = rootProject.layout.projectDirectory.dir("../peanuts")
val staged = rootProject.layout.projectDirectory.dir("../packaging/android-apk/.cache/peanuts")

android {
    namespace = "dev.nxnative.android"
    compileSdk = 37

    defaultConfig {
        // the release's own is 31; nx2marquee's 28 (every Peanuts page is opened on a phone that runs it)
        minSdk = 28
    }

    // its BuildConfig is generated from the release APK's own (peanuts/gen), not by AGP
    buildFeatures { buildConfig = false }

    sourceSets {
        getByName("main") {
            manifest.srcFile(peanuts.file("AndroidManifest.xml"))
            java.srcDirs(
                peanuts.dir("src/main/java"), peanuts.dir("src/ondevice/java"), peanuts.dir("src/mistel/java"),
                peanuts.dir("gen/java"), peanuts.dir("embed/java"),
            )
            res.srcDirs(peanuts.dir("src/main/res"), peanuts.dir("src/variant-test/res"), peanuts.dir("gen/res"))
            if (staged.dir("jniLibs").asFile.exists()) jniLibs.srcDir(staged.dir("jniLibs"))
            if (staged.dir("assets").asFile.exists()) assets.srcDir(staged.dir("assets"))
        }
        // the Peanuts release's look (its peanut icon and colours) overrides main's by name, as in its own build
        getByName("debug") { res.srcDirs(peanuts.dir("src/peanuts/res")) }
        getByName("release") { res.srcDirs(peanuts.dir("src/peanuts/res")) }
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
