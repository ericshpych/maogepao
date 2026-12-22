package com.ericshpy.maogepao

import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ericshpy.maogepao.content.HistoryPage
import com.ericshpy.maogepao.content.PetScreen
import com.ericshpy.maogepao.platform.SpatialApplication
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.foundation.dsl.DefaultWindowContainer
import com.pico.spatial.ui.foundation.dsl.Form
import com.pico.spatial.ui.foundation.dsl.Placement
import com.pico.spatial.ui.foundation.dsl.SpatialAppScope
import com.pico.spatial.ui.foundation.dsl.WindowContainer
import com.pico.spatial.ui.foundation.dsl.WindowContainerSize
import com.pico.spatial.ui.platform.resize.CaptionBarType
import com.pico.spatial.ui.platform.resize.ContainerResizeRestriction
import com.pico.spatial.ui.platform.resize.ContainerResizeType
import com.pico.spatial.ui.platform.containers.SpatialNavigator

fun mainApp(scope: SpatialAppScope) =
    with(scope) {
        val application = context.applicationContext as SpatialApplication
        val repository = application.repository
        val skins = application.skins

        DefaultWindowContainer {
            val lockedSize = Modifier.windowConstraints(width = 320.dp, height = 180.dp)
            PicoTheme {
                PetScreen(
                    repository = repository,
                    skins = skins,
                    inPlacePreviews = application.inPlacePreviews,
                    onVisibilityChanged = application::updatePetVisibility,
                    modifier = lockedSize,
                )
            }
        }

        WindowContainer(
            id = HISTORY_WINDOW_ID,
            form = Form.Planar,
            defaultSize = WindowContainerSize(width = 480.dp, height = 460.dp),
            resizeType = ContainerResizeType.ContentSize,
            defaultResizeRestriction = ContainerResizeRestriction.UniformResizable,
            enableMaterialBackground = true,
            defaultCaptionBarType = CaptionBarType.AutomaticHide,
            placement = {
                containers
                    .firstOrNull { it.id == PET_WINDOW_ID }
                    ?.let { Placement.right(it, offset = 24.dp) }
                    ?: Placement.none()
            },
        ) {
            val lockedSize = Modifier.windowConstraints(width = 480.dp, height = 460.dp)
            PicoTheme {
                HistoryPage(repository = repository, skins = skins, modifier = lockedSize)
            }
        }
    }

const val PET_WINDOW_ID = "NotificationPetWindow"
const val HISTORY_WINDOW_ID = "NotificationHistory"
const val HISTORY_WINDOW_TAG = "history"

/**
 * History must be a singleton: focus/restore the existing container when it is
 * already open (or minimized), and only create it when restore reports that no
 * container with this id/tag exists.
 */
fun openHistoryWindow(navigator: SpatialNavigator) {
    if (!navigator.restoreWindowContainer(HISTORY_WINDOW_ID, HISTORY_WINDOW_TAG)) {
        navigator.openWindowContainer(HISTORY_WINDOW_ID, HISTORY_WINDOW_TAG)
    }
}
