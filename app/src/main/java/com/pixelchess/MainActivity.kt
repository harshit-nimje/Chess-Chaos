package com.pixelchess

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.*
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.draw.drawBehind
import androidx.compose.animation.core.tween
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import kotlinx.coroutines.delay
import java.time.LocalDate
import kotlinx.coroutines.launch

val Navy = Color(0xFF171025)
val Blue = Color(0xFF3B2A68)
val Gold = Color(0xFFFFC93C)
val Green = Color(0xFF2F9E6E)
val Grey = Color(0xFF6B7280)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val prefs = getSharedPreferences("wallet", MODE_PRIVATE)
        val s = prefs.getString("w", null)?.split(",")?.map { it.toLong() }
        val start = if (s == null) Wallet() else
            Wallet(s[0].toInt(), s[1], s[2].toInt(), s.subList(3, 8).map { it.toInt() },
                s.getOrNull(8)?.toInt() ?: 1000, s.getOrNull(9) ?: 0, s.getOrNull(10)?.toInt() ?: 0, s.getOrNull(11)?.toInt() ?: 0)
        setContent {
            var wallet by remember { mutableStateOf(start) }
            App(wallet) { w ->
                wallet = w
                prefs.edit().putString("w", (listOf(w.coins, w.lastDay, w.streak) + w.cards + listOf(w.elo, w.stakeDay, w.stakes, w.scares)).joinToString(",")).apply()
            }
        }
    }
}

val Display = FontFamily(Font(R.font.jersey))
val Body = FontFamily(Font(R.font.pixelify))

@Composable
fun Label(text: String, size: Int = 16, color: Color = Color.White) {
    val big = size >= 18
    Text(text, color = color, fontFamily = if (big) Display else Body, textAlign = TextAlign.Center,
        fontSize = (if (big) size * 1.35f else size.toFloat()).sp, lineHeight = (size * 1.45f).sp,
        style = TextStyle(shadow = Shadow(Color.Black, Offset(0f, 5f), 0f)))
}

// notched pixel bevel: dark rim with cut corners, lit top edge, shaded bottom lip
fun Modifier.pixelBox(face: Color, lip: Float = 6f) = drawBehind {
    val u = 3.dp.toPx()
    val w = size.width
    val h = size.height
    fun r(c: Color, x: Float, y: Float, rw: Float, rh: Float) = drawRect(c, Offset(x, y), Size(rw, rh))
    r(Color.Black, u, 0f, w - 2 * u, h)
    r(Color.Black, 0f, u, w, h - 2 * u)
    r(face, u, u, w - 2 * u, h - 2 * u)
    r(Color.White.copy(alpha = .3f), 2 * u, u, w - 4 * u, u)
    r(Color.Black.copy(alpha = .35f), u, h - u - lip.dp.toPx(), w - 2 * u, lip.dp.toPx())
}

// sheet rows: type 0..5 for blue, then red, then gold. 4 idle frames of 32x40 each
@Composable
fun PieceImage(type: Int, palette: Int, width: Dp, modifier: Modifier = Modifier) {
    val sheet = ImageBitmap.imageResource(R.drawable.pieces)
    val t by loop(1100)
    Canvas(modifier.size(width, width * 1.25f)) {
        drawImage(sheet, IntOffset((t * 4).toInt().coerceIn(0, 3) * 32, (palette * 6 + type - 1) * 40), IntSize(32, 40),
            dstSize = IntSize(size.width.toInt(), size.height.toInt()), filterQuality = FilterQuality.None)
    }
}

@Composable
fun Sprite(piece: Piece, size: Dp, color: Color = Color.White) =
    PieceImage(piece.ordinal + 1, if (color == Gold) 2 else 0, size)

@Composable
fun Figure(v: Int, size: Dp, modifier: Modifier = Modifier) = PieceImage(type(v), if (v > 0) 0 else 1, size, modifier)

@Composable
fun PixelButton(text: String, color: Color, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val down by source.collectIsPressedAsState()
    Box(
        modifier.offset(y = if (down) 4.dp else 0.dp).pixelBox(if (enabled) color else Grey, if (down) 2f else 7f)
            .clickable(source, null, enabled = enabled) { beep(); onClick() }.padding(14.dp),
        contentAlignment = Alignment.Center,
    ) { Label(text, 19, if (color == Gold && enabled) Navy else Color.White) }
}

