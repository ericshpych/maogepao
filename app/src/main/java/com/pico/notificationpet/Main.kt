package com.pico.notificationpet

import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pico.notificationpet.content.HistoryPage
import com.pico.notificationpet.content.PetScreen
import com.pico.notificationpet.platform.SpatialApplication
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

fun mainApp(scope: SpatialAppScope) =
    with(scope) {
        val application = context.applicationContext as SpatialApplication
        val repository = application.repository
        val skins = application.skins

        DefaultWindowContainer {
            val lockedSize = Modifier.windowConstraints(width = 320.dp, height = 180.dp)
            PicoTheme {
                PetScreen(repository = repository, skins = skins, modifier = lockedSize)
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
