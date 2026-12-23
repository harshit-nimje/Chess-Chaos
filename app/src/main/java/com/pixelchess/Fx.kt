package com.pixelchess

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.dp
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random


@Composable
fun loop(ms: Int): State<Float> = rememberInfiniteTransition(label = "loop")
    .animateFloat(0f, 1f, infiniteRepeatable(tween(ms, easing = LinearEasing)), label = "t")

val RARITY = listOf(Color(0xFF3E8BE8), Color(0xFFF08A24), Color(0xFFF08A24), Color(0xFF9B45E0), Color(0xFFE0399A))
private val RAMP = listOf(Color.White, Color(0xFFFFF27A), Color(0xFFFFAE12), Color(0xFFF0442E), Color(0xFF8A1F5C))

fun DrawScope.rays(c: Offset, turn: Float, color: Color) {
    val r = size.maxDimension * 1.3f
    for (i in 0..11) drawArc(color, i * 30f + turn * 30f, 13f, true, c - Offset(r, r), Size(2 * r, 2 * r))
}

// pixel explosion: flash, shockwave, gravity sparks cooling down a colour ramp
fun DrawScope.boom(v: Float, reach: Float = size.width) {
    if (v >= 1f) return
    val u = reach / 16f
    if (v < .15f) drawCircle(Color.White, reach * (.3f + v * 3f), alpha = .85f)
    drawCircle(Color(0xFFFFF27A), reach * (.2f + v * 1.3f), alpha = 1f - v, style = Stroke(u * 2 * (1 - v)))
    for (i in 0..35) {
        val an = i * 2.4f
        val d = reach * (.5f + (i * 7 % 11) / 9f) * (1 - (1 - v) * (1 - v))
        val x = center.x + cos(an) * d
        val y = center.y + sin(an) * d + reach * 1.2f * v * v
        val s = u * (1 + i % 3) * (1 - v * .7f)
        drawRect(RAMP[(v * 5).toInt().coerceAtMost(4)], Offset((x / u).toInt() * u, (y / u).toInt() * u), Size(s, s))
    }
}

// animated checker floor, slow light rays, rising embers
@Composable
fun Arena() {
    val t = loop(9000)
    Canvas(Modifier.fillMaxSize()) {
        drawRect(Brush.verticalGradient(listOf(Color(0xFF2458D6), Color(0xFF0B1E4A))))
        rays(Offset(size.width / 2, size.height * .15f), t.value, Color.White.copy(alpha = .05f))
        val c = size.width / 6
        rotate(45f) {
            for (i in -10..18) for (j in -10..24) if ((i + j) % 2 == 0)
                drawRect(Color.White.copy(alpha = .04f), Offset((i + t.value * 2) * c, j * c), Size(c, c))
        }
        for (i in 0..27) {
            val p = (t.value * (1 + i % 3) + i * .137f) % 1f
            drawRect(Color(0xFF8FE3FF), Offset((i * .618f % 1f) * size.width, size.height * (1 - p)), Size(9f, 9f), alpha = .7f * (1 - p))
        }
    }
}

@Composable
fun Modifier.shine(on: Boolean): Modifier {
    if (!on) return this
    val t = loop(2200)
    return drawWithContent {
        drawContent()
        clipRect(8f, 8f, size.width - 8f, size.height - 8f) {
            val x = size.width * (t.value * 3f - 1f)
            drawLine(Color.White.copy(alpha = .3f), Offset(x + 40f, 0f), Offset(x - 40f, size.height), 36f)
        }
    }
}

