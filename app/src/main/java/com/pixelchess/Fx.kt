package com.pixelchess

import android.media.AudioManager
import android.media.ToneGenerator
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.random.Random

private val tone by lazy { runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 50) }.getOrNull() }
fun beep(kind: Int = ToneGenerator.TONE_PROP_BEEP, ms: Int = 40) { tone?.startTone(kind, ms) }

@Composable
fun loop(ms: Int): State<Float> = rememberInfiniteTransition(label = "loop")
    .animateFloat(0f, 1f, infiniteRepeatable(tween(ms, easing = LinearEasing)), label = "t")

fun Modifier.pulse(on: Boolean = true) = composed {
    val t by loop(900)
    graphicsLayer {
        val s = if (on) 1f + 0.04f * kotlin.math.sin(t * 6.283f) else 1f
        scaleX = s
        scaleY = s
    }
}

@Composable
fun PixelSky() {
    val t by loop(12000)
    val dots = remember { List(40) { Triple(Random.nextFloat(), Random.nextFloat(), 1 + Random.nextInt(3)) } }
    Canvas(Modifier.fillMaxSize()) {
        dots.forEach { (x, y, speed) ->
            val py = (y - t * speed + 3f) % 1f
            drawRect(Color.White.copy(alpha = 0.1f * speed), Offset(x * size.width, py * size.height), Size(4f * speed, 4f * speed))
        }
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
