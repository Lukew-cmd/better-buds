package com.betterbuds.app.core

data class Sample(val at: Long, val left: Int?, val right: Int?, val case: Int?, val worn: Boolean)

/** Battery readings from the last week, and a guess at the listening time left. */
object History {
    const val KEEP_MS = 7 * 24 * 3600_000L
    private const val GAP_MS = 20 * 60_000L

    fun append(list: List<Sample>, s: Sample): List<Sample> {
        val last = list.lastOrNull()
        if (last != null && last.copy(at = s.at) == s && s.at - last.at < 5 * 60_000L) return list
        return (list + s).filter { s.at - it.at <= KEEP_MS }
    }

    /**
     * Minutes until the emptier earbud runs out, from the drain measured while they were worn.
     * Null until there is at least 10 minutes and 3% of drain to go on.
     */
    fun minutesLeft(list: List<Sample>): Int? {
        fun low(s: Sample) = listOfNotNull(s.left, s.right).minOrNull()
        val run = mutableListOf<Sample>()
        for (s in list.asReversed()) {
            if (!s.worn || low(s) == null) break
            val next = run.lastOrNull()
            if (next != null && (next.at - s.at > GAP_MS || low(s)!! < low(next)!!)) break
            run += s
        }
        if (run.size < 2) return null
        val minutes = (run.first().at - run.last().at) / 60_000.0
        val used = low(run.last())!! - low(run.first())!!
        if (minutes < 10 || used < 3) return null
        return (low(run.first())!! * minutes / used).toInt()
    }

    fun encode(list: List<Sample>) = list.joinToString("\n") {
        "${it.at},${it.left ?: ""},${it.right ?: ""},${it.case ?: ""},${if (it.worn) 1 else 0}"
    }

    fun decode(text: String): List<Sample> = text.lineSequence().mapNotNull { line ->
        val p = line.split(',')
        val at = p.firstOrNull()?.toLongOrNull()
        if (p.size != 5 || at == null) null
        else Sample(at, p[1].toIntOrNull(), p[2].toIntOrNull(), p[3].toIntOrNull(), p[4] == "1")
    }.toList()
}
