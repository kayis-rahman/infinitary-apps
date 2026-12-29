package com.getinfinitary.app.scene

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** The first mate's body, a liquid orb of three rippling rings, outermost first: the desktop's orb.ts with its numbers. */
object CharacterOrb {
    val radius = listOf(1.28, 1.11, 0.94)
    const val RIPPLE = 0.06
    const val HEAT_RIPPLE = 0.09
    const val SAMPLES = 80

    /** A quarter turn of the body (the salute) must land the ripple back where it started. */
    const val TURNS = 4.0

    data class Ripple(val phaseA: Double, val phaseB: Double, val depth: Double, val turn: Double)

    /** The settled pose a still is drawn in: the machine's first turn, at time zero. */
    val still = Ripple(0.96, 2.7, RIPPLE, 0.0)

    fun radius(ring: Int, t: Double, w: Ripple): Double {
        val u = t - w.turn
        val wave = sin(3 * u + w.phaseA + ring * 2) * 0.6 + sin(5 * u - w.phaseB + ring) * 0.4
        return radius[ring] * (1 + w.depth * wave)
    }

    fun point(ring: Int, t: Double, c: Double, r: Double, w: Ripple): Pair<Double, Double> {
        val at = r * radius(ring, t, w)
        return (c + cos(t) * at) to (c + sin(t) * at)
    }

    fun ring(ring: Int, c: Double, r: Double, w: Ripple): List<Pair<Double, Double>> =
        List(SAMPLES) { point(ring, it.toDouble() / SAMPLES * 2 * PI, c, r, w) }
}
