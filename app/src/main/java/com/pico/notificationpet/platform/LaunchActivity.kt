package com.pico.notificationpet.platform

import android.content.Intent
import android.os.Bundle
import com.pico.spatial.ui.platform.stub.SpatialLaunchActivity

class LaunchActivity : SpatialLaunchActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        handleIntent(intent)
        super.onCreate(savedInstanceState)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(SystemNotificationPublisher.EXTRA_OPEN_HISTORY, false) == true) {
            AppNavigation.requestHistory()
            intent.removeExtra(SystemNotificationPublisher.EXTRA_OPEN_HISTORY)
        }
    }
}
