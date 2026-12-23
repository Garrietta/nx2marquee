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
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * What happened when the built-in player's process (":retro") died on its own: a Java exception (the player writes
 * it down itself, [installHandler]) or a core's native crash (only Android knows: its exit record, with the crash's
 * tombstone). Back in the app, [check] turns the newest unseen one into a report the player can copy and send:
 * Marquee/Logs/player-crash.txt, with the player's own log (Marquee/Logs/player.log) at its end.
 */
object PlayerCrashes {

    private const val PREFS = "retro"
    // (a new key: the crashes before the log reading below are reported once more, with it)
    private const val SEEN = "crash.seen.2"

    /** The player's notes inside the app's own files, which every process of the app can always write. */
    private fun ownDir(ctx: Context): File = File(ctx.filesDir, "player-logs").apply { mkdirs() }

    /** The step the player's process last reached ([step]): a crash's report says how far the start got. */
    @Volatile var lastStep: String = "process start"
        private set

    /**
     * The player's process reached [name]: noted in the app's own files and in Android's record of the process
     * (its state summary, kept with the exit record: it outlives the process even when no file could be written).
     */
    fun step(ctx: Context, name: String) {
        lastStep = name
        runCatching {
            File(ownDir(ctx), "steps.txt").appendText("${System.currentTimeMillis()} ${android.os.Process.myPid()} $name\n")
        }
        if (Build.VERSION.SDK_INT >= 30) runCatching {
            ctx.getSystemService(ActivityManager::class.java).setProcessStateSummary(name.take(120).toByteArray())
        }
    }

