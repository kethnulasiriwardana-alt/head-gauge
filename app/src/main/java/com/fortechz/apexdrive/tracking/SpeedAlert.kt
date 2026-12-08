package com.fortechz.apexdrive.tracking

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import com.fortechz.apexdrive.R

/**
 * Plays the chime once each time the car goes over the speed limit. It won't chime again
 * until the speed has dropped back under the limit, so cruising just over it doesn't
 * keep ringing.
 */
class SpeedAlert(context: Context) {
    private val pool = SoundPool.Builder()
        .setMaxStreams(1)
        .setAudioAttributes(
            AudioAttributes.Builder()
                // Navigation-prompt audio: head units play it over (or duck) the music.
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()
    private val sound = pool.load(context, R.raw.overspeed_chime, 1)
    private var chimed = false

    /** Call on every GPS fix. Same "over" rule as the speedo's OVER LIMIT warning. */
    fun onSpeed(kmh: Double, limit: Int) {
        if (!chimed && kmh > limit + 2) {
            chimed = true
            pool.play(sound, 1f, 1f, 1, 0, 1f)
        } else if (chimed && kmh < limit) {
            chimed = false
        }
    }

    fun release() = pool.release()
}
