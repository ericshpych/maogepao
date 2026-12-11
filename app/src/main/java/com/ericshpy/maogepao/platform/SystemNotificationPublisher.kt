package com.ericshpy.maogepao.platform

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.ericshpy.maogepao.R
import com.ericshpy.maogepao.data.NotificationEvent

/**
 * Posts standard Android notifications when the pet cannot show a readable bubble.
 *
 * Merge policy: one notification per source, updated in place with a count;
 * existing source notifications are updated without adding extra entries.
 */
class SystemNotificationPublisher(context: Context) {

    private val appContext = context.applicationContext
    private val manager = NotificationManagerCompat.from(appContext)
    private val counts = mutableMapOf<String, Int>()
    private val lock = Any()

    init {
        createChannel()
    }

    fun canPost(): Boolean {
        val permission = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.POST_NOTIFICATIONS,
        )
        return permission == PackageManager.PERMISSION_GRANTED && manager.areNotificationsEnabled()
    }

    fun post(event: NotificationEvent) {
        if (!canPost()) {
            Log.d(TAG, "system preview skipped: notifications disabled or not permitted")
            return
        }

        val baseKey = event.source.ifBlank { SOURCE_OTHER }
        val key: String
        val displayName: String
        val count: Int
        synchronized(lock) {
            key = if (baseKey in counts || counts.size < MAX_SOURCES) baseKey else SOURCE_OTHER
            displayName = if (key == SOURCE_OTHER && baseKey != SOURCE_OTHER) {
                "其他"
            } else {
                event.appName
            }
            count = (counts[key] ?: 0) + 1
            counts[key] = count
        }

        val title = event.title.trim()
        val body = event.body.trim()
        val text = when {
            title.isEmpty() -> body
            body.isEmpty() -> title
            else -> "$title：$body"
        }
        val notificationTitle = if (count > 1) {
            "$displayName · $count 条新消息"
        } else {
            displayName
        }

        val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setColor(0xFFFF5A5F.toInt())
            .setContentTitle(notificationTitle)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setWhen(event.timeMillis.takeIf { it > 0 } ?: System.currentTimeMillis())
            .setShowWhen(true)
            .setContentIntent(activityPendingIntent(openHistory = false, requestCode = 100))
            .addAction(
                0,
                "查看历史",
                activityPendingIntent(openHistory = true, requestCode = 101),
            )
            .build()

        runCatching { manager.notify(key, key.hashCode(), notification) }
            .onSuccess { Log.d(TAG, "system preview posted") }
            .onFailure { Log.w(TAG, "system preview could not be posted", it) }
    }

    /** Clear message previews only, even if Android retained them across process restarts. */
    fun clearMessageNotifications() {
        synchronized(lock) {
            runCatching {
                appContext.getSystemService(NotificationManager::class.java)
                    ?.activeNotifications
                    ?.filter { it.notification.channelId == CHANNEL_ID }
                    ?.forEach { manager.cancel(it.tag, it.id) }
            }.onFailure { Log.w(TAG, "could not clear acknowledged system previews", it) }
            // Also cover our latest posts if the active snapshot has not caught up yet.
            counts.keys.forEach { key -> manager.cancel(key, key.hashCode()) }
            counts.clear()
        }
    }

    private fun activityPendingIntent(openHistory: Boolean, requestCode: Int): PendingIntent {
        val intent = Intent(appContext, LaunchActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_HISTORY, openHistory)
        }
        return PendingIntent.getActivity(
            appContext,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun createChannel() {
        // New channel id on purpose: an existing channel's importance cannot be
        // raised after the user/system has settled it. Keep the channel silent;
        // the in-app SoundPool is the only audible cue, so there is no double sound.
        val channel = NotificationChannel(
            CHANNEL_ID,
            "重要消息",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "高优先级消息提醒，显示横幅，系统通知保持静音"
            setShowBadge(true)
            enableVibration(false)
            setSound(null, null)
        }
        val systemManager = appContext.getSystemService(NotificationManager::class.java)
        systemManager?.createNotificationChannel(channel)
    }

    companion object {
        const val EXTRA_OPEN_HISTORY = "open_history"

        private const val CHANNEL_ID = "pet_messages_high_v2"
        private const val TAG = "NotificationPet"
        private const val SOURCE_OTHER = "other"
        private const val MAX_SOURCES = 3
    }
}
