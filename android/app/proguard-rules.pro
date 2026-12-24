# R8 for the release build: what nothing uses goes (the icon library alone is thousands of classes) and what is left runs
# faster. Names stay as they are: a crash log reads as the source does, and nothing found by its name is lost.
-dontobfuscate
-keepattributes SourceFile,LineNumberTable,*Annotation*,Signature,InnerClasses,EnclosingMethod

# Called from native code, by name: the game page and its host (nxnative/dm/android), the file helper the host loads, the
# built-in player and its runner (android/libretrodroid), the engines Marquee carries: Switch (peanuts), 3DS (pocket), DS and GBA
# (fulldex, with SDL's Java side), Switch 2 (swap2).
# .github/scripts/native_names.py looks for every such name in the finished build.
-keep class com.nx.android.game.** { *; }
-keep class com.nx.android.feature.player.** { *; }
-keep class org.nx2a.** { *; }
-keep class com.swordfish.libretrodroid.** { *; }
-keep class dev.nxnative.** { *; }
-keep class dev.peanuts.** { *; }
-keep class io.github.pocketnative.** { *; }
-keep class io.github.mamesj.pokemonds.** { *; }
-keep class dev.swap2nat.** { *; }
-keep class org.libsdl.** { *; }
-keepclasseswithmembers,includedescriptorclasses class * { native <methods>; }

# The test entries the shell reaches by their class names
-keep class com.nx.android.data.catalog.LibraryTestReceiver { *; }

# Desktop classes the libraries name and never reach on a phone
-dontwarn java.lang.management.**
-dontwarn javax.naming.**
-dontwarn org.slf4j.**
-dontwarn org.osgi.**
-dontwarn org.graalvm.**
-dontwarn org.openjsse.**
-dontwarn org.bouncycastle.**
-dontwarn org.conscrypt.**
-dontwarn com.android.org.conscrypt.**
-dontwarn org.apache.harmony.xnet.provider.jsse.**