@Composable
fun App(w: Wallet, save: (Wallet) -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    var match by remember { mutableStateOf<Boolean?>(null) } // null = menu, true = ranked
    var duel by remember { mutableStateOf<Duel?>(null) }
    val ranked = match
    if (ranked != null) {
        Box(Modifier.fillMaxSize().background(Navy).safeDrawingPadding()) { Battle(w, ranked, duel, save) { match = null; duel = null } }
        return
    }
    Box(Modifier.fillMaxSize().background(Navy)) {
        Image(ImageBitmap.imageResource(R.drawable.backdrop), null, Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop, filterQuality = FilterQuality.None)
        PixelSky()
    }
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Label("STREAK ${w.streak}")
            Label("ELO ${w.elo}")
            Label("${w.coins} COINS", color = Gold)
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            Crossfade(tab, animationSpec = tween(220), label = "tab") {
                if (it == 0) Home(w, save) { ranked, d -> duel = d; match = ranked } else Slots(w, save)
            }
        }
        Row(Modifier.fillMaxWidth()) {
            listOf("BATTLE", "SLOTS").forEachIndexed { i, name ->
                PixelButton(name, if (tab == i) Blue else Navy, Modifier.weight(1f)) { tab = i }
            }
        }
    }
}

@Composable
fun Home(w: Wallet, save: (Wallet) -> Unit, battle: (Boolean, Duel?) -> Unit) {
    val today = LocalDate.now().toEpochDay()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        var taps by remember { mutableIntStateOf(0) }
        val t by loop(1600)
        Box(Modifier.pulse().clickable { taps++; beep() }) { Label("PIXEL CHESS", 32, Gold) }
        if (taps >= 5) { // dev mode: tap the title 5 times
            PixelButton("DEV: RESET ALL DATA", Enemy, Modifier.fillMaxWidth()) { save(Wallet()); taps = 0 }
            PixelButton("DEV: +500 COINS", Blue, Modifier.fillMaxWidth()) { save(w.copy(coins = w.coins + 500)) }
        }
        Column(
            Modifier.fillMaxWidth().pixelBox(Blue.copy(alpha = .85f)).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.offset(y = (kotlin.math.sin(t * 6.283f) * 10).dp)) { Sprite(Piece.QUEEN, 140.dp, Gold) }
            Label("ARENA 1")
            if (w.scares > 0) Label("SCARED OFF x${w.scares}", 14, Gold)
        }
        val used = if (w.stakeDay == today) w.stakes else 0
        val ranked = used < 3 && w.coins >= STAKE // caps how many coins the bot can be farmed for
        PixelButton(if (ranked) "BATTLE - $STAKE COINS (${3 - used} LEFT)" else "PRACTICE (FREE)", Gold, Modifier.fillMaxWidth().pulse()) {
            if (ranked) save(w.copy(coins = w.coins - STAKE, stakeDay = today, stakes = used + 1))
            battle(ranked, null)
        }
        DuelMenu(w, save, battle)
        val ready = today > w.lastDay
        PixelButton(if (ready) "OPEN DAILY CHEST" else "CHEST: BACK TOMORROW", Green, Modifier.fillMaxWidth().pulse(ready), ready) {
            beep(android.media.ToneGenerator.TONE_PROP_ACK, 150)
            save(claim(w, today))
        }
        Label("YOUR DECK")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            Piece.entries.forEach {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Sprite(it, 40.dp)
                    Label("x${w.cards[it.ordinal]}")
                }
            }
        }
    }
}

