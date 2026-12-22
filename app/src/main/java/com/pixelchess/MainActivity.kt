package com.pixelchess

import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp

import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback

val Navy = Color(0xFF0B1E4A)
val Blue = Color(0xFF7A3FE0)
val Gold = Color(0xFFFFC93C)
val Green = Color(0xFF3FBF4A)
val Grey = Color(0xFF6B7280)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        Sfx.init(this)
        Music.bind(this)
        volumeControlStream = android.media.AudioManager.STREAM_MUSIC
        val prefs = getSharedPreferences("wallet", MODE_PRIVATE)
        val s = prefs.getString("w", null)?.split(",")?.map { it.toLong() }
        val start = if (s == null) Wallet() else
            Wallet(s[0].toInt(), s[1], s[2].toInt(), s.subList(3, 8).map { it.toInt() },
                s.getOrNull(8)?.toInt() ?: 1000, s.getOrNull(9) ?: 0, s.getOrNull(10)?.toInt() ?: 0, s.getOrNull(11)?.toInt() ?: 0)
        val opt0 = Opts(prefs.getBoolean("sfx", true), prefs.getBoolean("music", true), prefs.getInt("mvol", 2))
        audio(opt0)
        setContent {
            var wallet by remember { mutableStateOf(start) }
            var opts by remember { mutableStateOf(opt0) }
            App(wallet, opts, { w ->
                wallet = w
                prefs.edit().putString("w", (listOf(w.coins, w.lastDay, w.streak) + w.cards + listOf(w.elo, w.stakeDay, w.stakes, w.scares)).joinToString(",")).apply()
            }) { o ->
                opts = o
                prefs.edit().putBoolean("sfx", o.sfx).putBoolean("music", o.music).putInt("mvol", o.vol).apply()
                audio(o)
            }
        }
    }

    // music stops with the app, not just the screen; the soundtrack resumes on the way back in
    override fun onStart() { super.onStart(); Music.onStart() }
    override fun onStop() { Music.onStop(); super.onStop() }
}

data class Opts(val sfx: Boolean = true, val music: Boolean = true, val vol: Int = 2)

val MUSIC_VOL = floatArrayOf(.3f, .6f, .9f)

fun audio(o: Opts) {
    Sfx.setEnabled(o.sfx)
    Music.setEnabled(o.music)
    Music.setVolume(MUSIC_VOL[o.vol.coerceIn(1, 3) - 1])
}

val Display = FontFamily(Font(R.font.jersey))
val Body = FontFamily(Font(R.font.pixelify))

@Composable
fun Label(text: String, size: Int = 16, color: Color = Color.White) {
    val big = size >= 18
    val st = TextStyle(fontFamily = if (big) Display else Body, textAlign = TextAlign.Center,
        fontSize = (if (big) size * 1.35f else size.toFloat()).sp, lineHeight = (size * 1.45f).sp)
    Box {
        BasicText(text, style = st.copy(color = Color(0xFF07112E), drawStyle = Stroke(if (big) 11f else 7f, join = StrokeJoin.Round)))
        BasicText(text, style = st.copy(color = color, shadow = if (color == Navy) null else Shadow(Color(0xFF07112E), Offset(0f, 5f), 0f)))
    }
}

// chunky mobile-game bevel: ink rim, deep lip, gradient face, gloss
fun Modifier.pixelBox(face: Color, lip: Float = 6f, sink: () -> Float = { 0f }) = drawBehind {
    val d = sink() * 7.dp.toPx()
    val u = 2.dp.toPx()
    val l = lip.dp.toPx()
    fun r(b: Brush, i: Float, h: Float, c: Float) =
        drawRoundRect(b, Offset(i, i + d), Size(size.width - 2 * i, h), CornerRadius(c.dp.toPx()))
    fun solid(c: Color) = Brush.verticalGradient(listOf(c, c))
    // soft contact shadow: only on real buttons, not on the flat inner panels (lip 0)
    if (lip > 0) drawRoundRect(Color(0x33000000), Offset(3.dp.toPx(), 4.dp.toPx() + d),
        Size(size.width - 6.dp.toPx(), size.height - d), CornerRadius(14.dp.toPx()))
    r(solid(Color(0xFF07112E)), 0f, size.height - d, 14f)
    r(solid(lerp(face, Color.Black, .45f)), u, size.height - 2 * u - d, 12f)
    r(Brush.verticalGradient(listOf(lerp(face, Color.White, .3f), face)), u, size.height - 2 * u - l, 12f)
    if (lip > 0) r(solid(Color.White.copy(alpha = .2f)), 2 * u, size.height * .3f, 9f)
}

