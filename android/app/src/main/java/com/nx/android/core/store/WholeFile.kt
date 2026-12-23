package com.nx.android.core.store

import java.io.File

/**
 * A file that is always read and written whole (a list the app keeps). One writer at a time; a new text goes through a
 * temporary file, and the file it replaces - when this run of the app read or wrote it whole - is kept as [backup]. A file
 * that cannot be read is put aside (".broken") and its backup read in its place.
 */
class WholeFile(private val file: File, private val backup: File? = File(file.path + ".bak")) {
    private val lock = Any()

    /** The file on disk is one this run read or wrote whole: only such a file may become the backup. */
    private var whole = false

    /** What [parse] makes of the file, else of its backup; null when neither can be read ([parse] says so with null or by throwing). */
    fun <T : Any> read(parse: (String) -> T?): T? = synchronized(lock) {
        val own = parsed(file, parse)
        if (own != null) {
            whole = true
            return own
        }
        if (file.isFile) runCatching { file.copyTo(File(file.path + ".broken"), overwrite = true) }
        backup?.let { parsed(it, parse) }
    }

    /** Puts [text] in the file's place; false when it could not. [text] is asked for once the file is this writer's: it is never older than another's. */
    fun write(text: () -> String): Boolean = synchronized(lock) {
        runCatching {
            file.parentFile?.mkdirs()
            val tmp = File(file.path + ".tmp")
            tmp.writeText(text())
            if (backup != null && whole && file.isFile) file.copyTo(backup, overwrite = true)
            if (!tmp.renameTo(file)) {
                file.delete()
                check(tmp.renameTo(file)) { "could not move ${tmp.name} into place" }
            }
            whole = true
        }.isSuccess
    }

    private fun <T : Any> parsed(from: File, parse: (String) -> T?): T? =
        runCatching { if (from.isFile) parse(from.readText()) else null }.getOrNull()
}
