package com.ericshpy.maogepao.platform

import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.Bundle
import android.util.Log
import com.ericshpy.maogepao.PET_WINDOW_ID
import com.pico.spatial.ui.platform.containers.minimizeWindowContainer
import com.pico.spatial.ui.platform.stub.SpatialLaunchActivity

class LaunchActivity : SpatialLaunchActivity() {

    private val isDebuggable: Boolean
        get() = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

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
        // Temporary verification hooks: background the window and trigger the auto-open
        // path for tomorrow's BAL test. Debug builds only; remove after the experiment.
        if (isDebuggable && intent?.getBooleanExtra(EXTRA_DEBUG_FINISH, false) == true) {
            intent.removeExtra(EXTRA_DEBUG_FINISH)
            finishAndRemoveTask()
        }
        if (isDebuggable && intent?.getBooleanExtra(EXTRA_DEBUG_MINIMIZE, false) == true) {
            intent.removeExtra(EXTRA_DEBUG_MINIMIZE)
            val result = runCatching { minimizeWindowContainer(PET_WINDOW_ID, null) }
            Log.i("NotificationPet", "debug minimize result=$result")
        }
        if (isDebuggable && intent?.getBooleanExtra(EXTRA_DEBUG_AUTO_OPEN, false) == true) {
            intent.removeExtra(EXTRA_DEBUG_AUTO_OPEN)
            (application as? SpatialApplication)?.debugAttemptAutoOpen()
        }
    }

    private companion object {
        const val EXTRA_DEBUG_FINISH = "debug_finish_window"
        const val EXTRA_DEBUG_MINIMIZE = "debug_minimize_window"
        const val EXTRA_DEBUG_AUTO_OPEN = "debug_auto_open"
    }
}