    /** A new player process starts its notes afresh. */
    fun startSteps(ctx: Context) {
        runCatching { File(ownDir(ctx), "steps.txt").writeText("") }
        step(ctx, "process start")
    }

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
            val text = buildString {
                appendLine("Marquee built-in player: ${what()}")
                appendLine("Last step: $lastStep")
                appendLine("Thread: ${thread.name}")
                appendLine(e.stackTraceToString())
            }
            // the app's own files first (always writable), then the shared Logs folder
            runCatching { File(ownDir(ctx), "exception.txt").writeText(text) }
            runCatching { File(logsDir(ctx), "player-exception.txt").writeText(text) }
            if (Build.VERSION.SDK_INT >= 30) runCatching {
                val top = e.stackTrace.firstOrNull()?.let { " @${it.className.substringAfterLast('.')}.${it.methodName}:${it.lineNumber}" } ?: ""
                ctx.getSystemService(ActivityManager::class.java)
                    .setProcessStateSummary("$lastStep | ${e.javaClass.simpleName}: ${e.message}$top".take(127).toByteArray())
            }
            previous?.uncaughtException(thread, e)
        }
    }

    /** What [check] found: the kind of end, the report, and the file it was written to. */
    private class Found(val kind: String, val report: String, val file: File)

    private val looking = java.util.concurrent.atomic.AtomicBoolean(false)

    /**
     * In the app: the player's newest crash since the last look, as a dialog with the report (copied to the clipboard
     * on request) and the report's file. Nothing before Android 11 (no exit records). The app looks each time it comes back
     * from a game: the system is asked, and the report written, away from the screen.
     */
    fun check(activity: ComponentActivity) {
        if (Build.VERSION.SDK_INT < 30 || !looking.compareAndSet(false, true)) return
        activity.lifecycleScope.launch {
            try {
                val found = withContext(Dispatchers.IO) { newest(activity.applicationContext) } ?: return@launch
                if (!activity.isFinishing) show(activity, found)
            } finally {
                looking.set(false)
            }
        }
    }

    @androidx.annotation.RequiresApi(30)
    private fun newest(ctx: Context): Found? {
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val seen = prefs.getLong(SEEN, 0L)
        val records = runCatching {
            ctx.getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(ctx.packageName, 0, 16)
        }.getOrNull() ?: return null
        val player = records.filter { it.processName.endsWith(":retro") && it.timestamp > seen }
        if (player.isEmpty()) return null
        prefs.edit().putLong(SEEN, player.maxOf { it.timestamp }).apply()
        val crash = player.filter {
            it.reason in setOf(
                ApplicationExitInfo.REASON_CRASH, ApplicationExitInfo.REASON_CRASH_NATIVE, ApplicationExitInfo.REASON_ANR,
            )
        }.maxByOrNull { it.timestamp } ?: return null
        val logs = logsDir(ctx)
        val report = report(ctx, crash, logs)
        val file = File(logs, "player-crash.txt")
        runCatching { file.writeText(report) }
        val kind = when (crash.reason) {
            ApplicationExitInfo.REASON_CRASH_NATIVE -> "native crash"
            ApplicationExitInfo.REASON_ANR -> "not responding"
            else -> "crash"
        }
        return Found(kind, report, file)
    }

    private fun show(activity: Activity, found: Found) {
        AlertDialog.Builder(activity)
            .setTitle(R.string.player_crash_title)
            .setMessage(activity.getString(R.string.player_crash_body, found.kind, found.file.absolutePath))
            .setPositiveButton(R.string.player_crash_copy) { _, _ ->
                val cm = activity.getSystemService(ClipboardManager::class.java)
                // a clipboard holds a lot, but not everything: the report's head is what matters
                cm.setPrimaryClip(ClipData.newPlainText("Marquee player crash", found.report.take(60_000)))
                Toast.makeText(activity, R.string.player_crash_copied, Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(R.string.player_close, null)
            .show()
    }

    private fun report(ctx: Context, e: ApplicationExitInfo, logs: File): String = buildString {
        val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(e.timestamp))
        appendLine("Marquee built-in player crash report")
        appendLine("When: $time")
        appendLine("Reason: ${e.reason} (${reasonName(e.reason)}), status ${e.status}, importance ${e.importance}")
        appendLine("Description: ${e.description}")
        appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        @Suppress("DEPRECATION")
        val version = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull()
        appendLine("App: $version, process ${e.processName}, pid ${e.pid}")
        e.processStateSummary?.let { appendLine("Last step (Android's record): ${String(it)}") }
        File(logs, "player-session.txt").takeIf { it.isFile }?.let { appendLine("Session: ${it.readText().trim()}") }
        File(ownDir(ctx), "steps.txt").takeIf { it.isFile }?.let {
            appendLine()
            appendLine("== Steps of the last player process")
            it.readLines().takeLast(40).forEach { l -> appendLine(l) }
        }
        val exception = listOf(File(ownDir(ctx), "exception.txt"), File(logs, "player-exception.txt"))
            .firstOrNull { it.isFile && it.lastModified() >= e.timestamp - 60_000 }
        exception?.let {
            appendLine()
            appendLine("== Java exception")
            appendLine(it.readText())
        }
        // Android's own log: the app reads its own lines, the player's process's included (its FATAL EXCEPTION
        // with the whole stack), as long as the phone still holds them
        val own = logcat("-d", "-b", "main,system,crash", "-v", "threadtime", "--pid=${e.pid}")
        if (own.isNotBlank()) {
            appendLine()
            appendLine("== Android log of the player's process (pid ${e.pid})")
            own.lines().takeLast(300).forEach { appendLine(it) }
        }
        val crashes = logcat("-d", "-b", "crash", "-v", "threadtime")
        if (crashes.isNotBlank()) {
            appendLine()
            appendLine("== Android's crash log (this app)")
            crashes.lines().takeLast(150).forEach { appendLine(it) }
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

    /** The output of logcat over the app's own lines, empty when it cannot run. */
    private fun logcat(vararg args: String): String = runCatching {
        val p = ProcessBuilder(listOf("logcat") + args).redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().use { it.readText() }
        p.waitFor()
        out.take(400_000)
    }.getOrDefault("")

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
