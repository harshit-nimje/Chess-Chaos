package com.pixelchess

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import kotlin.random.Random

object Sfx {
    private val pool = SoundPool.Builder().setMaxStreams(12).setAudioAttributes(
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build()
    private val bank = HashMap<String, MutableList<Int>>()
    private val last = HashMap<String, Int>()

    fun init(c: Context) {
        if (bank.isNotEmpty()) return
        for (f in R.raw::class.java.fields)
            bank.getOrPut(f.name.substringBeforeLast('_')) { mutableListOf() }.add(pool.load(c.applicationContext, f.getInt(null), 1))
    }

    // never the same sample twice in a row, plus a little pitch drift
    fun play(name: String, rate: Float = 1f) {
        val all = bank[name] ?: return
        val id = all.filter { it != last[name] }.ifEmpty { all }.random()
        last[name] = id
        pool.play(id, 1f, 1f, 1, 0, (rate * (.96f + Random.nextFloat() * .08f)).coerceIn(.5f, 2f))
    }
}
