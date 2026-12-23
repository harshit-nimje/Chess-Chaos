package com.pixelchess

import android.content.Context
import android.content.SharedPreferences
import android.view.View
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import kotlin.math.roundToInt

object Settings {
    private var prefs: SharedPreferences? = null
    var music by mutableStateOf(true)
    var musicVolume by mutableFloatStateOf(.6f)
    var sfx by mutableStateOf(true)
    var sfxVolume by mutableFloatStateOf(.9f)
    var vibrate by mutableStateOf(true)
    var shake by mutableStateOf(true)

    fun load(c: Context) {
        val p = c.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)
        prefs = p
        val old = c.applicationContext.getSharedPreferences("wallet", Context.MODE_PRIVATE) // 0.7 kept them here
        music = p.getBoolean("music", old.getBoolean("music", true))
        musicVolume = p.getFloat("musicVolume", .3f * old.getInt("mvol", 2).coerceIn(1, 3))
        sfx = p.getBoolean("sfx", old.getBoolean("sfx", true))
        sfxVolume = p.getFloat("sfxVolume", .9f)
        vibrate = p.getBoolean("vibrate", true)
        shake = p.getBoolean("shake", true)
    }

    fun save() {
        prefs?.edit()?.putBoolean("music", music)?.putFloat("musicVolume", musicVolume)
            ?.putBoolean("sfx", sfx)?.putFloat("sfxVolume", sfxVolume)
            ?.putBoolean("vibrate", vibrate)?.putBoolean("shake", shake)?.apply()
        Music.update()
    }
}

fun View.buzz(type: Int) {
    if (Settings.vibrate) performHapticFeedback(type)
}

@Composable
fun GearButton(onClick: () -> Unit) =
    Box(Modifier.press(sound = "swoosh", onClick = onClick).pixelBox(Steel, 4f).padding(start = 10.dp, end = 10.dp, top = 9.dp, bottom = 12.dp)) {
        Icon(GEAR, 22.dp, Color.White)
    }

@Composable
fun SettingsPage(close: () -> Unit) {
    BackHandler(onBack = close)
    Box(Modifier.fillMaxSize().background(Navy).clickable(remember { MutableInteractionSource() }, null) {}) {
        Arena()
        Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
            Arrangement.spacedBy(20.dp), Alignment.CenterHorizontally) {
            Title("SETTINGS")
            Panel("SOUND") {
                Switch("MUSIC", Settings.music) { Settings.music = it; Settings.save() }
                VolumeBar(Settings.musicVolume, Settings.music) { Settings.musicVolume = it; Settings.save() }
                Spacer(Modifier.height(14.dp))
                Switch("SOUND FX", Settings.sfx) { Settings.sfx = it; Settings.save() }
                VolumeBar(Settings.sfxVolume, Settings.sfx) { Settings.sfxVolume = it; Settings.save(); Sfx.play("click") }
            }
            Panel("FEEL") {
                Switch("VIBRATION", Settings.vibrate) { Settings.vibrate = it; Settings.save() }
                Spacer(Modifier.height(8.dp))
                Switch("SCREEN SHAKE", Settings.shake) { Settings.shake = it; Settings.save() }
            }
            PixelButton("DONE", Gold, Modifier.fillMaxWidth(), size = 24, sound = "swoosh", onClick = close)
        }
    }
}

@Composable
private fun Switch(name: String, on: Boolean, change: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Label(name, 18)
        PixelButton(if (on) "ON" else "OFF", if (on) Green else Grey, Modifier.width(96.dp), size = 18, sound = null) {
            // play on whichever side of the change the effects are switched on
            if (on) Sfx.play("toggle", 0)
            change(!on)
            if (!on) Sfx.play("toggle", 1)
        }
    }

// ten chunky blocks; tap or drag to set
@Composable
private fun VolumeBar(value: Float, enabled: Boolean, set: (Float) -> Unit) {
    val now by rememberUpdatedState(value)
    val live by rememberUpdatedState(enabled)
    val apply by rememberUpdatedState(set)
    fun pick(fraction: Float) {
        val v = ceil(fraction * 10).coerceIn(0f, 10f) / 10f
        if (live && v != now) apply(v)
    }
    Canvas(Modifier.fillMaxWidth().padding(top = 8.dp).height(30.dp)
        .pointerInput(Unit) { detectTapGestures { pick(it.x / size.width) } }
        .pointerInput(Unit) { detectHorizontalDragGestures { change, _ -> pick(change.position.x / size.width) } }) {
        val w = size.width / 10
        val gap = 2.dp.toPx()
        val filled = (value * 10).roundToInt()
        for (i in 0..9) {
            val h = size.height * (.5f + .5f * i / 9)
            drawRect(Color(0xFF07112E), Offset(i * w, size.height - h), Size(w - gap, h))
            drawRect(if (i >= filled) Color(0xFF2A4A8A) else if (enabled) Gold else Grey,
                Offset(i * w + gap, size.height - h + gap), Size(w - 3 * gap, h - 2 * gap))
        }
    }
}
