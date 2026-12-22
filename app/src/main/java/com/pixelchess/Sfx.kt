package com.pixelchess

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import kotlin.math.pow
import kotlin.random.Random

// every one-shot cue lives in one SoundPool. Pitch is asked for in semitones, never as a raw
// speed multiplier: past about +5 semitones a sample stops sounding like itself, which is why
// the old check and countdown cues squeaked.
object Sfx {
    private const val MAX_STREAMS = 20
    // the cues played fastest after a tap: decoding them once at startup hides first-play latency
    private val WARM = listOf("down", "up", "place", "tick", "coin")

    private val pool = SoundPool.Builder().setMaxStreams(MAX_STREAMS).setAudioAttributes(
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build()
    private val bank = HashMap<String, IntArray>()
    private val turn = HashMap<String, Int>()

    var enabled = true
        private set

    fun setEnabled(on: Boolean) {
        enabled = on
        if (on) pool.autoResume() else pool.autoPause() // also cuts a cue that is already ringing
    }

    fun init(c: Context) {
        if (bank.isNotEmpty()) return
        val groups = HashMap<String, MutableList<Int>>()
        var total = 0
        for (f in R.raw::class.java.fields) {
            val name = f.name.substringBeforeLast('_')
            if (name.startsWith("bgm")) continue // soundtrack is streamed by Music, not held in the pool
            groups.getOrPut(name) { mutableListOf() }.add(pool.load(c.applicationContext, f.getInt(null), 1))
            total++
        }
        groups.forEach { (k, v) -> bank[k] = v.toIntArray(); turn[k] = -1 }
        var ready = 0
        pool.setOnLoadCompleteListener { _, _, status ->
            if (status != 0) return@setOnLoadCompleteListener
            ready++
            // silent pass over the short cues so the first real tap is not the first decode
            if (ready == total) WARM.forEach { k -> bank[k]?.forEach { id -> pool.play(id, 0f, 0f, 0, 0, 1f) } }
        }
    }

    /**
     * Plays a cue. [semi] shifts pitch in semitones (musical, so a ladder of cues stays in tune);
     * [gain] trims a single cue without touching the others.
     */
    fun play(name: String, semi: Int = 0, gain: Float = 1f) {
        if (!enabled) return
        val ids = bank[name] ?: return
        val i = ((turn[name] ?: -1) + 1) % ids.size // rotate variants, no allocation per call
        turn[name] = i
        val rate = 2f.pow((semi.coerceIn(-12, 12) + Random.nextFloat() * .5f - .25f) / 12f)
        val g = gain.coerceIn(0f, 1f)
        pool.play(ids[i], g, g, 1, 0, rate)
    }
}