// three taps crack the chest, then loot pops one card at a time and the total counts up
@Composable
fun Reward(coins: Int, streak: Int, done: () -> Unit) {
    var hits by remember { mutableIntStateOf(0) }
    var cards by remember { mutableIntStateOf(0) }
    val drop = remember { Animatable(-900f) }
    val shake = remember { Animatable(0f) }
    val lid = remember { Animatable(0f) }
    val total = remember { Animatable(0f) }
    val spin = loop(5000)
    val view = LocalView.current
    val loot = listOf("DAILY" to "+100", "STREAK BONUS" to "+${coins - 100}", "DAY STREAK" to "$streak")
    LaunchedEffect(Unit) {
        var down = false
        drop.animateTo(0f, spring(.5f, 200f)) {
            if (!down && value >= 0f) { // first touch, not the end of the bounce
                down = true
                Sfx.play("drop")
                view.buzz(HapticFeedbackConstants.LONG_PRESS)
            }
        }
    }
    LaunchedEffect(hits) {
        if (hits == 0) return@LaunchedEffect
        view.buzz(HapticFeedbackConstants.LONG_PRESS)
        Sfx.play("rattle", hits - 1)
        shake.snapTo(1f)
        shake.animateTo(0f, tween(300 + hits * 120))
        if (hits < 3) return@LaunchedEffect
        Sfx.play("charge")
        lid.animateTo(.12f, tween(850))
        Sfx.play("open")
        lid.animateTo(1f, spring(.4f, 300f))
        delay(400)
        repeat(3) { cards++; Sfx.play("card", it); delay(450) }
        var n = 0
        total.animateTo(coins.toFloat(), tween(1300)) {
            val step = (value * 16 / coins).toInt() // about 16 chimes, climbing the scale
            if (step != n) { n = step; Sfx.play("coin", step / 2) }
        }
        Sfx.play("reward")
    }
    Dialog(done, DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color(0xF5101850)).clickable(remember { MutableInteractionSource() }, null) { if (hits < 3) hits++ }, Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) { rays(center, spin.value, Color(0xFFFFF27A).copy(alpha = (hits * .03f + lid.value * .2f).coerceIn(0f, .3f))) }
            Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Canvas(Modifier.size(220.dp, 190.dp).graphicsLayer {
                    translationY = drop.value
                    rotationZ = sin(shake.value * 45f) * shake.value * (4f + hits * 3f)
                }) {
                    val u = size.width / 22f
                    val o = lid.value.coerceAtLeast(0f)
                    fun block(c: Color, x: Float, y: Float, w: Float, h: Float) {
                        drawRect(Color(0xFF07112E), Offset((x - .5f) * u, (y - .5f) * u), Size((w + 1) * u, (h + 1) * u))
                        drawRect(c, Offset(x * u, y * u), Size(w * u, h * u))
                        drawRect(Color.Black.copy(alpha = .28f), Offset((x + w * .8f) * u, y * u), Size(w * .2f * u, h * u))
                    }
                    if (o > 0f) block(Color(0xFFFFF27A), 3f, 10f - o * 4f, 16f, o * 4f)
                    block(Color(0xFF9B5A2A), 2f, 10f, 18f, 8f)
                    for (x in listOf(4f, 16f)) block(Color(0xFFFFC93C), x, 10f, 2f, 8f)
                    val h = 6f - o * 3f
                    val y = 10f - h - o * 6f
                    block(Color(0xFFB8702F), 2f, y, 18f, h)
                    for (x in listOf(4f, 16f)) block(Color(0xFFFFC93C), x, y, 2f, h)
                    block(Color(0xFFE8ECF5), 9.5f, 9f - o * 9f, 3f, 3f)
                    if (o > .12f) boom((lid.value - .12f) * 1.1f, size.width)
                }
                if (hits < 3) Label(listOf("TAP THE CHEST", "AGAIN!", "ONE MORE!")[hits], 26, Gold)
                else {
                    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                        loot.forEachIndexed { i, (name, value) ->
                            val k by animateFloatAsState(if (cards > i) 1f else 0f, spring(.4f, 400f), label = "loot")
                            Column(Modifier.weight(1f).graphicsLayer { scaleX = k; scaleY = k }.pixelBox(RARITY[i + 2]).padding(vertical = 14.dp),
                                horizontalAlignment = Alignment.CenterHorizontally) {
                                Label(value, 24, Gold)
                                Label(name, 10)
                            }
                        }
                    }
                    Label("${total.value.toInt()} COINS", 36, Gold)
                    if (total.value >= coins) PixelButton("COLLECT", Gold, Modifier.fillMaxWidth(), size = 26) { done() }
                }
            }
        }
    }
}

