package com.typhon.peseditor.save

/**
 * Career context read from the `data.inf` file that sits beside `data.bin` in a native-port
 * package. The dashboard writes it when the game saves, so it describes the *actual* loaded
 * career rather than anything guessed from the binary:
 *
 * ```
 * 0x00  128 bytes  package title        "Master League" / "Become a Legend"
 * 0x80  ...        NUL-terminated lines
 *                  Master League:  "<CLUB> / <LEAGUE>", season date, league name
 *                  Become a Legend: "<PLAYER>", "<CLUB> / <LEAGUE>", season date
 * ```
 */
data class CareerMetadata(
    val title: String,
    val lines: List<String>
) {
    /** The club the career is played at, when the package names one. */
    val club: String? by lazy {
        lines.firstOrNull { it.contains('/') }?.substringBefore('/')?.trim()?.ifBlank { null }
    }

    /** The competition the club belongs to. */
    val league: String? by lazy {
        lines.firstOrNull { it.contains('/') }?.substringAfter('/')?.trim()?.ifBlank { null }
    }

    /** The career player (Become a Legend only): the first line with no club separator. */
    val playerName: String? by lazy {
        if (!title.contains("Legend", ignoreCase = true)) return@lazy null
        lines.firstOrNull { !it.contains('/') && !DATE_PATTERN.matches(it) }
    }

    /** Season date as written by the game, e.g. `01/08/2016`. */
    val seasonDate: String? by lazy { lines.firstOrNull { DATE_PATTERN.matches(it) } }

    val hasContent: Boolean get() = title.isNotBlank() || lines.isNotEmpty()

    companion object {
        private val DATE_PATTERN = Regex("""\d{1,2}/\d{1,2}/\d{4}""")

        private const val TITLE_BYTES = 128
        private const val MAX_LINES = 6

        fun parse(inf: ByteArray?): CareerMetadata? {
            if (inf == null || inf.isEmpty()) return null
            val title = cString(inf, 0, TITLE_BYTES)
            // The description region is plain text whose lines are separated by CR/LF *or*
            // NUL depending on how the port wrote the record, so split on both instead of
            // assuming fixed 128-byte slots.
            val region = String(
                inf,
                minOf(TITLE_BYTES, inf.size),
                maxOf(0, inf.size - TITLE_BYTES),
                Charsets.UTF_8
            )
            val lines = region
                .split('\u0000', '\n', '\r')
                .map { it.trim() }
                .filter { it.isNotEmpty() && it.all { ch -> ch.code in 32..126 || ch.code >= 160 } }
                .take(MAX_LINES)
            val meta = CareerMetadata(title, lines)
            return if (meta.hasContent) meta else null
        }

        private fun cString(bytes: ByteArray, offset: Int, max: Int): String {
            if (offset >= bytes.size) return ""
            var end = offset
            val limit = minOf(offset + max, bytes.size)
            while (end < limit && bytes[end] != 0.toByte()) end++
            if (end <= offset) return ""
            return String(bytes, offset, end - offset, Charsets.UTF_8)
                .replace("\r", " ")
                .trim()
        }
    }
}
