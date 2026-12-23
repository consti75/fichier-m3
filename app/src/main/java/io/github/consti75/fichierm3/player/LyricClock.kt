package io.github.consti75.fichierm3.player

import kotlin.math.abs

/** Wie sich der Songtext mit der Musik bewegt (Auswahl nach dem Vorbild von Morphe). */
enum class LyricMotion { FLOW, SHARP, WORD, KARAOKE }

/**
 * Gleichmäßig laufende Uhr für mitlaufende Songtexte.
 *
 * Der Player meldet seine Stelle auf manchen Handys (HyperOS) nur in Sätzen: rund 0,3 s Stillstand, dann
 * ein Sprung. Diese Uhr läuft mit der Zeit des Bildschirms und gleicht sich nur sanft an die gemeldete
 * Stelle an, und zwar an die Mitte zwischen größtem und kleinstem Abstand der letzten Zeit. Bei
 * regelmäßigen Sätzen bleibt die Mitte gleich, die Uhr wird also gar nicht erst unruhig.
 */
internal class SmoothClock {
    private val times = LongArray(SAMPLES)
    private val gaps = DoubleArray(SAMPLES)
    private var count = 0
    private var next = 0

    /** Seit dem letzten Neustart gelaufen, in ms des Lieds. */
    private var ran = 0.0
    private var offset = 0.0
    private var last = 0L
    private var jumps = -1

    /**
     * Stelle für das Bild mit der Zeit [frame] (ns). [raw]: gemeldete Stelle in ms, [running]: Ton läuft
     * wirklich, [jumps]: zählt bei jedem Sprung im Lied hoch.
     */
    fun tick(frame: Long, raw: Long, running: Boolean, speed: Float, jumps: Int): Double {
        val step = (frame - last) / 1e6
        if (jumps != this.jumps || step !in 0.0..1000.0) return restart(frame, raw, jumps)
        last = frame
        if (!running) {
            // Angehalten: stehen bleiben, nicht noch auf die gemeldete Stelle zurückrutschen
            count = 0
            return if (abs(raw - position) > FAR) restart(frame, raw, jumps) else position
        }
        ran += step * speed
        if (abs(raw - position) > FAR) return restart(frame, raw, jumps)

        times[next] = frame
        gaps[next] = raw - ran
        next = (next + 1) % SAMPLES
        if (count < SAMPLES) count++
        var low = Double.MAX_VALUE
        var high = -Double.MAX_VALUE
        for (i in 0 until count) {
            val n = (next - 1 - i + SAMPLES) % SAMPLES
            if (frame - times[n] > WINDOW) break
            low = minOf(low, gaps[n])
            high = maxOf(high, gaps[n])
        }
        val most = step * speed * MAX_CORRECTION
        offset += (((low + high) / 2 - offset) * step / SETTLE).coerceIn(-most, most)
        return position
    }

    private val position get() = ran + offset

    private fun restart(frame: Long, raw: Long, jumps: Int): Double {
        last = frame
        this.jumps = jumps
        count = 0
        ran = 0.0
        offset = raw.toDouble()
        return offset
    }

    private companion object {
        const val SAMPLES = 256
        const val WINDOW = 1_200_000_000L
        /** Weiter weg ist kein Ruckeln mehr, sondern ein Sprung im Lied. */
        const val FAR = 700.0
        const val SETTLE = 600.0
        /** Höchstens so viel schneller oder langsamer: sieht man nicht. */
        const val MAX_CORRECTION = 0.08
    }
}

/**
 * Weg der hellen Kante durch eine Textzeile: geht zu jeder Zeit [times] durch den Punkt [points] und
 * ändert dazwischen ihr Tempo weich (monotone kubische Kurve), statt an jedem Wort zu rucken.
 */
internal class FlowPath private constructor(private val times: DoubleArray, private val points: DoubleArray, private val slopes: DoubleArray) {
    fun at(time: Double): Double {
        if (time <= times.first()) return points.first()
        if (time >= times.last()) return points.last()
        val i = times.binarySearch(time).let { if (it >= 0) it else -it - 2 }
        val h = times[i + 1] - times[i]
        val t = (time - times[i]) / h
        val u = 1 - t
        return points[i] * (1 + 2 * t) * u * u + slopes[i] * h * t * u * u +
            points[i + 1] * t * t * (3 - 2 * t) - slopes[i + 1] * h * t * t * u
    }

    companion object {
        /** Punkte, die nicht nach vorn gehen (gleiche Zeit, überlappende Wörter), fallen weg. */
        fun of(knots: List<Pair<Double, Double>>): FlowPath? {
            val k = ArrayList<Pair<Double, Double>>()
            for (n in knots) if (k.isEmpty() || (n.first >= k.last().first + 1 && n.second >= k.last().second)) k += n
            // Das Ende muss erreicht werden
            val end = knots.lastOrNull() ?: return null
            if (k.last().second < end.second) k[k.lastIndex] = k.last().first to end.second
            if (k.size < 2) return null
            val t = DoubleArray(k.size) { k[it].first }
            val p = DoubleArray(k.size) { k[it].second }
            val d = DoubleArray(k.size - 1) { (p[it + 1] - p[it]) / (t[it + 1] - t[it]) }
            val m = DoubleArray(k.size) { i ->
                if (i == 0) d.first() else if (i == d.size) d.last()
                else if (d[i - 1] <= 0 || d[i] <= 0) 0.0
                else {
                    val a = t[i] - t[i - 1]
                    val b = t[i + 1] - t[i]
                    3 * (a + b) / ((2 * b + a) / d[i - 1] + (b + 2 * a) / d[i])
                }
            }
            return FlowPath(t, p, m)
        }
    }
}
