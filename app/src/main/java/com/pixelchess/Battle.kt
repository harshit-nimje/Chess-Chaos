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
fun Battle(w: Wallet, ranked: Boolean, net: Duel?, save: (Wallet) -> Unit, exit: () -> Unit) {
    var board by remember {
        mutableStateOf(IntArray(64).also { if (net == null) it[(0..7).random()] = -KING })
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

    var locked by remember { mutableStateOf(false) }
    var foeElo by remember { mutableIntStateOf(1000) }
    var joined by remember { mutableStateOf(net == null) }
    var both by remember { mutableStateOf(net == null) } // both kings down, setup clock may run
    var sent by remember { mutableStateOf<List<Int>>(emptyList()) } // all moves, in my own frame
    var scared by remember { mutableStateOf(false) }

    var synced by remember { mutableStateOf(net == null) } // false until my last move reached the server

    fun end(r: Int) {
        if (result != null) return
        result = r
        beep(if (r > 0) android.media.ToneGenerator.TONE_PROP_ACK else android.media.ToneGenerator.TONE_PROP_NACK, 300)
        if (!ranked) return
        val next = settle(w, r, placed, counts(board, 1), foeElo)
        save(if (scared) next.copy(scares = next.scares + 1, coins = next.coins + 30) else next)
    }

    fun begin(first: Int) {
        turn = first
        pick = 0
        playing = true
    }

    fun reveal() {
        placed = counts(board, 1)
        if (net != null) { locked = true; return }
        board = autoFill(board, -1, Piece.entries.map { it.cap }, maxOf(12, points(placed)))
        begin(if ((0..1).random() == 0) 1 else -1)
    }

    fun move(m: Move) {
        sent = sent + (m.from * 64 + m.to)
        beep()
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
        while (time > 0 && !playing && !locked) {
            delay(1000)
            if (both) time--
        }
        if (!playing && !locked && result == null) {
            if (board.indexOf(KING) < 0) board = board.copyOf().also { it[(56..63).random()] = KING }
            // timed out: keep what was placed, top up with free pieces only
            val have = counts(board, 1)
            board = autoFill(board, 1, STARTER.mapIndexed { i, s -> maxOf(s, have[i]) }, BUDGET)
            reveal()
        }
    }
    LaunchedEffect(playing, turn, result) {
        if (net == null && playing && turn == -1 && result == null) {
            delay(500)
            val m = withContext(Dispatchers.Default) { botMove(board) }
            if (m != null && result == null) move(m)
        }
    }
    // one poll loop does every send and receive, so a dropped request is simply retried
    LaunchedEffect(Unit) {
        if (net == null) return@LaunchedEffect
        while (!synced) {
            delay(1000)
            val s = rpc("state", net) ?: continue
            if (!s.has("joined")) continue
            joined = s.getBoolean("joined")
            foeElo = s.optInt("elo", 1000)
            val mine = board.indexOf(KING)
            val moves = s.getJSONArray("moves").ints()
            if (result == null && (s.getBoolean("quit") || s.getBoolean("gone"))) {
                if (playing) { scared = true; end(1) }
                else { save(w.copy(coins = w.coins + STAKE)); exit() } // left before reveal: refund
            } else if (!playing) {
                if (mine >= 0 && s.isNull("myKing")) rpc("king", net, arg = listOf(mine))
                if (!s.isNull("foeKing") && !both) {
                    board = board.copyOf().also { it[63 - s.getInt("foeKing")] = -KING }
                    both = true
                }
                if (locked && !s.getBoolean("myArmy")) rpc("army", net, arg = board.map { if (it > 0) it else 0 })
                if (locked && !s.isNull("foeArmy")) {
                    val foe = s.getJSONArray("foeArmy").ints()
                    val n = board.copyOf()
                    foe.forEachIndexed { i, v -> if (v in 1..5 && zone(-1, 63 - i)) n[63 - i] = -v }
                    board = n
                    val c = counts(n, -1)
                    if (points(c) > BUDGET || Piece.entries.any { c[it.ordinal] > it.cap }) end(0) // tampered army
                    else begin(if ((net.room.toInt() % 2 == 0) == net.host) 1 else -1)
                }
            } else {
                val flip = if (turn == -1) moves.getOrNull(sent.size) else null
                if (flip != null) {
                    val m = Move(63 - flip / 64, 63 - flip % 64)
                    if (m in legal(board, -1)) move(m) else end(0)
                }
                // host frame and guest frame differ by a 180 turn, so each side sends its own and the reader flips
                if (sent.size > moves.size) rpc("move", net, arg = listOf(moves.size, sent[moves.size]))
            }
            if (result != null && (sent.size <= moves.size || s.getBoolean("quit") || s.getBoolean("gone"))) {
                if (result == -1) rpc("quit", net)
                synced = true
            }
        }
    }
    BackHandler { if (result == null) quitting = true else if (synced || net == null) exit() }

    fun tap(s: Int) {
        if (result != null || locked) return
        if (playing) {
            if (turn != 1) return
            val from = pick - 1
            if (from >= 0 && Move(from, s) in legal(board, 1)) move(Move(from, s))
            else pick = if (board[s] > 0) s + 1 else 0
        } else if (!hasKing) {
            if (s / 8 == 7 && joined) board = board.copyOf().also { it[s] = KING }
        } else if (!both) {
            return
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
    // capture: shards fly from the square and the board shakes. reveal: enemy army drops in
    val impact = remember { Animatable(1f) }
    var pieces by remember { mutableIntStateOf(0) }
    LaunchedEffect(board) {
        val now = board.count { it != 0 }
        val captured = playing && now < pieces
        pieces = now
        if (captured) {
            beep(android.media.ToneGenerator.TONE_PROP_BEEP2, 120)
            impact.snapTo(0f)
            impact.animateTo(1f, tween(450))
        }
    }
    val drop = remember { Animatable(0f) }
    LaunchedEffect(playing) { if (playing) drop.animateTo(1f, spring(dampingRatio = .45f, stiffness = 120f)) }
    val hints = if (playing && turn == 1 && pick > 0) legal(board, 1).filter { it.from == pick - 1 }.map { it.to } else emptyList()

    val quake = (kotlin.math.sin(impact.value * 40f) * (1 - impact.value) * 8).dp
    Column(Modifier.fillMaxSize().offset(x = quake).padding(8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
        Label(
            when {
                !joined -> "ROOM ${net?.room} - SHARE IT"
                playing -> if (inCheck(board, turn)) "CHECK!" else if (turn == 1) "YOUR MOVE" else "OPPONENT THINKING..."
                locked || (hasKing && !both) -> "WAITING FOR OPPONENT..."
                !hasKing -> "PLACE YOUR KING  $time"
                else -> "SET YOUR ARMY  $time   ${points(counts(board, 1))}/$BUDGET"
            }, 18, if (time <= 5 && !playing) Enemy else Gold)

        BoxWithConstraints(Modifier.fillMaxWidth().background(Color(0xFF3B2A68)).border(3.dp, Color.Black).padding(6.dp)) {
            val cell = maxWidth / 8
            Column {
                for (y in 0..7) Row {
                    for (x in 0..7) {
                        val s = y * 8 + x
                        val fill = when {
                            pick == s + 1 && playing -> Gold
                            last?.from == s || last?.to == s -> Color(0xFFD8E06A)
                            !playing && !zone(1, s) -> Color(0xFF33415C)
                            (x + y) % 2 == 0 -> Color(0xFFE9D9B6)
                            else -> Color(0xFF8A6FB0)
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
                val fall = if (v < 0 && playing) (1 - drop.value) * -4f else 0f
                Box(Modifier.offset(cell * x, cell * (y + hop + fall)).size(cell).drawBehind {
                    drawOval(Color(0x55000000), Offset(size.width * .15f, size.height * .74f), Size(size.width * .7f, size.height * .2f))
                }, Alignment.Center) {
                    Figure(v, cell * .84f, Modifier.offset(y = if (pick == s + 1 && playing) bob.dp - 8.dp else (-6).dp))
                }
            }
            val hit = last?.to
            if (hit != null && impact.value < 1f) Box(Modifier.offset(cell * (hit % 8), cell * (hit / 8)).size(cell).drawBehind {
                val v = impact.value
                for (i in 0..11) {
                    val a = i * .5236f
                    val d = size.width * (.2f + v * (if (i % 2 == 0) 1.1f else .7f))
                    drawRect(if (i % 3 == 0) Color.White else Gold, Offset(center.x + kotlin.math.cos(a) * d, center.y + kotlin.math.sin(a) * d),
                        Size(14f * (1 - v), 14f * (1 - v)))
                }
            })
        }

        if (!playing && result == null) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
                Piece.entries.forEach { p ->
                    val left = minOf(pool[p.ordinal], p.cap) - counts(board, 1)[p.ordinal]
                    Column(
                        Modifier.weight(1f).pixelBox(if (pick == p.ordinal + 1) Gold else Blue).clickable { pick = p.ordinal + 1 }.padding(4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Figure(p.ordinal + 1, 32.dp)
                        Label("x$left", 12)
                        Label("${p.points}pt", 10)
                    }
                }
            }
            PixelButton("READY", Green, Modifier.fillMaxWidth(), hasKing && both && !locked) { reveal() }
        }
        result?.let { r ->
            val burnt = placed.indices.sumOf { maxOf(0, placed[it] - counts(board, 1)[it] - STARTER[it]) }
            Label(if (r > 0) "VICTORY!" else if (r < 0) "DEFEAT" else "DRAW", 32, if (r < 0) Enemy else Gold)
            if (ranked) Label("COINS BACK ${STAKE * (r + 1)}   CARDS BURNT $burnt", 14)
            else Label("PRACTICE: NOTHING LOST OR WON", 14)
            if (scared) Label("THEY FLED! +30 COIN GIFT", 16, Gold)
            PixelButton("CONTINUE", Gold, Modifier.fillMaxWidth(), synced || net == null) { exit() }
        }
        if (result == null) PixelButton(if (quitting) "TAP AGAIN TO RESIGN" else "RESIGN", Enemy, Modifier.fillMaxWidth()) {
            if (quitting) {
                if (net != null && !playing) { // nothing revealed yet: refund and leave
                    save(w.copy(coins = w.coins + STAKE))
                    exit()
                    return@PixelButton
                }
                if (!playing) placed = IntArray(5)
                end(-1)
            } else quitting = true
        }
    }
}
