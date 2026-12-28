package com.thinh.gshockgeo

import java.time.Duration
import java.time.Instant
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin

/**
 * Tide height from a station's 60 harmonic constants. The order of the constants (the Japan Meteorological
 * Agency's list) and the clock their phases refer to are assumptions: Casio documents neither, and the curve
 * has not been compared with the watch yet.
 */
class TideCurve(
    private val mean: Double,
    private val amplitudes: List<Double>,
    private val phases: List<Double>,
    private val phaseHours: Int,
) {
    class Extreme(val at: Instant, val high: Boolean)

    fun height(at: Instant): Double {
        // The phases are lags on the station's own clock, so the arguments are taken at its wall time.
        val hours = Duration.between(J2000, at).toMillis() / 3_600_000.0 + phaseHours
        val sky = Sky(hours)
        return mean + CONSTITUENTS.indices.sumOf { i ->
            val amplitude = amplitudes.getOrElse(i) { 0.0 }
            if (amplitude == 0.0) return@sumOf 0.0
            val (factor, shift) = CONSTITUENTS[i].node(sky)
            factor * amplitude * cosDeg(CONSTITUENTS[i].argument(sky) + shift - phases[i])
        }
    }

    fun extremes(from: Instant, to: Instant): List<Extreme> {
        // One step more on each side, so a turn at the very start or end is seen.
        val times = generateSequence(from.minusSeconds(STEP_SECONDS)) { it.plusSeconds(STEP_SECONDS) }
            .takeWhile { it <= to.plusSeconds(STEP_SECONDS) }
            .toList()
        val turns = times.map(::height).windowed(3).mapIndexedNotNull { i, (before, here, after) ->
            val at = times[i + 1]
            when {
                here > before && here >= after -> Extreme(at, high = true)
                here < before && here <= after -> Extreme(at, high = false)
                else -> null
            }
        }
        return turns.filter { it.at >= from && it.at < to }
    }

    /** Mean longitudes in degrees: moon, sun, moon's perigee, moon's node, sun's perigee; and the hour angle. */
    private class Sky(hours: Double) {
        private val centuries = hours / (24 * 36525)

        // J2000 is a noon, and the hour angle counts from midnight.
        val t = (15 * hours + 180).mod(360.0)
        val s = 218.3164477 + 481267.88123421 * centuries
        val h = 280.46646 + 36000.76983 * centuries
        val p = 83.3532465 + 4069.0137287 * centuries
        val n = 125.04452 - 1934.136261 * centuries
        val p1 = 282.93735 + 1.71946 * centuries
    }

    private data class Node(val factor: Double, val shift: Double) {
        operator fun times(other: Node) = Node(factor * other.factor, shift + other.shift)

        fun pow(n: Double) = Node(factor.pow(n), shift * n)

        fun reversed() = Node(factor, -shift)
    }

    private class Constituent(
        val name: String,
        val t: Int,
        val s: Int,
        val h: Int,
        val p: Int,
        val p1: Int,
        val constant: Int,
        val node: (Sky) -> Node,
    ) {
        fun argument(sky: Sky) = t * sky.t + s * sky.s + h * sky.h + p * sky.p + p1 * sky.p1 + constant
    }

    companion object {
        private const val STEP_SECONDS = 120L
        private val J2000: Instant = Instant.parse("2000-01-01T12:00:00Z")

        private fun sinDeg(d: Double) = sin(d * PI / 180)

        private fun cosDeg(d: Double) = cos(d * PI / 180)

        // The moon's 18.6-year cycle changes each constituent's size and timing.
        private fun series(
            n: Double,
            f0: Double,
            f1: Double,
            f2: Double,
            f3: Double,
            u1: Double,
            u2: Double,
            u3: Double,
        ) = Node(
            f0 + f1 * cosDeg(n) + f2 * cosDeg(2 * n) + f3 * cosDeg(3 * n),
            u1 * sinDeg(n) + u2 * sinDeg(2 * n) + u3 * sinDeg(3 * n),
        )

        private fun none(sky: Sky) = Node(1.0, 0.0)

        private fun mm(sky: Sky) = series(sky.n, 1.0, -0.1300, 0.0013, 0.0, 0.0, 0.0, 0.0)

        private fun mf(sky: Sky) = series(sky.n, 1.0429, 0.4135, -0.0040, 0.0, -23.74, 2.68, -0.38)

        private fun o1(sky: Sky) = series(sky.n, 1.0089, 0.1871, -0.0147, 0.0014, 10.80, -1.34, 0.19)

        private fun k1(sky: Sky) = series(sky.n, 1.0060, 0.1150, -0.0088, 0.0006, -8.86, 0.68, -0.07)

        private fun j1(sky: Sky) = series(sky.n, 1.0129, 0.1676, -0.0170, 0.0016, -12.94, 1.34, -0.19)

        private fun oo1(sky: Sky) = series(sky.n, 1.1027, 0.6504, 0.0317, -0.0014, -36.68, 4.02, -0.57)

        private fun m2(sky: Sky) = series(sky.n, 1.0004, -0.0373, 0.0002, 0.0, -2.14, 0.0, 0.0)

        private fun k2(sky: Sky) = series(sky.n, 1.0241, 0.2863, 0.0083, -0.0015, -17.74, 0.68, -0.04)

        private fun m1(sky: Sky): Node {
            val x = 2 * cosDeg(sky.p) + 0.4 * cosDeg(sky.p - sky.n)
            val y = sinDeg(sky.p) + 0.2 * sinDeg(sky.p - sky.n)
            return Node(hypot(x, y), Math.toDegrees(atan2(y, x)))
        }

        private fun l2(sky: Sky): Node {
            val (p, n) = sky.p to sky.n
            val x = 1 - 0.2505 * cosDeg(2 * p) - 0.1102 * cosDeg(2 * p - n) -
                0.0156 * cosDeg(2 * p - 2 * n) - 0.0370 * cosDeg(n)
            val y = -0.2505 * sinDeg(2 * p) - 0.1102 * sinDeg(2 * p - n) -
                0.0156 * sinDeg(2 * p - 2 * n) - 0.0370 * sinDeg(n)
            return Node(hypot(x, y), Math.toDegrees(atan2(y, x)))
        }

        private val CONSTITUENTS = listOf(
            Constituent("SA", 0, 0, 1, 0, 0, 0, ::none),
            Constituent("SSA", 0, 0, 2, 0, 0, 0, ::none),
            Constituent("MM", 0, 1, 0, -1, 0, 0, ::mm),
            Constituent("MSF", 0, 2, -2, 0, 0, 0) { m2(it).reversed() },
            Constituent("MF", 0, 2, 0, 0, 0, 0, ::mf),
            Constituent("2Q1", 1, -4, 1, 2, 0, 270, ::o1),
            Constituent("SIGMA1", 1, -4, 3, 0, 0, 270, ::o1),
            Constituent("Q1", 1, -3, 1, 1, 0, 270, ::o1),
            Constituent("RHO1", 1, -3, 3, -1, 0, 270, ::o1),
            Constituent("O1", 1, -2, 1, 0, 0, 270, ::o1),
            Constituent("MP1", 1, -2, 3, 0, 0, 90, ::m2),
            Constituent("M1", 1, -1, 1, 0, 0, 90, ::m1),
            Constituent("CHI1", 1, -1, 3, -1, 0, 90, ::j1),
            Constituent("PI1", 1, 0, -2, 0, 1, 270, ::none),
            Constituent("P1", 1, 0, -1, 0, 0, 270, ::none),
            Constituent("S1", 1, 0, 0, 0, 0, 0, ::none),
            Constituent("K1", 1, 0, 1, 0, 0, 90, ::k1),
            Constituent("PSI1", 1, 0, 2, 0, -1, 90, ::none),
            Constituent("PHI1", 1, 0, 3, 0, 0, 90, ::none),
            Constituent("THETA1", 1, 1, -1, 1, 0, 90, ::j1),
            Constituent("J1", 1, 1, 1, -1, 0, 90, ::j1),
            Constituent("SO1", 1, 2, -1, 0, 0, 90) { o1(it).reversed() },
            Constituent("OO1", 1, 2, 1, 0, 0, 90, ::oo1),
            Constituent("OQ2", 2, -5, 2, 1, 0, 180) { o1(it).pow(2.0) },
            Constituent("MNS2", 2, -5, 4, 1, 0, 0) { m2(it).pow(2.0) },
            Constituent("2N2", 2, -4, 2, 2, 0, 0, ::m2),
            Constituent("MU2", 2, -4, 4, 0, 0, 0, ::m2),
            Constituent("N2", 2, -3, 2, 1, 0, 0, ::m2),
            Constituent("NU2", 2, -3, 4, -1, 0, 0, ::m2),
            Constituent("OP2", 2, -2, 0, 0, 0, 180, ::o1),
            Constituent("M2", 2, -2, 2, 0, 0, 0, ::m2),
            Constituent("MKS2", 2, -2, 4, 0, 0, 0) { m2(it) * k2(it) },
            Constituent("LAMBDA2", 2, -1, 0, 1, 0, 180, ::m2),
            Constituent("L2", 2, -1, 2, -1, 0, 180, ::l2),
            Constituent("T2", 2, 0, -1, 0, 1, 0, ::none),
            Constituent("S2", 2, 0, 0, 0, 0, 0, ::none),
            Constituent("R2", 2, 0, 1, 0, -1, 180, ::none),
            Constituent("K2", 2, 0, 2, 0, 0, 0, ::k2),
            Constituent("MSN2", 2, 1, 0, -1, 0, 0) { Node(m2(it).factor.pow(2), 0.0) },
            Constituent("KJ2", 2, 1, 2, -1, 0, 180) { k1(it) * j1(it) },
            Constituent("2SM2", 2, 2, -2, 0, 0, 0) { m2(it).reversed() },
            Constituent("MO3", 3, -4, 3, 0, 0, 270) { m2(it) * o1(it) },
            Constituent("M3", 3, -3, 3, 0, 0, 0) { m2(it).pow(1.5) },
            Constituent("SO3", 3, -2, 1, 0, 0, 270, ::o1),
            Constituent("MK3", 3, -2, 3, 0, 0, 90) { m2(it) * k1(it) },
            Constituent("SK3", 3, 0, 1, 0, 0, 90, ::k1),
            Constituent("MN4", 4, -5, 4, 1, 0, 0) { m2(it).pow(2.0) },
            Constituent("M4", 4, -4, 4, 0, 0, 0) { m2(it).pow(2.0) },
            Constituent("SN4", 4, -3, 2, 1, 0, 0, ::m2),
            Constituent("MS4", 4, -2, 2, 0, 0, 0, ::m2),
            Constituent("MK4", 4, -2, 4, 0, 0, 0) { m2(it) * k2(it) },
            Constituent("S4", 4, 0, 0, 0, 0, 0, ::none),
            Constituent("SK4", 4, 0, 2, 0, 0, 0, ::k2),
            Constituent("2MN6", 6, -7, 6, 1, 0, 0) { m2(it).pow(3.0) },
            Constituent("M6", 6, -6, 6, 0, 0, 0) { m2(it).pow(3.0) },
            Constituent("MSN6", 6, -5, 4, 1, 0, 0) { m2(it).pow(2.0) },
            Constituent("2MS6", 6, -4, 4, 0, 0, 0) { m2(it).pow(2.0) },
            Constituent("2MK6", 6, -4, 6, 0, 0, 0) { m2(it).pow(2.0) * k2(it) },
            Constituent("2SM6", 6, -2, 2, 0, 0, 0, ::m2),
            Constituent("MSK6", 6, -2, 4, 0, 0, 0) { m2(it) * k2(it) },
        )

        val NAMES = CONSTITUENTS.map { it.name }
    }
}
