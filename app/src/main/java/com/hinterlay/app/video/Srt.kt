package com.hinterlay.app.video

/**
 * SubRip (.srt) subtitles: numbered cues, each "00:00:01,000 --> 00:00:04,000" then one or more lines of text.
 * Lenient on purpose: a missing number, "." instead of ",", extra blank lines, a byte-order mark, Windows line
 * ends, and <i>/<b>/<font> or {\an8} style tags are all fine; a cue it can't read is skipped.
 */
object Srt {
    data class Cue(val startMs: Long, val endMs: Long, val text: String)

    private val TIME = Regex("""(\d{1,2}):(\d{2}):(\d{2})[,.](\d{1,3})\s*-->\s*(\d{1,2}):(\d{2}):(\d{2})[,.](\d{1,3})""")
    private val TAGS = Regex("""<[^>]+>|\{\\[^}]*\}""")

    fun parse(src: String): List<Cue> {
        val lines = src.removePrefix("\uFEFF").replace("\r\n", "\n").replace('\r', '\n').split('\n')
        val out = ArrayList<Cue>()
        var i = 0
        while (i < lines.size) {
            val m = TIME.find(lines[i])
            if (m == null) { i++; continue }
            val g = m.groupValues
            fun ms(h: String, mi: String, s: String, f: String) =
                ((h.toLong() * 60 + mi.toLong()) * 60 + s.toLong()) * 1000 + f.padEnd(3, '0').take(3).toLong()
            val start = ms(g[1], g[2], g[3], g[4]); val end = ms(g[5], g[6], g[7], g[8])
            i++
            val text = StringBuilder()
            while (i < lines.size && lines[i].isNotBlank() && TIME.find(lines[i]) == null) {
                val l = lines[i].replace(TAGS, "").trim()
                if (l.isNotEmpty()) { if (text.isNotEmpty()) text.append(' '); text.append(l) }
                i++
            }
            if (end > start && text.isNotEmpty()) out.add(Cue(start, end, text.toString()))
        }
        return out.sortedBy { it.startMs }
    }
}
