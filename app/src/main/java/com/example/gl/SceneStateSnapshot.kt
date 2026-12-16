package com.example.gl

import com.example.model.AvatarStyle
import com.example.model.LocationId

enum class CameraMode {
    TITLE_MENU,
    NEIGHBORHOOD,
    CARE_TABLE_CLOSEUP,
    GARDEN_RUN,
    WORKSHOP_TABLE_CLOSEUP
}

data class SceneStateSnapshot(
    val cameraMode: CameraMode = CameraMode.NEIGHBORHOOD,
    val selectedLocation: LocationId = LocationId.HOME,
    val worldTheme: String = "amber",
    val isRaining: Boolean = false,
    val festivalLit: Boolean = false,
    val festivalChoiceItemId: String? = null,
    val stallUpgraded: Boolean = false,
    val recentSuccessGlow: Boolean = false,
    val ownedItems: Set<String> = emptySet(),
    val avatarStyle: AvatarStyle = AvatarStyle.POTTER_TEAL,
    val reduceMotion: Boolean = false,
    val lightGraphics: Boolean = false,
    // Interactive 3D Care Table state
    val jarRotationDeg: Float = 20f,
    val jarLidOpen: Boolean = false,
    val careProgress: Float = 0f,
    val lampOn: Boolean = false,
    val avatarCelebrateTrigger: Int = 0,
    // Garden 3D Run visual state
    val gardenLane: Int = 1,
    val gardenProgress: Float = 0f,
    val gardenShortcut: Boolean = false,
    val gardenCarryingBasket: Boolean = false,
    val gardenDeliveredBaskets: Int = 0,
    // Workshop 3D workbench progress
    val workshopFilledSlots: Int = 0,
    val workshopIsFloral: Boolean = false
)
