package com.portal.checkers

import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper

/**
 * Lightweight game sounds built from the system [ToneGenerator] — no bundled
 * audio assets, plays straight to the Portal speaker (no permission needed).
 */
class SoundFx {
    private var tg: ToneGenerator? = try {
        ToneGenerator(AudioManager.STREAM_MUSIC, 80)
    } catch (e: RuntimeException) {
        null
    }
    private val main = Handler(Looper.getMainLooper())

    private fun tone(type: Int, ms: Int) {
        try { tg?.startTone(type, ms) } catch (e: RuntimeException) { /* ignore */ }
    }

    fun move() = tone(ToneGenerator.TONE_PROP_BEEP, 80)

    fun capture() = tone(ToneGenerator.TONE_PROP_NACK, 140)

    fun king() {
        tone(ToneGenerator.TONE_PROP_BEEP, 90)
        main.postDelayed({ tone(ToneGenerator.TONE_PROP_BEEP2, 150) }, 110)
    }

    fun win() {
        val seq = listOf(
            ToneGenerator.TONE_PROP_BEEP,
            ToneGenerator.TONE_PROP_BEEP,
            ToneGenerator.TONE_PROP_ACK
        )
        seq.forEachIndexed { i, t -> main.postDelayed({ tone(t, 160) }, i * 180L) }
    }

    fun release() {
        try { tg?.release() } catch (e: RuntimeException) { /* ignore */ }
        tg = null
    }
}
