pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
plugins {
    id("com.android.application") version "9.4.1" apply false
    id("com.android.library") version "9.4.1" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.20" apply false
    id("com.google.devtools.ksp") version "2.3.6" apply false
    id("com.google.dagger.hilt.android") version "2.60.1" apply false
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "nx2android-phone"
include(":app")
// The built-in emulation's runner (NX Redux's fork of LibretroDroid): native, built with the NDK and CMake.
include(":libretrodroid")
// The Peanuts Native engine (peanuts/README.md): its release's Java and resources, its compiled engine from the release APK
include(":peanuts")
// The Pocket Native engine for 3DS games (pocket/README.md): its release's Java, its compiled engine from the release APK
include(":pocket")
// The Fulldex program for the DS and GBA Pokémon games (fulldex/README.md): its release's Java, its compiled program from the release APK
include(":fulldex")
// The Swap2-Native engine for Switch 2 games (swap2/README.md): its release's Java and resources, its compiled engine from the release APK
include(":swap2")
