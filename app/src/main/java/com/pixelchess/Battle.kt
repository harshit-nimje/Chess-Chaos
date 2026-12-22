package com.pixelchess

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

val KING_ART = listOf("...##...", ".######.", "...##...", "########", "########", ".######.", "..####..", "########")
val Ally = Color(0xFF4FA3FF)
val Enemy = Color(0xFFFF5A5F)

@Composable
fun Battle(w: Wallet, ranked: Boolean, save: (Wallet) -> Unit, exit: () -> Unit) {
    var board by remember {
        mutableStateOf(IntArray(64).also { it[(0..7).random()] = -KING })
    }
    var playing by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<Int?>(null) }
    var turn by remember { mutableIntStateOf(1) }
    var pick by remember { mutableIntStateOf(0) } // setup: piece type, play: square + 1
    var time by remember { mutableIntStateOf(30) }
    var last by remember { mutableStateOf<Move?>(null) }
    var placed by remember { mutableStateOf(IntArray(5)) }
    var quitting by remember { mutableStateOf(false) }
    var quiet50 by remember { mutableIntStateOf(0) }
    val seen = remember { HashMap<String, Int>() }
    val pool = remember { w.cards.mapIndexed { i, c -> c + STARTER[i] } }
    val hasKing = board.indexOf(KING) >= 0

    fun end(r: Int) {
        if (result != null) return
        result = r
        if (ranked) save(settle(w, r, placed, counts(board, 1)))
    }

    fun reveal() {
        placed = counts(board, 1)
        board = autoFill(board, -1, Piece.entries.map { it.cap }, maxOf(12, points(placed)))
        turn = if ((0..1).random() == 0) 1 else -1
        pick = 0
        playing = true
    }

    fun move(m: Move) {
        quiet50 = if (board[m.to] != 0 || type(board[m.from]) == 1) 0 else quiet50 + 1
        board = play(board, m)
        last = m
        pick = 0
        turn = -turn
        val key = board.joinToString() + turn
        seen[key] = (seen[key] ?: 0) + 1
        if (legal(board, turn).isEmpty()) end(if (inCheck(board, turn)) -turn else 0)
        else if (deadDraw(board) || quiet50 >= 100 || seen[key] == 3) end(0)
    }

    LaunchedEffect(Unit) {
        while (time > 0 && !playing) {
            delay(1000)
            time--
        }
        if (!playing && result == null) {
            if (board.indexOf(KING) < 0) board = board.copyOf().also { it[(56..63).random()] = KING }
            // timed out: keep what was placed, top up with free pieces only
            val have = counts(board, 1)
            board = autoFill(board, 1, STARTER.mapIndexed { i, s -> maxOf(s, have[i]) }, BUDGET)
            reveal()
        }
    }
    LaunchedEffect(playing, turn, result) {
        if (playing && turn == -1 && result == null) {
            delay(500)
            val m = withContext(Dispatchers.Default) { botMove(board) }
            if (m != null && result == null) move(m)
        }
    }
    BackHandler { if (result != null) exit() else quitting = true }

    fun tap(s: Int) {
        if (result != null) return
        if (playing) {
            if (turn != 1) return
            val from = pick - 1
            if (from >= 0 && Move(from, s) in legal(board, 1)) move(Move(from, s))
            else pick = if (board[s] > 0) s + 1 else 0
        } else if (!hasKing) {
            if (s / 8 == 7) board = board.copyOf().also { it[s] = KING }
        } else if (board[s] > 0 && board[s] != KING) {
            val n = board.copyOf().also { it[s] = 0 }
            if (quiet(n, 1)) board = n // lifting a blocker must not open a line
        } else if (pick > 0) {
            val p = Piece.entries[pick - 1]
            val c = counts(board, 1)
            if (c[p.ordinal] < minOf(pool[p.ordinal], p.cap) && points(c) + p.points <= BUDGET && canStand(board, 1, s, pick))
                board = board.copyOf().also { it[s] = pick }
        }
    }

    val bob by rememberInfiniteTransition(label = "bob").animateFloat(
        0f, -3f, infiniteRepeatable(tween(600), RepeatMode.Reverse), label = "bob")
    val slide = remember { Animatable(1f) }
    LaunchedEffect(last) {
        slide.snapTo(0f)
        slide.animateTo(1f, tween(260))
    }
    val hints = if (playing && turn == 1 && pick > 0) legal(board, 1).filter { it.from == pick - 1 }.map { it.to } else emptyList()

    Column(Modifier.fillMaxSize().padding(8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
        Label(
            when {
                playing -> if (inCheck(board, turn)) "CHECK!" else if (turn == 1) "YOUR MOVE" else "BOT THINKING..."
                !hasKing -> "PLACE YOUR KING  $time"
                else -> "SET YOUR ARMY  $time   ${points(counts(board, 1))}/$BUDGET"
            }, 18, if (time <= 5 && !playing) Enemy else Gold)

        BoxWithConstraints(Modifier.fillMaxWidth().background(Color(0xFF6B4226)).border(3.dp, Color.Black).padding(6.dp)) {
            val cell = maxWidth / 8
            Column {
                for (y in 0..7) Row {
                    for (x in 0..7) {
                        val s = y * 8 + x
                        val fill = when {
                            pick == s + 1 && playing -> Gold
                            last?.from == s || last?.to == s -> Color(0xFFD8E06A)
                            !playing && !zone(1, s) -> Color(0xFF33415C)
                            (x + y) % 2 == 0 -> Color(0xFF9BD770)
                            else -> Color(0xFF6FB050)
                        }
                        Box(Modifier.size(cell).background(fill).clickable { tap(s) }.drawBehind {
                            if (s in hints) drawCircle(Color(0x99FFFFFF), size.width / 6)
                        })
                    }
                }
            }
            // pieces drawn above all tiles so the sliding one is never hidden
            for (s in 0..63) {
                val v = board[s]
                if (v == 0) continue
                val from = last?.takeIf { it.to == s }?.from ?: s
                val t = slide.value
                val x = from % 8 + (s % 8 - from % 8) * t
                val y = from / 8 + (s / 8 - from / 8) * t
                val hop = if (from == s) 0f else t * (1 - t) * -1.2f
                Box(Modifier.offset(cell * x, cell * (y + hop)).size(cell).drawBehind {
                    drawOval(Color(0x55000000), Offset(size.width * .15f, size.height * .74f), Size(size.width * .7f, size.height * .2f))
                }, Alignment.Center) {
                    Figure(v, cell * .8f, Modifier.offset(y = if (pick == s + 1 && playing) bob.dp - 4.dp else (-3).dp))
                }
            }
        }

        if (!playing && result == null) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
                Piece.entries.forEach { p ->
                    val left = minOf(pool[p.ordinal], p.cap) - counts(board, 1)[p.ordinal]
                    Column(
                        Modifier.weight(1f).background(if (pick == p.ordinal + 1) Gold else Blue)
                            .border(3.dp, Color.Black).clickable { pick = p.ordinal + 1 }.padding(4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Figure(p.ordinal + 1, 32.dp)
                        Label("x$left", 12)
                        Label("${p.points}pt", 10)
                    }
                }
            }
            PixelButton("READY", Green, Modifier.fillMaxWidth(), hasKing) { reveal() }
        }
        result?.let { r ->
            val burnt = placed.indices.sumOf { maxOf(0, placed[it] - counts(board, 1)[it] - STARTER[it]) }
            Label(if (r > 0) "VICTORY!" else if (r < 0) "DEFEAT" else "DRAW", 32, if (r < 0) Enemy else Gold)
            if (ranked) Label("COINS BACK ${STAKE * (r + 1)}   CARDS BURNT $burnt", 14)
            else Label("PRACTICE: NOTHING LOST OR WON", 14)
            PixelButton("CONTINUE", Gold, Modifier.fillMaxWidth()) { exit() }
        }
        if (result == null) PixelButton(if (quitting) "TAP AGAIN TO RESIGN" else "RESIGN", Enemy, Modifier.fillMaxWidth()) {
            if (quitting) {
                if (!playing) placed = IntArray(5)
                end(-1)
            } else quitting = true
        }
    }
}
