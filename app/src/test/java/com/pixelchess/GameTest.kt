package com.pixelchess

import org.junit.Assert.*
import org.junit.Test

class GameTest {
    @Test fun rules() {
        val b = IntArray(64).also { it[60] = KING; it[4] = -KING }
        assertFalse(canStand(b, 1, 44, 4)) // rook would see the king
        assertTrue(canStand(b, 1, 43, 4))
        assertFalse(canStand(b, 1, 57, 1)) // no pawns on back rank
        val p = IntArray(64).also { it[60] = KING; it[7] = -KING; it[8] = 1 }
        assertEquals(13, play(p, Move(8, 0))[0])
        assertEquals(1, counts(play(p, Move(8, 0)), 1)[0])
        val w = Wallet(cards = listOf(2, 0, 0, 1, 0))
        val after = settle(w, -1, intArrayOf(8, 0, 0, 1, 0), IntArray(5))
        assertEquals(listOf(0, 0, 0, 0, 0), after.cards)
        assertTrue(after.elo < w.elo)
    }
}
