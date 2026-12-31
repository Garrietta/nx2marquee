package com.nx.android.domain.look

/** Where a box's picture came from: that says whether one of the box's shape passes for its whole front without the system's strip on it. */
enum class BoxSource { SCAN, PICKED, ART }

/** What a picture makes of its box: whether it is the whole printed front, and the colours it gives the sides. */
data class BoxLook(val front: Boolean, val paint: BoxPaint?) {
    companion object {
        /**
         * The look of a picture of [shape] (its width over its height), from a [size] by [size] copy of it.
         */
        fun of(pixels: IntArray, size: Int, shape: Float, media: ShelfMedia, source: BoxSource): BoxLook {
            val printed = media.sheet.printedOn(pixels, size)
            val over = media.box.over(shape)
            // the system's strip on it says that it is the whole front, whatever became of its shape. without one it covers the front
            // as well when it is too wide for the place beside the strip made up here: it would be small there, over its own name
            val whole = BoxFit.near(over) && (printed || BoxFit.of(media.sheet.beside(over)) == BoxFit.ACROSS)
            val front = whole || when (source) {
                BoxSource.SCAN -> media.box.isFront(shape)
                // the player chose it for this box: one of the box's own shape goes on as it is
                BoxSource.PICKED -> media.box.isFront(shape, 0.05f)
                BoxSource.ART -> false
            }
            return BoxLook(front, LookColors.paint(pixels, size, media.sheet, printed))
        }
    }
}

/** The looks as the lines of a small file: the app opens on every box in its own colour, with no picture read. */
object BoxLookText {
    private const val HEAD = "box looks 2"

    fun write(looks: Map<String, BoxLook>): String = buildString {
        appendLine(HEAD)
        for ((key, look) in looks) {
            append(if (look.front) 'F' else 'f')
            look.paint?.let { p ->
                append(' ').append(Integer.toHexString(p.color)).append(' ').append(Integer.toHexString(p.ink))
                for (b in p.bands) append(' ').append(Integer.toHexString(b))
            }
            append('\t').appendLine(key)
        }
    }

    /** Null when the text is of another version (or none of this file's): the looks are worked out again. */
    fun parse(text: String): Map<String, BoxLook>? {
        val lines = text.lineSequence().iterator()
        if (!lines.hasNext() || lines.next() != HEAD) return null
        val out = HashMap<String, BoxLook>()
        for (line in lines) {
            val at = line.indexOf('\t')
            if (at < 1) continue
            val words = line.substring(0, at).split(' ')
            val front = words[0] == "F"
            val colours = words.drop(1).map { it.toLongOrNull(16)?.toInt() ?: return@parse null }
            val paint = if (colours.size >= 3) BoxPaint(colours[0], colours[1], colours.drop(2)) else null
            out[line.substring(at + 1)] = BoxLook(front, paint)
        }
        return out
    }
}