// one 8x8 pixel-art glyph, drawn from whole units so it stays crisp while it moves
fun DrawScope.glyph(art: List<String>, at: Offset, unit: Float, main: Color, fill: Color) {
    art.forEachIndexed { y, row ->
        row.forEachIndexed { x, c ->
            if (c != '.') drawRect(if (c == '#') main else fill,
                Offset(at.x + x * unit, at.y + y * unit), Size(unit + .5f, unit + .5f))
        }
    }
}

// coins earned fly up into the counter in the top bar, a staggered pixel burst
@Composable
fun CoinFlight(shot: Int, amount: Int, from: Offset, to: Offset) {
    if (shot == 0) return
    val t = remember { Animatable(0f) }
    val bits = remember(shot) { List((3 + amount / 40).coerceAtMost(12)) { Random.nextFloat() } }
    LaunchedEffect(shot) {
        t.snapTo(0f)
        t.animateTo(1f, tween(1150, easing = LinearEasing))
    }
    if (t.value >= 1f) return
    Canvas(Modifier.fillMaxSize()) {
        bits.forEachIndexed { i, seed ->
            val p = ((t.value - i * .05f) / .6f).coerceIn(0f, 1f)
            if (p <= 0f) return@forEachIndexed
            val e = 1f - (1f - p) * (1f - p) // ease out, lands on the counter
            val arc = sin(p * Math.PI.toFloat())
            val x = from.x + (to.x - from.x) * e + arc * (seed - .5f) * 260f
            val y = from.y + (to.y - from.y) * e - arc * (120f + seed * 150f)
            val unit = 3.dp.toPx() * (1f + seed * .5f) * (1f - p * .35f)
            glyph(COIN, Offset((x / 2).toInt() * 2f - 4 * unit, (y / 2).toInt() * 2f - 4 * unit), unit, Gold, Color(0xFFE08A1E))
        }
    }
}

// result banner: drops in, confetti on a win, then clears
@Composable
fun Banner(r: Int) {
    val t = remember { Animatable(0f) }
    LaunchedEffect(Unit) { t.animateTo(1f, tween(2600, easing = LinearEasing)) }
    if (t.value >= 1f) return
    Box(Modifier.fillMaxSize(), Alignment.Center) {
        if (r > 0) Canvas(Modifier.fillMaxSize()) {
            for (i in 0..89) {
                val y = (t.value * (1.4f + i % 5 * .2f) - i % 9 * .06f) * size.height
                drawRect(RARITY[i % 5], Offset((i * .618f % 1f) * size.width + sin(y / 60f + i) * 30f, y), Size(18f, 26f))
            }
        }
        Box(Modifier.graphicsLayer {
            val k = (t.value * 6f).coerceAtMost(1f)
            scaleX = 2.5f - 1.5f * k
            scaleY = scaleX
            alpha = if (t.value > .75f) (1 - t.value) * 4 else k
        }) { Title(if (r > 0) "VICTORY!" else if (r < 0) "DEFEAT" else "DRAW") }
    }
}

// one-shot coin fountain, replays whenever `shot` changes
@Composable
fun Burst(shot: Int) {
    if (shot == 0) return
    val t = remember { Animatable(0f) }
    val bits = remember(shot) { List(70) { Triple(Random.nextFloat() - .5f, .4f + Random.nextFloat(), Random.nextInt(3)) } }
    LaunchedEffect(shot) {
        t.snapTo(0f)
        t.animateTo(1f, tween(1400, easing = LinearEasing))
    }
    if (t.value < 1f) Canvas(Modifier.fillMaxSize()) {
        val v = t.value
        bits.forEach { (vx, vy, c) ->
            val x = size.width * (.5f + vx * v * 1.4f)
            val y = size.height * (.6f - vy * v * 1.2f + 1.4f * v * v)
            drawRect(listOf(Gold, Ally, Enemy)[c], Offset(x, y), Size(18f, 18f))
        }
    }
}
