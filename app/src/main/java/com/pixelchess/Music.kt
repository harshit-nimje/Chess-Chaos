package com.pixelchess

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.os.SystemClock

// background track: the intro plays once, then the loop repeats gaplessly (cut by art/music.py)
object Music {
    private val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
    private val main = Handler(Looper.getMainLooper())
    private var audio: AudioManager? = null
    private var current: MediaPlayer? = null
    private val players = ArrayList<MediaPlayer>()
    private var visible = false
    private var blocked = false // a call or another app holds audio focus
    private var holding = false
    private var gain = 0f
    private var duckUntil = 0L
    var calm = false // quieter during a match, so the board sounds stand out

    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(attrs)
        .setOnAudioFocusChangeListener({ change ->
            blocked = change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
            if (change == AudioManager.AUDIOFOCUS_LOSS) holding = false
            update()
        }, main).build()

    // eases the volume towards its target, which gives fade-in and ducking for free
    private val fade = object : Runnable {
        override fun run() {
            val v = Settings.musicVolume
            val target = v * v * (if (calm) .6f else 1f) * (if (SystemClock.uptimeMillis() < duckUntil) .3f else 1f)
            gain += (target - gain) * .12f
            players.forEach { it.setVolume(gain, gain) }
            main.postDelayed(this, 30)
        }
    }

    fun init(c: Context) {
        if (current != null) return
        val app = c.applicationContext
        val manager = app.getSystemService(AudioManager::class.java)
        audio = manager
        val session = manager.generateAudioSessionId()
        val intro: MediaPlayer = MediaPlayer.create(app, R.raw.music_intro, attrs, session) ?: return
        val loop: MediaPlayer = MediaPlayer.create(app, R.raw.music_loop, attrs, session) ?: return
        loop.isLooping = true
        intro.setNextMediaPlayer(loop)
        intro.setOnCompletionListener { current = loop }
        players.add(intro)
        players.add(loop)
        players.forEach { it.setVolume(0f, 0f) }
        current = intro
    }

    fun duck(ms: Long) { duckUntil = maxOf(duckUntil, SystemClock.uptimeMillis() + ms) }

    fun resume() { visible = true; blocked = false; update() }
    fun pause() { visible = false; update() }

    // call after anything that changes whether the music should be playing
    fun update() {
        val player = current ?: return
        main.removeCallbacks(fade)
        if (visible && !blocked && Settings.music && Settings.musicVolume > 0f) {
            if (!holding) holding = audio?.requestAudioFocus(focus) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            if (!holding) return
            if (!player.isPlaying) {
                gain = 0f
                players.forEach { it.setVolume(0f, 0f) }
                player.start()
            }
            main.post(fade)
        } else {
            if (player.isPlaying) player.pause()
            // switched off or left the app: hand audio back, so other apps' music can play
            if (holding && !blocked) {
                audio?.abandonAudioFocusRequest(focus)
                holding = false
            }
        }
    }
}
