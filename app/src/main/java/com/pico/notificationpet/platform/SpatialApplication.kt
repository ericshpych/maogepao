package com.pico.notificationpet.platform

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.core.content.ContextCompat
import com.pico.notificationpet.data.NotificationRepository
import com.pico.notificationpet.data.skin.SkinRepository
import com.pico.notificationpet.mainApp
import com.pico.spatial.ui.foundation.dsl.launch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class SpatialApplication : Application() {

    lateinit var repository: NotificationRepository
        private set

    lateinit var skins: SkinRepository
        private set

    lateinit var notifications: SystemNotificationPublisher
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        repository = NotificationRepository(this)
        skins = SkinRepository(this)
        notifications = SystemNotificationPublisher(this)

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
                }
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
        }.onFailure { Log.e("NotificationPet", "Failed to start foreground service", it) }
    }
}
