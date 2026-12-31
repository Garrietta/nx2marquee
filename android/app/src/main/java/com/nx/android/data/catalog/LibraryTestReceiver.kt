package com.nx.android.data.catalog

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * The ROM library's test entry for the shell (the Android app workflow's smoke job): `--es do scan` scans the
 * phone, `--es do refresh` reads the folders again, `--es do onboarded` marks the first-run setup as done (so a
 * screenshot shows the pages, not the setup), `--es do look` picks a look, `--es do art` gives the games covers from a
 * folder and `--es do icons` pictures for their icons. The manifest guards it with DUMP, which only the shell and the
 * system hold, so no app can send it.
 */
class LibraryTestReceiver : BroadcastReceiver() {

    private fun resultNote(context: Context, what: String) = com.nx.android.core.storage.MarqueeLog.note(context, "library.log", "test: $what")

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Entry {
        fun roms(): RomLibrary
        fun prefs(): com.nx.android.data.PrefsStore
        fun art(): GameArt
        fun icons(): com.nx.android.data.look.IconLooks
        fun recomp(): com.nx.android.data.recomp.RecompBuilds
        fun pocket(): com.nx.android.data.recomp.PocketBuilds
        fun fulldex(): com.nx.android.data.recomp.FulldexPlayer
    }

    override fun onReceive(context: Context, intent: Intent) {
        val entry = EntryPointAccessors.fromApplication(context.applicationContext, Entry::class.java)
        when (intent.getStringExtra("do")) {
            "scan" -> entry.roms().scanPhone()
            // `--es look shelf`: the look, as Settings > Look sets it
            "look" -> entry.prefs().writeLook(com.nx.android.domain.look.AppLook.fromString(intent.getStringExtra("look")))
            // `--es tiles box`: the Switch 2 home's icons upright ("icon": square)
            "tiles" -> entry.prefs().writeTileStyle(intent.getStringExtra("tiles") ?: "icon")
            // `--es page <address>`: the page the art picker shows in place of Google's (none: Google's again)
            "page" -> com.nx.android.feature.switch2.PickerPage.instead = intent.getStringExtra("page")
            "light" -> entry.prefs().writeThemeMode(if (intent.getStringExtra("light") == "night") "black" else "white")
            // `--es dir <folder>`: each game's cover from the folder's "<title>.jpg", and the first few marked as played
            "art" -> {
                val dir = java.io.File(intent.getStringExtra("dir").orEmpty())
                val roms = entry.roms().roms
                for (rom in roms.sortedBy { it.title.hashCode() }.take(9)) {
                    com.nx.android.feature.switch2.RecentPlays.record(context, "rom:${rom.path}")
                }
                CoroutineScope(Dispatchers.Default).launch {
                    for (rom in roms) {
                        val file = java.io.File(dir, "${rom.title}.jpg")
                        if (file.isFile) entry.art().usePosterFrom(rom.artKey, android.net.Uri.fromFile(file))
                    }
                }
            }
            // `--es dir <folder>`: a picture of its own for the icon of each game that has a "<title>.jpg" there, framed by itself
            "icons" -> CoroutineScope(Dispatchers.Default).launch {
                val dir = java.io.File(intent.getStringExtra("dir").orEmpty())
                for (rom in entry.roms().roms) {
                    val file = java.io.File(dir, "${rom.title}.jpg").takeIf { it.isFile } ?: continue
                    val look = entry.icons().worked(file.path, rom.systemId, "") ?: continue
                    entry.art().useIcon(rom.artKey, file, look.frame, "Test")
                }
            }
            // `--es path <file>`: prod.keys, as Settings sets it
            "keys" -> entry.prefs().writeKeys(intent.getStringExtra("path").orEmpty())
            // a build of each kind on the pages, for a screenshot (the engine's own queue takes their place when it next moves)
            "recomp" -> entry.recomp().showSamples()
            // `--es path <file>`: builds a 3DS game; then `n3ds-play` starts it, and `n3ds-again` builds it again
            "n3ds-build" -> intent.getStringExtra("path").orEmpty().let { entry.pocket().build(it, java.io.File(it).nameWithoutExtension) }
            "n3ds-again" -> CoroutineScope(Dispatchers.Main).launch {
                val path = intent.getStringExtra("path").orEmpty()
                entry.pocket().let { pocket -> pocket.builtOf(path, pocket.look(path))?.let(pocket::rebuild) }
            }
            "n3ds-play" -> CoroutineScope(Dispatchers.Main).launch { resultNote(context, "n3ds-play ${entry.pocket().play(intent.getStringExtra("path").orEmpty())}") }
            // `--es path <file> --es system <nds or gba>`: starts a game in Fulldex
            "fulldex-play" -> CoroutineScope(Dispatchers.Main).launch {
                val started = entry.fulldex().play(intent.getStringExtra("path").orEmpty(), intent.getStringExtra("system").orEmpty())
                resultNote(context, "fulldex-play $started")
            }
            "refresh" -> entry.roms().refresh(force = true)
            "onboarded" -> {
                // written at once (commit, not apply): the shell stops the app right after
                val ok = context.getSharedPreferences(com.nx.android.data.PrefsStore.NAME, Context.MODE_PRIVATE).edit()
                    .putBoolean(com.nx.android.data.PrefsStore.OB_COMPLETED, true)
                    .putBoolean(com.nx.android.data.PrefsStore.OSS_NOTICE_SHOWN, true).commit()
                entry.prefs().put(com.nx.android.data.PrefsStore.OB_COMPLETED, true)
                resultCode = if (ok) 1 else 0
                resultData = "onboarded=$ok"
            }
        }
    }
}
