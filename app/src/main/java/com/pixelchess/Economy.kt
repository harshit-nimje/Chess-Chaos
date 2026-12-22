package com.pixelchess

import kotlin.random.Random

const val SPIN_COST = 50

enum class Piece(val points: Int, val cap: Int, val art: List<String>) {
    PAWN(1, 10, listOf("........", "...##...", "..####..", "...##...", "...##...", "..####..", ".######.", "........")),
    KNIGHT(3, 3, listOf("...#....", "..####..", ".##.###.", ".######.", "....###.", "...###..", "..#####.", ".######.")),
    BISHOP(3, 3, listOf("...##...", "..##.#..", "..#.##..", "..####..", "...##...", "..####..", "...##...", ".######.")),
    ROOK(5, 3, listOf("........", ".#.##.#.", ".######.", "..####..", "..####..", "..####..", ".######.", "########")),
    QUEEN(9, 2, listOf("#..##..#", "#..##..#", "##.##.##", "########", ".######.", "..####..", ".######.", "########")),
}

data class Wallet(val coins: Int = 0, val lastDay: Long = 0, val streak: Int = 0, val cards: List<Int> = List(5) { 0 },
    val elo: Int = 1000, val stakeDay: Long = 0, val stakes: Int = 0, val scares: Int = 0)

data class Drop(val piece: Piece, val count: Int)

// shortcut: trusts the phone clock and local storage, move both server-side before online play
fun claim(w: Wallet, today: Long): Wallet {
    if (today <= w.lastDay) return w
    val streak = if (today == w.lastDay + 1) w.streak + 1 else 1
    return w.copy(coins = w.coins + 100 + 10 * minOf(streak - 1, 5), lastDay = today, streak = streak)
}

private fun qty(r: Random) = r.nextInt(10).let { if (it < 6) 1 else if (it < 9) 2 else 3 }

fun spin(w: Wallet, r: Random = Random): Pair<Wallet, List<Drop>>? {
    if (w.coins < SPIN_COST) return null
    val drops = listOf(
        Drop(Piece.PAWN, qty(r)),
        Drop(if (r.nextBoolean()) Piece.KNIGHT else Piece.BISHOP, qty(r)),
        if (r.nextInt(10) < 8) Drop(Piece.ROOK, qty(r)) else Drop(Piece.QUEEN, 1),
    )
    val cards = w.cards.toMutableList()
    drops.forEach { cards[it.piece.ordinal] += it.count }
    return w.copy(coins = w.coins - SPIN_COST, cards = cards) to drops
}
