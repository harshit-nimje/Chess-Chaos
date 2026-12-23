package com.pixelchess

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import kotlin.random.Random

object Sfx {
    private val pool = SoundPool.Builder().setMaxStreams(16).setAudioAttributes(
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build()
    private val bank = HashMap<String, List<Int>>()
    private val last = HashMap<String, Int>()
    private var awake = true
    // only percussive sounds get pitch drift, pitched ones must stay in key with the music
    private val drift = setOf("lift", "place", "hit", "tick", "rattle", "clock", "army")
    // big moments pull the music down for this long
    private val ducks = mapOf("jackpot" to 2000L, "victory" to 2000L, "defeat" to 2200L, "draw" to 1000L, "open" to 1600L)

    fun init(c: Context) {
        if (bank.isNotEmpty()) return
        R.raw::class.java.fields.filterNot { it.name.startsWith("bgm") }
            .groupBy { it.name.substringBeforeLast('_') }.forEach { (name, files) ->
                bank[name] = files.sortedBy { it.name.substringAfterLast('_').toInt() }
                    .map { pool.load(c.applicationContext, it.getInt(null), 1) }
            }
        var ready = 0
        val total = bank.values.sumOf { it.size }
        pool.setOnLoadCompleteListener { _, _, status ->
            if (status != 0) return@setOnLoadCompleteListener
            // silent pass over the short cues so the first real tap is not the first decode
            if (++ready == total) listOf("click", "place", "lift", "tick", "coin")
                .forEach { name -> bank[name]?.forEach { pool.play(it, 0f, 0f, 0, 0, 1f) } }
        }
    }

    // `at` picks one variant, for rising sequences; otherwise random, never the same twice in a row
    fun play(name: String, at: Int? = null) {
        if (!awake || !Settings.sfx) return
        val all = bank[name] ?: return
        val id = if (at != null) all[at.coerceIn(all.indices)] else all.filter { it != last[name] }.ifEmpty { all }.random()
        last[name] = id
        ducks[name]?.let { Music.duck(it) }
        val v = Settings.sfxVolume
        val rate = if (name in drift) .97f + Random.nextFloat() * .06f else 1f
        pool.play(id, v, v, if (name == "tick" || name == "coin") 0 else 1, 0, rate)
    }

    fun pause() { awake = false; pool.autoPause() }
    fun resume() { awake = true; pool.autoResume() }
}
