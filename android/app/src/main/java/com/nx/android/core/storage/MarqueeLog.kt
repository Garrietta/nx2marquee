package com.nx.android.core.storage

import android.content.Context
import android.os.Environment
import android.os.Process
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The app's own notes for the player to send when something went wrong: Marquee/Logs/<file> on the phone's storage
 * (the app's external files when that cannot be written), the last 64 KB of each kept. library.log holds the ROM
 * list's, the art's and RomM's loads, refreshes and writes.
 */
object MarqueeLog {

    fun dir(ctx: Context): File =
        File(Environment.getExternalStorageDirectory(), "Marquee/Logs")
            .takeIf { (it.isDirectory || it.mkdirs()) && it.canWrite() }
            ?: File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "Marquee/Logs").apply { mkdirs() }

    @Synchronized
    fun note(ctx: Context, file: String, line: String) {
        runCatching {
            val log = File(dir(ctx), file)
            if (log.length() > 64 * 1024) log.writeText(log.readText().takeLast(32 * 1024))
            val time = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US).format(Date())
            log.appendText("$time pid ${Process.myPid()} $line\n")
        }
    }
}
