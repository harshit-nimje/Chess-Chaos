package com.pixelchess

import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class EconomyTest {
    @Test fun economy() {
        val w = claim(Wallet(), 100)
        assertEquals(100, w.coins)
        assertEquals(w, claim(w, 100))
        assertEquals(210, claim(w, 101).coins)
        assertNull(spin(Wallet(coins = 49)))
        val r = Random(1)
        val avg = (1..10000).sumOf { spin(w, r)!!.second.sumOf { d -> d.piece.points * d.count } } / 10000.0
        assertEquals(13.8, avg, 0.5)
    }
}
