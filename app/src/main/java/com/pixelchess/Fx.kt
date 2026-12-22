package com.pixelchess

import android.media.AudioManager
import android.media.ToneGenerator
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
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private val tone by lazy { runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 50) }.getOrNull() }
fun beep(kind: Int = ToneGenerator.TONE_PROP_BEEP, ms: Int = 40) { tone?.startTone(kind, ms) }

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

// full-screen chest opening: shake, burst, count up
@Composable
fun Reward(coins: Int, done: () -> Unit) {
    val t = remember { Animatable(0f) }
    val spin = loop(5000)
    LaunchedEffect(Unit) { t.animateTo(1f, tween(1800, easing = LinearEasing)) }
    BackHandler { done() }
    val open = t.value > .4f
    val after = ((t.value - .4f) / .6f).coerceIn(0f, 1f)
    Box(Modifier.fillMaxSize().background(Color(0xF0F08A12)).clickable { if (t.value >= 1f) done() }, Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) { if (open) rays(center, spin.value, Color(0x55FFF27A)) }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Image(ImageBitmap.imageResource(R.drawable.chest), null, Modifier.size(192.dp, 160.dp).graphicsLayer {
                rotationZ = if (open) 0f else sin(t.value * 90f) * t.value * 30f
                scaleX = if (open) 1.3f - after * .3f else 1f
                scaleY = scaleX
            }, filterQuality = FilterQuality.None)
            if (open) {
                Label("+${(coins * after).toInt()} COINS", 36, Gold)
                if (after >= 1f) Label("TAP TO COLLECT", 18)
            }
        }
        Canvas(Modifier.size(160.dp)) { if (open) boom(after, size.width) }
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
