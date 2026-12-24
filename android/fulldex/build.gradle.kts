plugins {
    id("com.android.library")
}

// The Fulldex program nx2marquee carries for the DS and GBA Pokémon games on one wide screen (fulldex/README.md): the release's
// Java and SDL2's, vendored at one tag by fulldex/update.py, built here as a library; its compiled program and its tables come
// from the same release's APK, which fulldex/stage.py stages in packaging/android-apk/.cache/fulldex. GPL-3.0; Fulldex is
// mamesj/fulldex.
val fulldex = rootProject.layout.projectDirectory.dir("../fulldex")
val staged = rootProject.layout.projectDirectory.dir("../packaging/android-apk/.cache/fulldex")

android {
    // the release's own package, which its native code asks for by name
    namespace = "io.github.mamesj.pokemonds"
    compileSdk = 37

    defaultConfig { minSdk = 28 }

    buildFeatures { buildConfig = false }

    sourceSets {
        getByName("main") {
            manifest.srcFile(fulldex.file("AndroidManifest.xml"))
            java.srcDirs(fulldex.dir("src/main/java"), fulldex.dir("gen/java"), fulldex.dir("embed/java"))
            res.srcDirs(fulldex.dir("embed/res"))
            assets.srcDir(fulldex.dir("gen/assets"))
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
