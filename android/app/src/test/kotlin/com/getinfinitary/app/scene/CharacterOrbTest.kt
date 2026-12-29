package com.getinfinitary.app.scene

import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The first mate is a liquid orb on the phones as on the computer: soft rippling rings that settle to listen. */
class CharacterOrbTest {
    private fun radii(ring: Int, w: CharacterOrb.Ripple) = CharacterOrb.ring(ring, 0.0, 100.0, w).map { (x, y) -> hypot(x, y) }

    @Test
    fun settlesToThreeCirclesWhenTheRippleStops() {
        val still = CharacterOrb.Ripple(1.3, 2.1, 0.0, 0.0)
        for ((ring, radius) in listOf(128.0, 111.0, 94.0).withIndex()) {
            for (at in radii(ring, still)) assertEquals(radius, at, 1e-9)
        }
    }

    @Test
    fun ripplesNoFurtherThanItsDepth() {
        val at = radii(0, CharacterOrb.Ripple(1.3, 2.1, 0.1, 0.0))
        assertTrue(at.max() <= 128 * 1.1)
        assertTrue(at.min() >= 128 * 0.9)
        assertTrue(at.max() - at.min() > 5)
    }
}