// chunky logo lettering: ink outline + drop under a gold gradient
@Composable
fun Title(text: String) {
    val bob = loop(2400)
    Box(Modifier.graphicsLayer { translationY = kotlin.math.sin(bob.value * 6.283f) * 8f }) {
    val base = TextStyle(fontFamily = Display, fontSize = 52.sp, letterSpacing = 2.sp)
    val ink = base.copy(color = Color(0xFF3A1A14), drawStyle = Stroke(18f, join = StrokeJoin.Round))
    BasicText(text, Modifier.offset(y = 4.dp), style = ink)
    BasicText(text, style = ink)
    BasicText(text, style = base.copy(brush = Brush.verticalGradient(listOf(Color(0xFFFFF3A8), Color(0xFFFFC93C), Color(0xFFE08A1E)))))
    }
}

// sheet rows: type 0..5 for blue, then red, then gold. 4 idle frames of 32x40 each
@Composable
fun PieceImage(type: Int, palette: Int, width: Dp, modifier: Modifier = Modifier) {
    val sheet = ImageBitmap.imageResource(R.drawable.pieces)
    Canvas(modifier.size(width, width * 1.25f)) {
        drawImage(sheet, IntOffset(0, (palette * 6 + type - 1) * 80), IntSize(64, 80),
            dstSize = IntSize(size.width.toInt(), size.height.toInt()), filterQuality = FilterQuality.None)
    }
}

@Composable
fun Sprite(piece: Piece, size: Dp, color: Color = Color.White) =
    PieceImage(piece.ordinal + 1, if (color == Gold) 2 else 0, size)

@Composable
fun Figure(v: Int, size: Dp, modifier: Modifier = Modifier) = PieceImage(type(v), if (v > 0) 0 else 1, size, modifier)

// sinks on touch, springs back on release, with a different click and haptic for each
@Composable
fun Modifier.press(enabled: Boolean = true, push: Animatable<Float, AnimationVector1D> = remember { Animatable(0f) }, onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val view = androidx.compose.ui.platform.LocalView.current
    LaunchedEffect(source) {
        source.interactions.collect {
            if (it is androidx.compose.foundation.interaction.PressInteraction.Press) {
                Sfx.play("down", gain = .8f)
                view.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                push.animateTo(1f, tween(50))
            } else push.animateTo(0f, spring(.35f, 700f))
        }
    }
    return graphicsLayer { scaleX = 1f - push.value * .03f; scaleY = scaleX }.clickable(source, null, enabled = enabled) {
        Sfx.play("up", gain = .8f)
        view.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
        onClick()
    }
}

@Composable
fun PixelButton(text: String, color: Color, modifier: Modifier = Modifier, enabled: Boolean = true, sub: String? = null, size: Int = 19, onClick: () -> Unit) {
    val ink = Color.White
    val push = remember { Animatable(0f) }
    Box(modifier.press(enabled, push, onClick)
        .pixelBox(if (enabled) (if (color == Gold) Color(0xFFFFAE12) else color) else Grey, 10f) { push.value }
        .shine(color == Gold && enabled), Alignment.Center, propagateMinConstraints = true) {
        Column(Modifier.graphicsLayer { translationY = push.value * 7.dp.toPx() }.padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Label(text, size, ink)
            if (sub != null) Label(sub, 12, ink)
        }
    }
}

val Steel = Color(0xFF2F74E8)
val Wood = Color(0xFF6B3FC4)

@Composable
fun Panel(title: String, content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.pixelBox(Steel).padding(horizontal = 24.dp, vertical = 6.dp)) { Label(title, 18) }
        Column(Modifier.fillMaxWidth().pixelBox(Steel).padding(6.dp).pixelBox(Color(0xFF14336E), 0f).padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally, content = content)
    }

val GEAR = listOf("..####..", "##.##.##", "########", "###..###", "###..###", "########", "##.##.##", "..####..")
val COIN = listOf("..####..", ".#oooo#.", "#oo##oo#", "#o#oo#o#", "#o#oo#o#", "#oo##oo#", ".#oooo#.", "..####..")
val FLAME = listOf("...#....", "...##...", "..###.#.", ".##o###.", ".#ooo##.", "##ooo##.", ".#ooo#..", "..###...")
val CUP = listOf("########", "#oooooo#", "#oooooo#", ".#oooo#.", "..#oo#..", "...##...", "..####..", ".######.")
@Composable
fun Icon(art: List<String>, size: Dp, main: Color = Gold, fill: Color = Color(0xFFE08A1E)) =
    Canvas(Modifier.size(size)) {
        val u = this.size.width / 8
        art.forEachIndexed { y, row -> row.forEachIndexed { x, c ->
            if (c != '.') drawRect(if (c == '#') main else fill, Offset(x * u, y * u), Size(u + 1, u + 1))
        } }
    }