@Composable
fun DuelMenu(w: Wallet, save: (Wallet) -> Unit, battle: (Boolean, Duel?) -> Unit) {
    var code by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("DUEL A FRIEND - 20 COINS") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun go(act: String) {
        if (SERVER.isEmpty()) { note = "SERVER NOT SET UP (Net.kt)"; return }
        if (w.coins < STAKE) { note = "NEED $STAKE COINS"; return }
        busy = true
        scope.launch {
            val r = rpc(act, room = code, arg = listOf(w.elo))
            busy = false
            if (r == null || r.has("error")) note = r?.optString("error") ?: "NO CONNECTION"
            else {
                save(w.copy(coins = w.coins - STAKE))
                battle(true, Duel(r.getString("room"), r.getString("key"), act == "create"))
            }
        }
    }
    Label(note, 14)
    PixelButton("CREATE ROOM", Ally, Modifier.fillMaxWidth(), !busy) { go("create") }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        BasicTextField(code, { code = it.filter(Char::isDigit).take(6) },
            Modifier.weight(1f).background(Color.White).border(3.dp, Color.Black).padding(14.dp),
            singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
        PixelButton("JOIN", Enemy, enabled = !busy && code.length == 6) { go("join") }
    }
}

@Composable
fun Slots(w: Wallet, save: (Wallet) -> Unit) {
    var drops by remember { mutableStateOf<List<Drop>>(emptyList()) }
    var stopped by remember { mutableIntStateOf(3) }
    var shot by remember { mutableIntStateOf(0) }
    val spinning by loop(360)
    val lights by loop(600)
    val shake = remember { Animatable(0f) }
    LaunchedEffect(drops) {
        if (drops.isEmpty()) return@LaunchedEffect
        for (i in 1..3) {
            // the last reel hangs longer
            repeat(if (i == 3) 16 else 9) { delay(80); beep(ms = 15) }
            stopped = i
            beep(android.media.ToneGenerator.TONE_PROP_ACK, 90)
            shake.snapTo(14f)
            shake.animateTo(0f, spring(dampingRatio = .2f))
        }
        shot++
    }
    val big = stopped == 3 && drops.any { it.piece == Piece.QUEEN || it.count == 3 }
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().offset(x = shake.value.dp).verticalScroll(rememberScrollState()).padding(16.dp),
            Arrangement.spacedBy(20.dp), Alignment.CenterHorizontally,
        ) {
            Box(Modifier.pulse(big)) { Label(if (big) "JACKPOT!!" else "PIECE SLOTS", 32, Gold) }
            Column(Modifier.background(Color(0xFFB3261E)).border(5.dp, Color.Black).padding(10.dp)) {
                @Composable fun Bulbs() = Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                    repeat(11) { Box(Modifier.size(10.dp).background(if ((it + (lights * 2).toInt()) % 2 == 0) Gold else Color.White)) }
                }
                Bulbs()
                Row(Modifier.padding(vertical = 10.dp), Arrangement.spacedBy(8.dp)) {
                    repeat(3) { i ->
                        val rolling = i >= stopped
                        Column(
                            Modifier.weight(1f).height(150.dp).clipToBounds().background(Color(0xFFFFF4D6)).border(4.dp, Color.Black),
                            Arrangement.Center, Alignment.CenterHorizontally,
                        ) {
                            if (rolling) Column(Modifier.wrapContentHeight(unbounded = true).offset(y = (spinning * 80).dp)) {
                                for (k in 0..4) Box(Modifier.height(80.dp), Alignment.Center) {
                                    Sprite(Piece.entries[(k + i * 2 + 5) % 5], 56.dp, Blue)
                                }
                            } else {
                                val d = drops.getOrNull(i)
                                Sprite(d?.piece ?: Piece.entries[i * 2], 64.dp, Blue)
                                Label(if (d == null) "?" else "x${d.count}", 24, Navy)
                            }
                        }
                    }
                }
                Bulbs()
            }
            val can = w.coins >= SPIN_COST && stopped == 3
            PixelButton("SPIN! - $SPIN_COST", Gold, Modifier.fillMaxWidth().pulse(can), can) {
                spin(w)?.let { (next, result) ->
                    save(next) // saved before the animation, so killing the app can't reroll
                    stopped = 0
                    drops = result
                }
            }
            // odds shown openly: must match spin()
            Label("COPIES: 1 (60%)  2 (30%)  3 (10%)\nSLOT 2: KNIGHT/BISHOP 50/50\nSLOT 3: ROOK 80%  QUEEN 20% (x1)", 12)
        }
        Burst(shot)
    }
}
