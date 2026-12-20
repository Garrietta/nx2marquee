package com.nx.android.feature.player

import android.app.Activity
import android.app.ActivityManager
import android.app.AlertDialog
import android.app.ApplicationExitInfo
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Environment
import android.widget.Toast
import com.nx.android.R
import java.io.File
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * What happened when the built-in player's process (":retro") died on its own: a Java exception (the player writes
 * it down itself, [installHandler]) or a core's native crash (only Android knows: its exit record, with the crash's
 * tombstone). Back in the app, [check] turns the newest unseen one into a report the player can copy and send:
 * Marquee/Logs/player-crash.txt, with the player's own log (Marquee/Logs/player.log) at its end.
 */
object PlayerCrashes {

    private const val PREFS = "retro"
    private const val SEEN = "crash.seen"

    /** The folder the player's logs go to (the same Marquee folder as the saves; the app's own when not writable). */
    fun logsDir(ctx: Context): File {
        val shared = File(Environment.getExternalStorageDirectory(), "Marquee/Logs")
        if ((shared.isDirectory || shared.mkdirs()) && shared.canWrite()) return shared
        return File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "Marquee/Logs").apply { mkdirs() }
    }

    /** In the player's process: a Java exception is written down before the process goes. */
    fun installHandler(ctx: Context, what: () -> String) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            runCatching {
                val text = buildString {
                    appendLine("Marquee built-in player: ${what()}")
                    appendLine("Thread: ${thread.name}")
                    appendLine(e.stackTraceToString())
                }
                File(logsDir(ctx), "player-exception.txt").writeText(text)
            }
            previous?.uncaughtException(thread, e)
        }
    }

    /**
     * In the app: the player's newest crash since the last look, as a dialog with the report (copied to the clipboard
     * on request) and the report's file. Nothing before Android 11 (no exit records).
     */
    fun check(activity: Activity) {
        if (Build.VERSION.SDK_INT < 30) return
        val prefs = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val seen = prefs.getLong(SEEN, 0L)
        val records = runCatching {
            activity.getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(activity.packageName, 0, 16)
        }.getOrNull() ?: return
        val player = records.filter { it.processName.endsWith(":retro") }
        if (player.isEmpty()) return
        prefs.edit().putLong(SEEN, player.maxOf { it.timestamp }).apply()
        val crash = player.filter {
            it.timestamp > seen && it.reason in setOf(
                ApplicationExitInfo.REASON_CRASH, ApplicationExitInfo.REASON_CRASH_NATIVE, ApplicationExitInfo.REASON_ANR,
            )
        }.maxByOrNull { it.timestamp } ?: return
        val logs = logsDir(activity)
        val report = report(crash, logs)
        val file = File(logs, "player-crash.txt")
        runCatching { file.writeText(report) }
        val kind = when (crash.reason) {
            ApplicationExitInfo.REASON_CRASH_NATIVE -> "native crash"
            ApplicationExitInfo.REASON_ANR -> "not responding"
            else -> "crash"
        }
        AlertDialog.Builder(activity)
            .setTitle(R.string.player_crash_title)
            .setMessage(activity.getString(R.string.player_crash_body, kind, file.absolutePath))
            .setPositiveButton(R.string.player_crash_copy) { _, _ ->
                val cm = activity.getSystemService(ClipboardManager::class.java)
                // a clipboard holds a lot, but not everything: the report's head is what matters
                cm.setPrimaryClip(ClipData.newPlainText("Marquee player crash", report.take(60_000)))
                Toast.makeText(activity, R.string.player_crash_copied, Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(R.string.player_close, null)
            .show()
    }

    private fun report(e: ApplicationExitInfo, logs: File): String = buildString {
        val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(e.timestamp))
        appendLine("Marquee built-in player crash report")
        appendLine("When: $time")
        appendLine("Reason: ${e.reason} (${reasonName(e.reason)}), status ${e.status}, importance ${e.importance}")
        appendLine("Description: ${e.description}")
        appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        File(logs, "player-session.txt").takeIf { it.isFile }?.let { appendLine("Session: ${it.readText().trim()}") }
        File(logs, "player-exception.txt").takeIf { it.isFile && it.lastModified() >= e.timestamp - 60_000 }?.let {
            appendLine()
            appendLine("== Java exception")
            appendLine(it.readText())
        }
        val trace = runCatching { e.traceInputStream?.use { readTrace(it, e.reason) } }.getOrNull()
        if (!trace.isNullOrBlank()) {
            appendLine()
            appendLine(if (e.reason == ApplicationExitInfo.REASON_CRASH_NATIVE) "== Native crash (tombstone strings)" else "== Trace")
            appendLine(trace)
        }
        File(logs, "player.log").takeIf { it.isFile }?.let { log ->
            appendLine()
            appendLine("== Player log (last lines)")
            log.readLines().takeLast(400).forEach { appendLine(it) }
        }
    }

    /**
     * A native crash's trace is the tombstone in its protobuf form: its readable strings (the signal, the abort
     * message, the frames' libraries and functions) are what a report needs, in order. An ANR's trace is text.
     */
    private fun readTrace(input: InputStream, reason: Int): String {
        val bytes = input.readBytes()
        if (reason != ApplicationExitInfo.REASON_CRASH_NATIVE) return String(bytes).take(40_000)
        val out = StringBuilder()
        val run = StringBuilder()
        var lines = 0
        fun flush() {
            if (run.length >= 5 && lines < 600) { out.appendLine(run); lines++ }
            run.setLength(0)
        }
        for (b in bytes) {
            val c = b.toInt() and 0xFF
            if (c in 0x20..0x7E) run.append(c.toChar()) else flush()
        }
        flush()
        return out.toString()
    }

    private fun reasonName(r: Int): String = when (r) {
        ApplicationExitInfo.REASON_CRASH -> "Java crash"
        ApplicationExitInfo.REASON_CRASH_NATIVE -> "native crash"
        ApplicationExitInfo.REASON_ANR -> "ANR"
        ApplicationExitInfo.REASON_LOW_MEMORY -> "low memory"
        ApplicationExitInfo.REASON_SIGNALED -> "signaled"
        ApplicationExitInfo.REASON_EXIT_SELF -> "exit self"
        else -> "other"
    }
}
