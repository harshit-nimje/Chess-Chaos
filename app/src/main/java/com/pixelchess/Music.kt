package com.pixelchess

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.os.SystemClock

/**
 * Background soundtrack. Volume and on/off come from Settings.
 *
 * Both tracks shuffle forever, the next one is prepared early and started under a 2.2 s
 * crossfade so a track never stops dead, and the whole thing ducks to a fifth of its volume
 * while a match is on so move cues and captures sit on top of it.
 */
object Music {
    private const val STEP = 60L           // ms per fade tick
    private const val DUCK_MS = 800f       // menu <-> match fade
    private const val CROSS_MS = 2200f     // track-to-track crossfade
    private const val MATCH_LEVEL = .22f   // how far down the music sits during a match

    private val TRACKS = intArrayOf(R.raw.bgm_one_more_run, R.raw.bgm_gold_coin_gambit)

    private val handler = Handler(Looper.getMainLooper())
    private val mp = arrayOfNulls<MediaPlayer>(2)
    private var slot = 0        // which player is audible
    private var track = -1      // index into TRACKS of the audible track
    private var mix = 0f        // 0 = only `slot`, 1 = only the other player
    private var fading = false
    private var level = 0f      // 0..1, ramped toward target()
    private var ticking = false
    private var buildAt = 0L    // throttle for a failed next-track prepare

    private var ctx: Context? = null
    private var mgr: AudioManager? = null
    private var focus: AudioFocusRequest? = null
    private var held = false
    private var focusOk = true
    private var ducked = false

    private var enabled = true
    private var active = false   // lifecycle: the app is on screen
    private var match = false
    private var duckUntil = 0L

    private val ticker = object : Runnable {
        override fun run() {
            val t = target()
            val step = STEP / DUCK_MS
            level = if (level < t) minOf(t, level + step) else maxOf(t, level - step)
            advance()
            apply()
            if (level > 0f || fading || (active && enabled && focusOk)) handler.postDelayed(this, STEP) else ticking = false
        }
    }

    private fun target(): Float =
        if (!enabled || !active || !focusOk) 0f
        else Settings.musicVolume * (if (match) MATCH_LEVEL else 1f) *
            (if (ducked || SystemClock.uptimeMillis() < duckUntil) .35f else 1f)

    private fun kick() {
        if (ticking) return
        ticking = true
        handler.post(ticker)
    }

    // ---- players ----------------------------------------------------------

    private fun nextTrack(): Int {
        if (TRACKS.size == 1) return 0
        var t = track
        while (t == track) t = TRACKS.indices.random()
        track = t
        return t
    }

    private fun build(i: Int, t: Int): Boolean {
        val c = ctx ?: return false
        val p = runCatching { MediaPlayer.create(c, TRACKS[t]) }.getOrNull() ?: return false
        p.setAudioAttributes(
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
        )
        p.setVolume(0f, 0f)
        p.setOnCompletionListener { completed(i) }
        mp[i] = p
        return true
    }

    // a track ran out before the crossfade could hand over (pause, or a failed prepare)
    private fun completed(i: Int) {
        runCatching { mp[i]?.release() }
        mp[i] = null
        if (i == slot) {
            if (fading && mp[1 - slot] != null) {
                slot = 1 - slot // the prepared track is already audible: just take it over
                mix = 0f
                fading = false
            } else if (active && enabled && build(i, nextTrack())) {
                runCatching { mp[i]?.start() }
            }
        }
        kick()
    }

    private fun advance() {
        val a = mp[slot]
        if (a != null && level > 0f) {
            // prepare the next track while the current one still has minutes to run
            if (!fading && mp[1 - slot] == null && System.currentTimeMillis() - buildAt > 2000) {
                buildAt = System.currentTimeMillis()
                build(1 - slot, nextTrack())
            }
            val left = runCatching { a.duration - a.currentPosition }.getOrDefault(Int.MAX_VALUE)
            if (!fading && mp[1 - slot] != null && left <= (CROSS_MS + 300).toInt()) {
                runCatching { mp[1 - slot]?.start() }
                fading = true
                mix = 0f
            }
        }
        if (fading) {
            mix += STEP / CROSS_MS
            if (mix >= 1f) {
                runCatching { mp[slot]?.release() }
                mp[slot] = null
                slot = 1 - slot
                mix = 0f
                fading = false
            }
        }
    }

    private fun apply() {
        val a = mp[slot]
        val b = mp[1 - slot]
        val va = level * (1f - mix)
        val vb = level * mix
        runCatching { a?.setVolume(va, va) }
        runCatching { b?.setVolume(vb, vb) }
    }

    private fun sync() {
        if (target() > 0f) {
            if (!held) requestFocus()
            val p = mp[slot]
            if (p == null) {
                if (build(slot, nextTrack())) runCatching { mp[slot]?.start() }
            } else runCatching { if (!p.isPlaying) p.start() }
        } else {
            mp.forEach { runCatching { if (it?.isPlaying == true) it.pause() } }
            if (!active || !enabled) {
                abandonFocus()
                if (!fading) { runCatching { mp[1 - slot]?.release() }; mp[1 - slot] = null } // free the spare decoder
            }
        }
        kick()
    }

    // ---- audio focus ------------------------------------------------------

    private fun requestFocus() {
        val m = mgr ?: return
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
            )
            .setWillPauseWhenDucked(false)
            .setOnAudioFocusChangeListener { f ->
                when (f) {
                    AudioManager.AUDIOFOCUS_LOSS -> { focusOk = false; held = false; sync() }
                    AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
                    AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> { ducked = true; sync() }
                    AudioManager.AUDIOFOCUS_GAIN -> { focusOk = true; ducked = false; sync() }
                }
            }
            .build()
        focus = req
        held = m.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        focusOk = held
    }

    private fun abandonFocus() {
        val m = mgr ?: return
        focus?.let { runCatching { m.abandonAudioFocusRequest(it) } }
        focus = null
        held = false
    }

    // ---- surface ----------------------------------------------------------

    fun bind(c: Context) {
        ctx = c.applicationContext
        mgr = c.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }

    /** call after the music settings change */
    fun update() {
        val on = Settings.music && Settings.musicVolume > 0f
        if (on && !enabled) focusOk = true
        enabled = on
        sync()
    }

    /** a jingle is playing: make room for it */
    fun duck(ms: Long) { duckUntil = maxOf(duckUntil, SystemClock.uptimeMillis() + ms) }

    /** a match is on: duck under the cues. */
    fun setMatch(on: Boolean) {
        if (match == on) return
        match = on
        sync()
    }

    fun onStart() {
        active = true
        ducked = false
        sync()
    }

    fun onStop() {
        active = false
        sync()
    }
}