@Composable
fun Stat(art: List<String>, text: String, color: Color = Color.White) =
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(art, 18.dp); Label(text, 18, color)
    }

@Composable
fun App(w: Wallet, opts: Opts, save: (Wallet) -> Unit, saveOpts: (Opts) -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var rooms by remember { mutableStateOf(false) }
    var settings by remember { mutableStateOf(false) }
    var match by remember { mutableStateOf<Boolean?>(null) } // null = menu, true = ranked
    var duel by remember { mutableStateOf<Duel?>(null) }
    val ranked = match
    var flight by remember { mutableIntStateOf(0) } // coins earned anywhere fly into the counter
    var flightCoins by remember { mutableIntStateOf(0) }
    var coinAt by remember { mutableStateOf(Offset.Zero) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    var coinsAtStart by remember { mutableIntStateOf(w.coins) }
    val pop = remember { Animatable(0f) }
    val fly: (Int) -> Unit = { n -> if (n > 0) { flightCoins = n; flight++ } }
    LaunchedEffect(flight) { if (flight > 0) { pop.snapTo(1f); pop.animateTo(0f, spring(.4f, 600f)) } }
    LaunchedEffect(ranked) {
        Music.setMatch(ranked != null) // soundtrack ducks under a match
        if (ranked != null) coinsAtStart = w.coins
    }
    if (ranked != null) {
        Box(Modifier.fillMaxSize().background(Navy)) {
            Arena()
            Box(Modifier.safeDrawingPadding()) { Battle(w, ranked, duel, save) { match = null; duel = null; fly(w.coins - coinsAtStart) } }
        }
        return
    }
    val start: (Boolean, Duel?) -> Unit = { r, d -> rooms = false; duel = d; match = r }
    val coins by animateIntAsState(w.coins, tween(600), label = "coins")
    val today = LocalDate.now().toEpochDay()
    val used = if (w.stakeDay == today) w.stakes else 0
    val stake = used < 3 && w.coins >= STAKE // caps how many coins the bot can be farmed for
    BackHandler(rooms || settings || tab != 0) { if (settings) settings = false else if (rooms) rooms = false else tab = 0 }
    Box(Modifier.fillMaxSize().background(Navy)) {
        Arena()
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth()
            .drawBehind { drawRect(Brush.verticalGradient(listOf(Color(0xCC0B1E4A), Color(0x000B1E4A)))) }
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(12.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Stat(FLAME, "STREAK ${w.streak}")
            Stat(CUP, "ELO ${w.elo}")
            Box(Modifier.onGloballyPositioned {
                coinAt = it.positionInRoot() + Offset(it.size.width / 2f, it.size.height / 2f)
            }.graphicsLayer { scaleX = 1f + pop.value * .35f; scaleY = scaleX }) {
                Stat(COIN, "$coins", Gold)
            }
            Box(Modifier.press { settings = true }.pixelBox(Steel).padding(5.dp)) { Icon(GEAR, 18.dp) }
        }
        Box(Modifier.weight(1f).fillMaxWidth().onGloballyPositioned {
            origin = it.positionInRoot() + Offset(it.size.width / 2f, it.size.height * .45f)
        }) {
            Crossfade(tab, animationSpec = tween(180), label = "tab") {
                if (it == 0) Home(w, save, fly) else Slots(w, save)
            }
            if (rooms) Box(Modifier.fillMaxSize().background(Color(0xCC000000)).clickable { rooms = false }.padding(16.dp), Alignment.BottomCenter) {
                Box(Modifier.clickable(remember { MutableInteractionSource() }, null) {}) {
                    Panel("DUEL") { DuelMenu(w, save, start) }
                }
            }
            if (settings) Box(Modifier.fillMaxSize().background(Color(0xCC000000)).clickable { settings = false }.padding(24.dp), Alignment.Center) {
                Box(Modifier.clickable(remember { MutableInteractionSource() }, null) {}) {
                    Settings(opts, saveOpts) { settings = false }
                }
            }
        }
        Row(Modifier.fillMaxWidth().background(Color(0xFF0B1E4A))
            .drawBehind { drawRect(Color(0xFF1B3F86), size = Size(size.width, 2.dp.toPx())) }
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
            .padding(8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            PixelButton(if (tab == 0) "SLOTS" else "BATTLE", Steel, Modifier.weight(1f), size = 18) { tab = 1 - tab; rooms = false }
            if (tab == 0) {
                PixelButton("PLAY", Gold, Modifier.weight(1.7f), sub = if (stake) "$STAKE COINS · ${3 - used} LEFT" else "PRACTICE · FREE", size = 30) {
                    if (stake) save(w.copy(coins = w.coins - STAKE, stakeDay = today, stakes = used + 1))
                    start(stake, null)
                }
                PixelButton("ROOM", Steel, Modifier.weight(1f), size = 18) { rooms = !rooms }
            } else PixelButton("SLOTS", Gold, Modifier.weight(1f), size = 18) {}
        }
    }
    CoinFlight(flight, flightCoins, origin, coinAt)
}

@Composable
fun Settings(o: Opts, save: (Opts) -> Unit, close: () -> Unit) =
    Panel("SETTINGS") {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PixelButton("MUSIC  ${if (o.music) "ON" else "OFF"}", if (o.music) Green else Grey, Modifier.fillMaxWidth(), size = 18) {
                save(o.copy(music = !o.music))
            }
            PixelButton("SOUND FX  ${if (o.sfx) "ON" else "OFF"}", if (o.sfx) Green else Grey, Modifier.fillMaxWidth(), size = 18) {
                save(o.copy(sfx = !o.sfx))
            }
            PixelButton("MUSIC LEVEL  ${listOf("LOW", "MED", "HIGH")[o.vol.coerceIn(1, 3) - 1]}", Steel, Modifier.fillMaxWidth(), size = 16) {
                save(o.copy(vol = o.vol.coerceIn(1, 3) % 3 + 1))
            }
            PixelButton("DONE", Gold, Modifier.fillMaxWidth(), size = 20) { close() }
        }
    }

@Composable
fun Home(w: Wallet, save: (Wallet) -> Unit, fly: (Int) -> Unit) {
    val today = LocalDate.now().toEpochDay()
    var taps by remember { mutableIntStateOf(0) }
    var gain by remember { mutableIntStateOf(0) }
    var pending by remember { mutableStateOf<Wallet?>(null) } // banked when the loot is collected
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) {
        Box(Modifier.press { taps++ }) { Title("PIXEL CHESS") }
        if (taps >= 5) { // dev mode: tap the title 5 times
            PixelButton("DEV: RESET ALL DATA", Enemy, Modifier.fillMaxWidth()) { save(Wallet()); taps = 0 }
            PixelButton("DEV: +500 COINS", Blue, Modifier.fillMaxWidth()) { save(w.copy(coins = w.coins + 500)) }
        }
        Column(Modifier.fillMaxWidth().pixelBox(Steel).padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Image(ImageBitmap.imageResource(R.drawable.arena), null, Modifier.fillMaxWidth().aspectRatio(192f / 112f),
                filterQuality = FilterQuality.None)
            Box(Modifier.pixelBox(Wood).padding(horizontal = 28.dp, vertical = 6.dp)) { Label("ARENA 1", 18, Gold) }
            if (w.scares > 0) Label("SCARED OFF x${w.scares}", 14, Gold)
        }
        Panel("YOUR DECK") {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
                Piece.entries.forEach {
                    var up by remember { mutableStateOf(false) }
                    val y by animateDpAsState(if (up) (-8).dp else 0.dp, spring(.4f), finishedListener = { _ -> up = false }, label = "card")
                    Column(Modifier.weight(1f).press { up = true }.pixelBox(RARITY[it.ordinal]).padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.offset(y = y)) { Sprite(it, 36.dp, Gold) }
                        Label("x${w.cards[it.ordinal]}")
                    }
                }
            }
        }
        val ready = today > w.lastDay
        Panel("DAILY CHEST") {
            Row(Modifier.fillMaxWidth().press(ready) { val next = claim(w, today); gain = next.coins - w.coins; pending = next }
                .pixelBox(if (ready) Wood else Steel).padding(12.dp), Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
                Image(ImageBitmap.imageResource(R.drawable.chest), null, Modifier.size(72.dp, 60.dp), alpha = if (ready) 1f else .55f,
                    filterQuality = FilterQuality.None)
                Label(if (ready) "TAP TO OPEN" else "BACK TOMORROW", 18, if (ready) Gold else Color.White)
            }
        }
    }
    pending?.let { p -> Reward(gain, p.streak) { save(p); fly(gain); gain = 0; pending = null } }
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
    val reels = remember { List(3) { Animatable(0f) } }
    val lever = remember { Animatable(0f) }
    val haptic = LocalHapticFeedback.current
    LaunchedEffect(drops) {
        if (drops.isEmpty()) return@LaunchedEffect
        launch { lever.animateTo(1f, tween(140)); lever.animateTo(0f, spring(.45f, 300f)) }
        reels.forEachIndexed { i, reel ->
            launch {
                reel.snapTo(12f + i * 6)
                // slight overshoot = reel settling into its detent; last one hangs longer
                if (i == 2) launch { delay(1300); Sfx.play("riser", semi = 2) }
                var step = 0
                reel.animateTo(0f, tween(1000 + i * 400 + i / 2 * 1100, easing = CubicBezierEasing(.15f, .6f, .25f, 1.03f))) {
                    if (value.toInt() != step) { step = value.toInt(); Sfx.play("tick", semi = i * 4 - 4, gain = .9f) }
                }
                stopped = i + 1
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                Sfx.play("stop", semi = i * 3)
                if (i == 2 && drops.any { it.piece == Piece.QUEEN || it.count == 3 }) { shot++; Sfx.play("open") } else if (i == 2) Sfx.play("win")
            }
        }
    }
    val big = stopped == 3 && drops.any { it.piece == Piece.QUEEN || it.count == 3 }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            Arrangement.spacedBy(20.dp), Alignment.CenterHorizontally) {
            Title(if (big) "JACKPOT!" else "PIECE SLOTS")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).pixelBox(Steel).padding(8.dp).pixelBox(Color(0xFFE0393F), 0f).padding(8.dp)) {
                    // bulbs chase only while spinning
                    val chase = loop(400)
                    @Composable fun Bulbs() = Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                        repeat(10) { i -> Box(Modifier.size(9.dp).drawBehind {
                            // phase read in the draw phase: the chasing bulbs no longer recompose the screen
                            val on = stopped < 3 && (i + (chase.value * 2).toInt()) % 2 == 0
                            drawRect(if (on) Gold else Color(0xFFFFF4D6))
                        }) }
                    }
                    Bulbs()
                    Row(Modifier.padding(vertical = 8.dp), Arrangement.spacedBy(6.dp)) {
                        reels.forEachIndexed { i, reel ->
                            val blink = loop(240)
                            Column(Modifier.weight(1f).pixelBox(Steel, 0f).drawBehind {
                                if (i == 2 && stopped == 2 && blink.value > .5f) drawRect(Gold)
                            }.padding(5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(Modifier.fillMaxWidth().height(110.dp).background(Wood).clipToBounds(), Alignment.Center) {
                                    val base = kotlin.math.floor(reel.value).toInt()
                                    for (j in base..base + 1) {
                                        val piece = if (j == 0) drops.getOrNull(i)?.piece ?: listOf(Piece.PAWN, Piece.BISHOP, Piece.ROOK)[i]
                                            else Piece.entries[(j + i * 2).mod(5)]
                                        Box(Modifier.offset(y = ((j - reel.value) * 110).dp)) { Sprite(piece, 60.dp, Gold) }
                                    }
                                }
                                val d = drops.getOrNull(i)?.takeIf { i < stopped }
                                val pop by animateFloatAsState(if (d != null) 1f else .8f, spring(.35f), label = "count")
                                Box(Modifier.scale(pop)) { Label(if (d == null) "?" else "x${d.count}", 22, Gold) }
                            }
                        }
                    }
                    Bulbs()
                }
                Box(Modifier.width(22.dp).height(110.dp)) {
                    val y = (lever.value * 70).dp
                    Box(Modifier.align(Alignment.BottomCenter).width(6.dp).height(90.dp - y).background(Steel))
                    Box(Modifier.offset(y = y).size(22.dp).pixelBox(Enemy, 3f))
                }
            }
            val can = w.coins >= SPIN_COST && stopped == 3
            PixelButton("SPIN! - $SPIN_COST", Gold, Modifier.fillMaxWidth(), can,
                sub = if (w.coins < SPIN_COST) "NEED ${SPIN_COST - w.coins} MORE COINS" else null, size = 24) {
                spin(w)?.let { (next, result) ->
                    save(next) // saved before the animation, so killing the app can't reroll
                    stopped = 0
                    drops = result
                }
            }
            // odds shown openly: must match spin()
            Panel("ODDS") { Label("COPIES: 1 (60%)  2 (30%)  3 (10%)\nSLOT 2: KNIGHT/BISHOP 50/50\nSLOT 3: ROOK 80%  QUEEN 20% (x1)", 12) }
        }
        Burst(shot)
    }
}
