package com.nx.android

import android.app.Application
import com.nx.android.data.AppLocale
import com.nx.android.data.AdbPairing
import com.nx.android.app.AppProcess
import com.nx.android.core.common.Offstage
import com.nx.android.core.common.StartClock
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

/**
 * The app's own wiring: every long-lived object is built here, once, and flows one way from here — the UI
 * takes what it shows, the service takes what it runs. Nothing else builds these.
 */
@HiltAndroidApp
class NxApp : Application() {

    val isMainProcess: Boolean by lazy(LazyThreadSafetyMode.NONE) { AppProcess.isMainProcess(this) }

    @Inject lateinit var locale: AppLocale

    override fun onCreate() {
        // The built-in player's process: its crash notes start before anything else runs in it (PlayerCrashes)
        if (Application.getProcessName()?.endsWith(":retro") == true) {
            com.nx.android.feature.player.PlayerCrashes.startSteps(this)
            com.nx.android.feature.player.PlayerCrashes.installHandler(this) { "the player's process" }
        }
        StartClock.mark("app")
        super.onCreate()
        if (Application.getProcessName()?.endsWith(":retro") == true) com.nx.android.feature.player.PlayerCrashes.step(this, "application ready")
        AppProcess.markStarted()
        // The Peanuts Native engine Marquee carries (peanuts/README.md): its application's start, in every process
        dev.nxnative.android.PeanutsEmbed.install(this)
        // The Swap2-Native engine's (swap2/README.md), in its own processes and in this one
        dev.swap2nat.android.Swap2Embed.install(this, Application.getProcessName())
        if (isMainProcess) {
            AdbPairing.attach(this, locale)
            warmCatalog()
            StartClock.mark("app ready")
        }
    }

    /** Android's word that the app is no longer on screen: its pictures go and its files are written ([Offstage]). */
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_UI_HIDDEN) Offstage.hidden()
    }

    /** The libraries the home shows, built before the first frame: their kept lists are on the way as it draws. */
    @dagger.hilt.EntryPoint
    @dagger.hilt.InstallIn(dagger.hilt.components.SingletonComponent::class)
    interface Catalog {
        fun roms(): com.nx.android.data.catalog.RomLibrary
        fun art(): com.nx.android.data.catalog.GameArt
        fun romm(): com.nx.android.data.catalog.RommLibrary
        fun looks(): com.nx.android.data.look.BoxLooks
        fun games(): com.nx.android.appstate.PlayerGames
    }

    /**
     * On the main thread: the constructors only read settings (each reads its files on its own IO coroutine), and
     * their Compose state has to exist before the first composition starts - made on another thread while it runs,
     * it is newer than the composition's snapshot, and reading it there throws.
     */
    private fun warmCatalog() {
        runCatching {
            val c = dagger.hilt.android.EntryPointAccessors.fromApplication(this, Catalog::class.java)
            c.roms()
            c.art()
            c.romm()
            c.looks()
            c.games().start()
        }
    }
}
