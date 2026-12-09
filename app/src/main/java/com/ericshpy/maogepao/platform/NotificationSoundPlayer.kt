package com.ericshpy.maogepao.platform

import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.os.SystemClock
import android.util.Log
import com.ericshpy.maogepao.R
import com.ericshpy.maogepao.data.NotificationRepository

/**
 * Plays a short, soft chime when a new notification arrives.
 *
 * The sound is routed through [AudioAttributes.USAGE_NOTIFICATION_EVENT], so it
 * follows the system notification volume without requesting audio focus and
 * therefore never interrupts spatial audio that is already playing. Silent mode
 * and Do Not Disturb suppress the chime entirely. Bursts are merged by
 * [NotificationSoundGate].
 */
class NotificationSoundPlayer(
    context: Context,
    private val repository: NotificationRepository,
) {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(AudioManager::class.java)
    private val notificationManager = appContext.getSystemService(NotificationManager::class.java)
    private val gate = NotificationSoundGate()

    private val soundPool = SoundPool.Builder()
        .setMaxStreams(1)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        )
        .build()

    @Volatile
    private var soundId = 0

    @Volatile
    private var loaded = false

    init {
        soundPool.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0) {
                soundId = sampleId
                loaded = true
            }
            Log.i(TAG, "chime load: status=$status sampleId=$sampleId")
        }
        val loadResult = soundPool.load(appContext, R.raw.notification_chime, 1)
        Log.i(TAG, "chime load requested: sampleId=$loadResult")
    }

    fun play() {
        if (!loaded) {
            Log.i(TAG, "chime skipped: sample not loaded")
            return
        }
        val manager = audioManager
        val ringerMode = manager?.ringerMode
        val streamVolume = manager?.getStreamVolume(AudioManager.STREAM_NOTIFICATION) ?: 0
        val filter = runCatching { notificationManager?.currentInterruptionFilter }.getOrNull()
        val audible = manager != null &&
            ringerMode != AudioManager.RINGER_MODE_SILENT &&
            streamVolume > 0 &&
            (filter == null || filter == NotificationManager.INTERRUPTION_FILTER_ALL)
        val enabled = repository.soundEnabled.value
        val shouldPlay = gate.tryAcquire(
            nowMs = SystemClock.elapsedRealtime(),
            enabled = enabled,
            audible = audible,
        )
        if (!shouldPlay) {
            Log.i(
                TAG,
                "chime skipped: enabled=$enabled ringer=$ringerMode " +
                    "streamVolume=$streamVolume filter=$filter",
            )
            return
        }
        val result = runCatching { soundPool.play(soundId, VOLUME, VOLUME, 1, 0, 1f) }
        Log.i(
            TAG,
            "chime play: soundId=$soundId stream=NOTIFICATION streamVolume=$streamVolume " +
                "volume=$VOLUME result=${result.getOrNull()}",
        )
    }

    companion object {
        private const val TAG = "NotificationPet"
        private const val VOLUME = 1f
    }
}
