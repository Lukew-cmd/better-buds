package com.betterbuds.app.core

import java.util.Locale
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** Where the phone was at [at], give or take [accuracy] meters. */
data class Spot(val lat: Double, val lng: Double, val accuracy: Float, val at: Long) {
    val coordinates get() = String.format(Locale.US, "%.5f, %.5f", lat, lng)

    /** Opens in whichever maps app the user picks. */
    val geoUri get() = String.format(Locale.US, "geo:%.6f,%.6f?q=%.6f,%.6f(Earbuds)", lat, lng, lat, lng)

    fun metersTo(o: Spot): Double {
        val dLat = Math.toRadians(o.lat - lat)
        val dLng = Math.toRadians(o.lng - lng)
        val a = sin(dLat / 2).pow(2) + cos(Math.toRadians(lat)) * cos(Math.toRadians(o.lat)) * sin(dLng / 2).pow(2)
        return 2 * 6_371_000 * asin(sqrt(a.coerceIn(0.0, 1.0)))
    }

    private fun directionTo(o: Spot): String {
        val dLng = Math.toRadians(o.lng - lng)
        val y = sin(dLng) * cos(Math.toRadians(o.lat))
        val x = cos(Math.toRadians(lat)) * sin(Math.toRadians(o.lat)) -
            sin(Math.toRadians(lat)) * cos(Math.toRadians(o.lat)) * cos(dLng)
        return WINDS[((Math.toDegrees(atan2(y, x)) + 360) / 45).roundToInt() % 8]
    }

    /** How to get from here to [o], in words. Close means the two readings can't be told apart. */
    fun wayTo(o: Spot): String {
        val m = metersTo(o)
        return if (m <= maxOf(20f, accuracy + o.accuracy)) "Close to where you are now"
        else "${distance(m)} ${directionTo(o)} of you"
    }

    /**
     * The spot to keep once [next] is measured. A vague reading that agrees with a recent sharper
     * one adds nothing, so the sharper one stays, along with its own time.
     */
    fun orBetter(next: Spot): Spot =
        if (next.at - at in 0..RECENT_MS && next.accuracy > accuracy * 2 && metersTo(next) <= next.accuracy) this else next

    fun encode() = "$lat,$lng,$accuracy,$at"

    companion object {
        private const val RECENT_MS = 10 * 60_000L
        private val WINDS = listOf("north", "northeast", "east", "southeast", "south", "southwest", "west", "northwest")

        fun decode(text: String): Spot? {
            val p = text.trim().split(',')
            if (p.size != 4) return null
            return Spot(
                p[0].toDoubleOrNull() ?: return null, p[1].toDoubleOrNull() ?: return null,
                p[2].toFloatOrNull() ?: return null, p[3].toLongOrNull() ?: return null,
            )
        }

        fun distance(m: Double): String = when {
            m < 100 -> "${m.roundToInt().coerceAtLeast(1)} m"
            m < 995 -> "${(m / 10).roundToInt() * 10} m"
            m < 9_950 -> String.format(Locale.getDefault(), "%.1f km", m / 1000)
            else -> "${(m / 1000).roundToInt()} km"
        }
    }
}
