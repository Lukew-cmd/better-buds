package com.betterbuds.app

import com.betterbuds.app.core.Spot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpotTest {
    private val cafe = Spot(51.5, -0.12, 10f, 1_000_000)
    private fun Spot.moved(north: Double = 0.0, east: Double = 0.0) = copy(
        lat = lat + north / 111_195, lng = lng + east / (111_195 * Math.cos(Math.toRadians(lat))),
    )

    @Test fun saysHowFarAndWhichWay() {
        assertEquals("240 m northeast of you", cafe.wayTo(cafe.moved(170.0, 170.0)))
        assertEquals("1.5 km west of you", cafe.wayTo(cafe.moved(east = -1500.0)))
        assertEquals("60 m north of you", cafe.wayTo(cafe.moved(60.0)))
        assertEquals("25 km south of you", cafe.wayTo(cafe.moved(-25_000.0)))
    }

    @Test fun doesNotGiveADirectionItCannotKnow() {
        assertEquals("Close to where you are now", cafe.wayTo(cafe.moved(15.0)))
        assertEquals("Close to where you are now", cafe.wayTo(cafe.moved(900.0).copy(accuracy = 2000f)))
    }

    @Test fun keepsTheSharperReading() {
        val vague = cafe.moved(300.0).copy(accuracy = 1500f, at = cafe.at + 60_000)
        assertEquals(cafe, cafe.orBetter(vague))
        // It really moved, or the sharp reading is old.
        val far = cafe.moved(3000.0).copy(accuracy = 1500f, at = cafe.at + 60_000)
        assertEquals(far, cafe.orBetter(far))
        val later = vague.copy(at = cafe.at + 3_600_000)
        assertEquals(later, cafe.orBetter(later))
    }

    @Test fun survivesSavingAndBadFiles() {
        assertEquals(cafe, Spot.decode(cafe.encode()))
        for (bad in listOf("", "1,2,3", "a,b,c,d")) assertNull(Spot.decode(bad))
    }

    @Test fun mapLinkUsesDotsInEveryLanguage() {
        val before = java.util.Locale.getDefault()
        try {
            java.util.Locale.setDefault(java.util.Locale.GERMANY)
            assertEquals("geo:51.500000,-0.120000?q=51.500000,-0.120000(Earbuds)", cafe.geoUri)
        } finally {
            java.util.Locale.setDefault(before)
        }
    }
}
