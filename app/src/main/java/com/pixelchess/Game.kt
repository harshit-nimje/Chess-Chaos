package com.pixelchess

import kotlin.math.abs
import kotlin.random.Random

// board: 64 ints, row 0 on top. >0 is the player, <0 the bot. 1..5 = Piece.ordinal+1, 6 = king, +8 = promoted pawn
const val KING = 6
const val BUDGET = 30
const val STAKE = 20
val STARTER = listOf(6, 1, 1, 0, 0)

fun type(v: Int) = abs(v) and 7
fun sideOf(v: Int) = Integer.signum(v)
data class Move(val from: Int, val to: Int)

private val LINES = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)
private val DIAGS = listOf(1 to 1, 1 to -1, -1 to 1, -1 to -1)
private val JUMPS = listOf(1 to 2, 2 to 1, -1 to 2, -2 to 1, 1 to -2, 2 to -1, -1 to -2, -2 to -1)

fun targets(b: IntArray, from: Int, attacks: Boolean = false): List<Int> {
    val side = sideOf(b[from])
    val x = from % 8
    val y = from / 8
    val out = ArrayList<Int>()
    fun walk(dirs: List<Pair<Int, Int>>, slide: Boolean) {
        for ((dx, dy) in dirs) {
            var i = x + dx
            var j = y + dy
            while (i in 0..7 && j in 0..7) {
                val s = j * 8 + i
                if (sideOf(b[s]) != side) out.add(s)
                if (!slide || b[s] != 0) break
                i += dx
                j += dy
            }
        }
    }
    when (type(b[from])) {
        1 -> {
            val j = y - side
            if (j in 0..7) {
                for (i in listOf(x - 1, x + 1)) if (i in 0..7 && (attacks || sideOf(b[j * 8 + i]) == -side)) out.add(j * 8 + i)
                if (!attacks && b[j * 8 + x] == 0) {
                    out.add(j * 8 + x)
                    if (y == (if (side > 0) 6 else 1) && b[(y - 2 * side) * 8 + x] == 0) out.add((y - 2 * side) * 8 + x)
                }
            }
        }
        2 -> walk(JUMPS, false)
        3 -> walk(DIAGS, true)
        4 -> walk(LINES, true)
        5 -> walk(LINES + DIAGS, true)
        KING -> walk(LINES + DIAGS, false)
    }
    return out
}

fun inCheck(b: IntArray, side: Int): Boolean {
    val k = b.indexOf(side * KING)
    return (0..63).any { sideOf(b[it]) == -side && k in targets(b, it, true) }
}

fun play(b: IntArray, m: Move): IntArray {
    val n = b.copyOf()
    var v = n[m.from]
    if (abs(v) == 1 && m.to / 8 == (if (v > 0) 0 else 7)) v *= 13 // queen (5) + promoted flag (8)
    n[m.from] = 0
    n[m.to] = v
    return n
}

fun legal(b: IntArray, side: Int): List<Move> =
    (0..63).filter { sideOf(b[it]) == side }
        .flatMap { f -> targets(b, f).map { Move(f, it) } }
        .filter { !inCheck(play(b, it), side) }

fun deadDraw(b: IntArray): Boolean {
    val rest = b.filter { it != 0 && type(it) != KING }.map { type(it) }
    return rest.isEmpty() || (rest.size == 1 && rest[0] in 2..3)
}

fun zone(side: Int, sq: Int) = if (side > 0) sq / 8 >= 5 else sq / 8 <= 2
fun backRank(side: Int) = if (side > 0) 7 else 0

// no line to the enemy king, judged with the enemy half empty, so nobody can be in check at reveal
fun quiet(b: IntArray, side: Int) =
    !inCheck(IntArray(64) { if (sideOf(b[it]) == side || b[it] == -side * KING) b[it] else 0 }, -side)

fun canStand(b: IntArray, side: Int, sq: Int, t: Int): Boolean {
    if (b[sq] != 0 || !zone(side, sq) || (t == 1 && sq / 8 == backRank(side))) return false
    return quiet(b.copyOf().also { it[sq] = side * t }, side)
}

fun counts(b: IntArray, side: Int) = IntArray(5).also { c ->
    b.filter { sideOf(it) == side && type(it) != KING }.forEach { c[if (abs(it) and 8 != 0) 0 else type(it) - 1]++ }
}

fun points(c: IntArray) = Piece.entries.sumOf { c[it.ordinal] * it.points }

fun autoFill(b: IntArray, side: Int, pool: List<Int>, budget: Int, r: Random = Random): IntArray {
    val n = b.copyOf()
    val bag = Piece.entries.flatMap { p -> List(minOf(pool[p.ordinal], p.cap)) { p } }.shuffled(r)
    for (p in bag) {
        val c = counts(n, side)
        if (c[p.ordinal] >= minOf(pool[p.ordinal], p.cap) || points(c) + p.points > budget) continue
        val sq = (0..63).filter { canStand(n, side, it, p.ordinal + 1) }.randomOrNull(r) ?: continue
        n[sq] = side * (p.ordinal + 1)
    }
    return n
}

private fun score(b: IntArray): Int = (0..63).sumOf { s ->
    val v = b[s]
    val t = type(v)
    if (t == 0 || t == KING) 0 else {
        val centre = 7 - abs(2 * (s % 8) - 7) / 2 - abs(2 * (s / 8) - 7) / 2
        val push = if (t == 1) (if (v > 0) 7 - s / 8 else s / 8) * 8 else 0
        sideOf(v) * (Piece.entries[t - 1].points * 100 + centre * 4 + push)
    }
}

private fun search(b: IntArray, side: Int, depth: Int, alpha: Int, beta: Int): Int {
    if (depth == 0) return side * score(b)
    val moves = legal(b, side).sortedByDescending { type(b[it.to]) }
    if (moves.isEmpty()) return if (inCheck(b, side)) -100000 - depth else 0
    var a = alpha
    for (m in moves) {
        a = maxOf(a, -search(play(b, m), -side, depth - 1, -beta, -a))
        if (a >= beta) break
    }
    return a
}

// shortcut: 3 plies and no quiescence, deepen with iterative search if it spars too softly
fun botMove(b: IntArray): Move? = legal(b, -1).shuffled().maxByOrNull { -search(play(b, it), 1, 2, -999999, 999999) }

// result: 1 win, 0 draw, -1 loss. Free starter pieces absorb losses before any card burns.
fun settle(w: Wallet, result: Int, placed: IntArray, alive: IntArray, foeElo: Int = 1000): Wallet {
    val cards = w.cards.mapIndexed { i, have -> maxOf(0, have - maxOf(0, placed[i] - alive[i] - minOf(placed[i], STARTER[i]))) }
    val expected = 1 / (1 + Math.pow(10.0, (foeElo - w.elo) / 400.0))
    val elo = w.elo + Math.round(32 * ((result + 1) / 2.0 - expected)).toInt()
    return w.copy(coins = w.coins + STAKE * (result + 1), cards = cards, elo = elo)
}
