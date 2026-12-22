package com.pixelchess

import android.media.AudioManager
import android.media.ToneGenerator
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import kotlin.random.Random

private val tone by lazy { runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 50) }.getOrNull() }
fun beep(kind: Int = ToneGenerator.TONE_PROP_BEEP, ms: Int = 40) { tone?.startTone(kind, ms) }

@Composable
fun loop(ms: Int): State<Float> = rememberInfiniteTransition(label = "loop")
    .animateFloat(0f, 1f, infiniteRepeatable(tween(ms, easing = LinearEasing)), label = "t")

// stars stay put and twinkle slowly
@Composable
fun PixelSky() {
    val t by loop(4000)
    val dots = remember { List(20) { Triple(Random.nextFloat(), Random.nextFloat() * .5f, Random.nextFloat()) } }
    Canvas(Modifier.fillMaxSize()) {
        dots.forEach { (x, y, phase) ->
            val alpha = .25f + .2f * kotlin.math.sin((t + phase) * 6.283f)
            drawRect(Color.White.copy(alpha = alpha), Offset(x * size.width, y * size.height), Size(6f, 6f))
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
