package com.ericshpy.maogepao.platform

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.Bundle
import android.util.Log
import androidx.core.content.ContextCompat
import com.ericshpy.maogepao.PET_WINDOW_ID
import com.ericshpy.maogepao.data.NotificationRepository
import com.ericshpy.maogepao.data.skin.SkinRepository
import com.ericshpy.maogepao.mainApp
import com.pico.spatial.ui.foundation.dsl.launch
import com.pico.spatial.ui.platform.containers.openWindowContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val TAG = "NotificationPet"

class SpatialApplication : Application() {

    lateinit var repository: NotificationRepository
        private set

    lateinit var skins: SkinRepository
        private set

    lateinit var notifications: SystemNotificationPublisher
        private set

    lateinit var notificationSound: NotificationSoundPlayer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val isDebuggable: Boolean
        get() = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

    override fun onCreate() {
        super.onCreate()
        repository = NotificationRepository(this)
        skins = SkinRepository(this)
        notifications = SystemNotificationPublisher(this)
        notificationSound = NotificationSoundPlayer(this, repository)

        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) {
                val wasForeground = AppVisibility.isForeground
                AppVisibility.onActivityStarted()
                if (!wasForeground) {
                    notifications.clearAll()
                    // Retry here in case the cold-start attempt was rejected
                    // while the process was still in a cached state.
                    startNotificationService()
                }
            }

            override fun onActivityStopped(activity: Activity) {
                AppVisibility.onActivityStopped()
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })

        startNotificationService()

        appScope.launch(start = CoroutineStart.UNDISPATCHED) {
            repository.events.collect { event ->
                if (!AppVisibility.isForeground) {
                    notifications.post(event)
                    // Unvalidated platform behavior: keep the auto-open experiment out of
                    // release builds until tomorrow's BAL test confirms the result.
                    if (isDebuggable) attemptAutoOpen()
                }
                notificationSound.play()
            }
        }
        repository.start()
        launch(::mainApp)
    }

    private fun startNotificationService() {
        runCatching {
            ContextCompat.startForegroundService(
                this,
                Intent(this, PetForegroundService::class.java),
            )
        }.onFailure { Log.e(TAG, "Failed to start foreground service", it) }
    }

    /** Diagnostic: can a backgrounded app bring its own spatial window forward? */
    private fun attemptAutoOpen() {
        Log.i(TAG, "auto-open: app is background, try startActivity")
        runCatching {
            startActivity(
                Intent(this, LaunchActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
            )
        }.onFailure { Log.e(TAG, "auto-open: startActivity threw", it) }

        appScope.launch {
            delay(1_500)
            if (AppVisibility.isForeground) {
                Log.i(TAG, "auto-open: startActivity brought app to foreground")
                return@launch
            }
            Log.i(TAG, "auto-open: still background after startActivity, try openWindowContainer")
            runCatching {
                openWindowContainer(PET_WINDOW_ID, tag = "auto-open")
            }.onFailure { Log.e(TAG, "auto-open: openWindowContainer threw", it) }
            delay(1_500)
            Log.i(
                TAG,
                "auto-open: after openWindowContainer foreground=${AppVisibility.isForeground}",
            )
        }
    }

    /** Temporary debug trigger for tomorrow's on-device BAL verification. */
    fun debugAttemptAutoOpen() {
        if (!isDebuggable) return
        Log.i(TAG, "auto-open: debug trigger, foreground=${AppVisibility.isForeground}")
        attemptAutoOpen()
    }
}
