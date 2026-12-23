package com.pixelchess

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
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
fun Battle(w: Wallet, ranked: Boolean, net: Duel?, save: (Wallet) -> Unit, openSettings: () -> Unit, exit: () -> Unit) {
    var board by remember {
        mutableStateOf(IntArray(64).also { if (net == null) it[(0..7).random()] = -KING })
    }
    var playing by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<Int?>(null) }
    var turn by remember { mutableIntStateOf(1) }
    var pick by remember { mutableIntStateOf(0) } // setup: piece type, play: square + 1
    var time by remember { mutableIntStateOf(30) }
    var last by remember { mutableStateOf<Move?>(null) }
    var fallen by remember { mutableIntStateOf(0) } // piece taken by the last move, shown until the attacker lands
    var blow by remember { mutableStateOf<Pair<Int, Int>?>(null) } // square and move number of the latest capture
    val view = androidx.compose.ui.platform.LocalView.current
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
        if (!ranked) return
        if (r == 1) Chests.award()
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
        Sfx.play("lift")
        fallen = board[m.to]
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
            if (result == null && (s.optBoolean("quit") || s.getBoolean("gone"))) {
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
            if (result != null && (sent.size <= moves.size || s.optBoolean("quit") || s.getBoolean("gone"))) {
                if (result == -1) rpc("quit", net)
                synced = true
            }
        }
    }
    LaunchedEffect(quitting) { if (quitting) { delay(3000); quitting = false } }
    BackHandler { if (result == null) quitting = true else if (synced || net == null) exit() }

    fun tap(s: Int) {
        if (result != null || locked) return
        if (playing) {
            if (turn != 1) return
            val from = pick - 1
            if (from >= 0 && Move(from, s) in legal(board, 1)) move(Move(from, s))
            else {
                if (board[s] > 0) Sfx.play("pick") else if (from >= 0 || board[s] < 0) Sfx.play("deny")
                pick = if (board[s] > 0) s + 1 else 0
            }
        } else if (!hasKing) {
            if (s / 8 == 7 && joined) board = board.copyOf().also { it[s] = KING } else Sfx.play("deny")
        } else if (!both) {
            return
        } else if (board[s] > 0 && board[s] != KING) {
            val n = board.copyOf().also { it[s] = 0 }
            if (quiet(n, 1)) board = n else Sfx.play("deny") // lifting a blocker must not open a line
        } else if (pick > 0) {
            val p = Piece.entries[pick - 1]
            val c = counts(board, 1)
            if (c[p.ordinal] < minOf(pool[p.ordinal], p.cap) && points(c) + p.points <= BUDGET && canStand(board, 1, s, pick))
                board = board.copyOf().also { it[s] = pick }
            else Sfx.play("deny")
        }
    }

    val lift by animateDpAsState(if (pick > 0 && playing) 8.dp else 0.dp, spring(.5f, 600f), label = "lift")
    val slide = remember(last) { Animatable(if (last == null) 1f else 0f) }
    val land = remember { Animatable(0f) }
    LaunchedEffect(slide) {
        val m = last ?: return@LaunchedEffect
        val d = maxOf(kotlin.math.abs(m.to % 8 - m.from % 8), kotlin.math.abs(m.to / 8 - m.from / 8))
        slide.animateTo(1f, tween((110 + 55 * d).coerceAtMost(430), easing = LinearEasing))
        if (fallen != 0) blow = m.to to sent.size else Sfx.play("place")
        land.snapTo(1f) // squash on touchdown
        land.animateTo(0f, spring(.35f, 900f))
    }
    // capture: shards fly from the square and the board shakes
    val impact = remember { Animatable(1f) }
    LaunchedEffect(blow) {
        if (blow == null) return@LaunchedEffect
        Sfx.play("hit")
        view.buzz(android.view.HapticFeedbackConstants.LONG_PRESS)
        impact.snapTo(0f)
        impact.animateTo(1f, tween(700, easing = LinearEasing))
    }
    // setup: a thud for each piece put down, a lift for each one taken back
    var pieces by remember { mutableIntStateOf(board.count { it != 0 }) }
    LaunchedEffect(board) {
        val now = board.count { it != 0 }
        if (!playing) {
            if (now > pieces) Sfx.play("place") else if (now < pieces) Sfx.play("lift")
        }
        pieces = now
    }
    val idle = loop(1800)
    val drop = remember { Animatable(0f) }
    // reveal: the enemy army drops in and thuds on its first touch
    LaunchedEffect(playing) {
        if (!playing) return@LaunchedEffect
        Sfx.play("swoosh")
        var down = false
        drop.animateTo(1f, spring(dampingRatio = .45f, stiffness = 120f)) {
            if (!down && value >= 1f) {
                down = true
                Sfx.play("army")
                view.buzz(android.view.HapticFeedbackConstants.LONG_PRESS)
            }
        }
    }
    val hints = if (playing && turn == 1 && pick > 0) legal(board, 1).filter { it.from == pick - 1 }.map { it.to } else emptyList()

    val quake = if (Settings.shake) (kotlin.math.sin(impact.value * 40f) * (1 - impact.value) * 9).dp else 0.dp
    val check = if (playing && inCheck(board, turn)) board.indexOf(turn * KING) else -1
    LaunchedEffect(check) {
        if (check < 0) return@LaunchedEffect
        delay(300) // after the checking piece has landed
        if (result == null) Sfx.play("check")
    }
    LaunchedEffect(time) { if (time in 1..5 && !playing && !locked) Sfx.play("clock", time % 2) }
    // hold the fanfare and banner until the deciding move has landed
    var cheer by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(result) {
        val r = result ?: return@LaunchedEffect
        delay(420)
        Sfx.play(if (r > 0) "victory" else if (r < 0) "defeat" else "draw")
        cheer = r
    }
    val dot by animateFloatAsState(if (hints.isEmpty()) 0f else 1f, spring(.5f, 600f), label = "hint")

    @Composable
    fun PlayerBar(name: String, side: Int, elo: Int) {
        val active = playing && turn == side && result == null
        val edge by animateColorAsState(if (active) Gold else Steel, label = "turn")
        Row(Modifier.fillMaxWidth().pixelBox(edge).padding(5.dp).pixelBox(Color(0xFF14336E), 0f).padding(10.dp),
            Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Stat(CUP, "$name $elo")
            Label(if (playing) "ARMY ${points(counts(board, side))}" else if (side > 0) "${points(counts(board, 1))}/$BUDGET" else "HIDDEN", 18, Gold)
        }
    }

    Column(Modifier.fillMaxSize().offset(x = quake).verticalScroll(rememberScrollState()).padding(8.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
        PlayerBar(if (net == null) "BOT" else "RIVAL", -1, foeElo)
        Box(Modifier.pixelBox(Wood).padding(horizontal = 20.dp, vertical = 8.dp)) {
            Label(
                when {
                    result != null -> "GAME OVER"
                    !joined -> "ROOM ${net?.room} - SHARE IT"
                    playing -> if (check >= 0) "CHECK!" else if (turn == 1) "YOUR MOVE" else "OPPONENT THINKING..."
                    locked || (hasKing && !both) -> "WAITING FOR OPPONENT..."
                    !hasKing -> "PLACE YOUR KING"
                    else -> "SET YOUR ARMY"
                }, 18, if (check >= 0) Enemy else Gold)
        }
        if (!playing && !locked && result == null) {
            val left by animateFloatAsState(time / 30f, tween(1000, easing = LinearEasing), label = "clock")
            Box(Modifier.fillMaxWidth().height(10.dp).background(Color.Black).padding(2.dp)) {
                Box(Modifier.fillMaxWidth(left).fillMaxHeight().background(if (time <= 5) Enemy else Gold))
            }
        }

        BoxWithConstraints(Modifier.fillMaxWidth().pixelBox(Steel).padding(8.dp)) {
            val cell = maxWidth / 8
            Column {
                for (y in 0..7) Row {
                    for (x in 0..7) {
                        val sq = y * 8 + x
                        val light = (x + y) % 2 == 0
                        val base = if (light) Color(0xFFB5E06A) else Color(0xFF8CC24A)
                        val mark = when {
                            check == sq -> Enemy
                            pick == sq + 1 && playing -> Gold
                            last?.from == sq || last?.to == sq -> Gold.copy(alpha = .45f)
                            !playing && !zone(1, sq) -> Navy.copy(alpha = .6f)
                            else -> Color.Transparent
                        }
                        Box(Modifier.size(cell).background(base).background(mark)
                            .clickable(remember { MutableInteractionSource() }, null) { tap(sq) }.drawBehind {
                                if (sq in hints) {
                                    if (board[sq] == 0) drawCircle(Color(0xCC171025), size.width / 7 * dot)
                                    else drawCircle(Enemy, size.width * .45f * dot, style = Stroke(4.dp.toPx()))
                                }
                            })
                    }
                }
            }
            // the taken piece stays put until the attacker reaches it
            val taken = last?.to
            if (taken != null && fallen != 0 && slide.value < 1f)
                Box(Modifier.offset(cell * (taken % 8), cell * (taken / 8)).size(cell), Alignment.Center) {
                    Figure(fallen, cell * .84f, Modifier.offset(y = (-6).dp))
                }
            // pieces drawn above all tiles so the sliding one is never hidden
            for (sq in 0..63) {
                val v = board[sq]
                if (v == 0) continue
                val from = last?.takeIf { it.to == sq }?.from ?: sq
                val t = slide.value
                // chunky motion: the piece jumps whole squares, one hop per square crossed
                val x = kotlin.math.floor(from % 8 + (sq % 8 - from % 8) * t)
                val y = kotlin.math.floor(from / 8 + (sq / 8 - from / 8) * t)
                val steps = kotlin.math.abs(sq % 8 - from % 8) + kotlin.math.abs(sq / 8 - from / 8)
                val hop = if (from == sq || steps == 0) 0f
                    else -kotlin.math.abs(kotlin.math.sin(t * Math.PI.toFloat() * steps)) * .22f
                val squash = if (last?.to == sq) land.value else 0f
                val fall = if (v < 0 && playing) (1 - drop.value) * -4f else 0f
                Box(Modifier.offset(cell * x, cell * (y + hop + fall)).size(cell).drawBehind {
                    drawOval(Color(0x55000000), Offset(size.width * .15f, size.height * .74f), Size(size.width * .7f, size.height * .2f))
                }, Alignment.Center) {
                    Figure(v, cell * .84f, Modifier.graphicsLayer {
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(.5f, 1f)
                        scaleY = 1f + .04f * kotlin.math.sin(idle.value * 6.283f + sq) - .22f * squash
                        scaleX = 1f + .22f * squash
                    }.offset(y = (-6).dp - if (pick == sq + 1 && playing) lift else 0.dp))
                }
            }
            val hit = blow?.first
            if (hit != null && impact.value < 1f) Box(Modifier.offset(cell * (hit % 8), cell * (hit / 8)).size(cell).drawBehind { boom(impact.value) })
        }
        PlayerBar("YOU", 1, w.elo)

        if (!playing && result == null) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
                Piece.entries.forEach { p ->
                    val left = minOf(pool[p.ordinal], p.cap) - counts(board, 1)[p.ordinal]
                    val up by animateDpAsState(if (pick == p.ordinal + 1) (-4).dp else 0.dp, spring(.5f), label = "card")
                    Column(Modifier.weight(1f).offset(y = up).press(sound = "pick") { pick = p.ordinal + 1 }
                        .pixelBox(if (pick == p.ordinal + 1) Gold else RARITY[p.ordinal]).padding(4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Figure(p.ordinal + 1, 32.dp)
                        Label("x$left", 14)
                        Label("${p.points}pt", 10)
                    }
                }
            }
            PixelButton("READY", Gold, Modifier.fillMaxWidth(), hasKing && both && !locked, size = 24, sound = "go") { reveal() }
        }
        result?.let { r ->
            val burnt = placed.indices.sumOf { maxOf(0, placed[it] - counts(board, 1)[it] - STARTER[it]) }
            Panel(if (r > 0) "VICTORY!" else if (r < 0) "DEFEAT" else "DRAW") {
                if (ranked) {
                    Stat(COIN, "COINS BACK ${STAKE * (r + 1)}", Gold)
                    Label("CARDS BURNT $burnt", 14)
                } else Label("PRACTICE: NOTHING LOST OR WON", 14)
                if (scared) Label("THEY FLED! +30 COIN GIFT", 16, Gold)
            }
            PixelButton("CONTINUE", Gold, Modifier.fillMaxWidth(), synced || net == null) { exit() }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (result == null) PixelButton(if (quitting) "TAP AGAIN TO RESIGN" else "RESIGN", if (quitting) Enemy else Steel, size = 18) {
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
            GearButton(openSettings)
        }
    }
    cheer?.let { Banner(it) }
}
