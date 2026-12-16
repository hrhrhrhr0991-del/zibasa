package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.SoundEngine
import com.example.data.ConfigRepository
import com.example.data.ProfileStorage
import com.example.data.SaveLoadResult
import com.example.gl.CameraMode
import com.example.gl.SceneStateSnapshot
import com.example.model.ActiveMissionLock
import com.example.model.AdultPersonalCareNote
import com.example.model.AppSettings
import com.example.model.AvatarStyle
import com.example.model.CompletedMissionRecord
import com.example.model.ConfigSyncState
import com.example.model.GraphicsQuality
import com.example.model.ItemConfig
import com.example.model.LedgerEntry
import com.example.model.LocationId
import com.example.model.MissionConfig
import com.example.model.MissionVariant
import com.example.model.PlayerProfile
import com.example.model.ProfileMode
import com.example.model.SaveEnvelope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

enum class AppScreen {
    TITLE,
    CREATE_PROFILE,
    WORLD,
    FESTIVAL_ENDING
}

enum class NotebookTab(val persianTitle: String) {
    MAP("نقشهٔ محله"),
    MISSIONS("مأموریت‌ها"),
    SHOP("ویترین سکه"),
    STORY("داستان محله"),
    PERSONAL_CARE("مراقبت شخصی"),
    SETTINGS("تنظیمات")
}

data class MissionResultBanner(
    val title: String,
    val subtitle: String,
    val coinsAwarded: Int,
    val episodeUnlocked: Int? = null,
    val isFestivalUnlocked: Boolean = false
)

data class GardenRunState(
    val active: Boolean = false,
    val isShortcut: Boolean = false,
    val lane: Int = 1,
    val carryingBasket: Boolean = false,
    val stepIndex: Int = 0, // 0..4 per basket
    val basketsDelivered: Int = 0,
    val totalBaskets: Int = 3,
    val windLaneBlocked: Int = 0,
    val remainingSec: Int = 90,
    val timerSkipped: Boolean = false,
    val feedbackText: String = "اول یک سبد تازه از باغچه بردار و به مشتری برسان!"
)

data class WorkshopGameState(
    val active: Boolean = false,
    val isFloralOrder: Boolean = false,
    val targetPattern: List<Int> = listOf(0, 1, 2, 1),
    val selectedSlots: List<Int> = emptyList(),
    val attempts: Int = 0,
    val feedbackText: String = "الگوی سفارش را با لمس قطعات و بدون عجله بچین."
)

data class MarketGood(
    val id: String,
    val title: String,
    val price: Int,
    val category: String
)

data class MarketGameState(
    val active: Boolean = false,
    val isFestivalOrder: Boolean = false,
    val customerName: String = "مریم بازارچه",
    val customerRequest: String = "یک چیدمان ۳تایی شامل حداقل یک سفال لعاب‌دار و یک عطر بهارنارنج می‌خواهم (بودجه تا ۹۵ سکه).",
    val budgetCap: Int = 95,
    val requiredCategories: Set<String> = setOf("ceramic", "botanical"),
    val goods: List<MarketGood> = defaultMarketGoods(),
    val pickedOptionIds: Set<String> = emptySet(),
    val feedbackText: String = "۳ کالا متناسب با خواسته و بودجهٔ همسایه انتخاب کن — بیش از یک ترکیب درست وجود دارد."
) {
    val selectedTotalCost: Int
        get() = goods.filter { it.id in pickedOptionIds }.sumOf { it.price }
}

fun defaultMarketGoods(): List<MarketGood> = listOf(
    MarketGood("jar", "ظرف سفالی لعاب‌دار", 35, "ceramic"),
    MarketGood("pot", "گلدان فیروزه‌ای دست‌ساز", 45, "ceramic"),
    MarketGood("lantern", "فانوس برنجی کهربایی", 30, "glow"),
    MarketGood("herb", "دستهٔ بهارنارنج باغچه", 20, "botanical"),
    MarketGood("tile", "زیرلیوانی کاشی ایرانی", 25, "craft"),
    MarketGood("mirror_box", "قاب آینهٔ تشریفاتی", 65, "craft")
)

data class CareTableState(
    val active: Boolean = false,
    val jarRotationDeg: Float = 20f,
    val jarRotatedEnough: Boolean = false,
    val jarLidOpen: Boolean = false,
    val careProgress: Float = 0f,
    val lampOn: Boolean = false,
    val completedRun: Boolean = false
)

data class GameUiState(
    val screen: AppScreen = AppScreen.TITLE,
    val saveEnvelope: SaveEnvelope = SaveEnvelope(),
    val configSync: ConfigSyncState,
    val selectedLocation: LocationId = LocationId.HOME,
    val isRaining: Boolean = false,
    val notebookOpen: Boolean = false,
    val notebookTab: NotebookTab = NotebookTab.MAP,
    val gardenRoutePickerOpen: Boolean = false,
    val guideHintDismissed: Boolean = false,
    val guideDialogOpen: Boolean = false,
    val profileSwitcherOpen: Boolean = false,
    val adultGateOpen: Boolean = false,
    val adultGateTargetAction: String? = null,
    val corruptionError: String? = null,
    val corruptionHasBackup: Boolean = false,
    val activeMissionLock: ActiveMissionLock? = null,
    val gardenRun: GardenRunState = GardenRunState(),
    val workshopGame: WorkshopGameState = WorkshopGameState(),
    val marketGame: MarketGameState = MarketGameState(),
    val careTable: CareTableState = CareTableState(),
    val resultBanner: MissionResultBanner? = null,
    val toastMessage: String? = null,
    val recentSuccessGlow: Boolean = false,
    val avatarCelebrateTrigger: Int = 0
) {
    val activeProfile: PlayerProfile?
        get() = saveEnvelope.profiles.firstOrNull { it.profileId == saveEnvelope.activeProfileId }
            ?: saveEnvelope.profiles.firstOrNull()

    val effectiveTheme: String
        get() = if (isRaining) "rain" else configSync.activeConfig.world.theme

    fun toSceneSnapshot(): SceneStateSnapshot {
        val profile = activeProfile
        val cameraMode = when {
            careTable.active -> CameraMode.CARE_TABLE_CLOSEUP
            workshopGame.active -> CameraMode.WORKSHOP_TABLE_CLOSEUP
            gardenRun.active -> CameraMode.GARDEN_RUN
            screen == AppScreen.TITLE -> CameraMode.TITLE_MENU
            else -> CameraMode.NEIGHBORHOOD
        }
        return SceneStateSnapshot(
            cameraMode = cameraMode,
            selectedLocation = selectedLocation,
            worldTheme = configSync.activeConfig.world.theme,
            isRaining = isRaining,
            festivalLit = profile?.festivalCompleted == true || screen == AppScreen.FESTIVAL_ENDING,
            festivalChoiceItemId = profile?.festivalChoiceItemId,
            stallUpgraded = profile?.stallUpgraded == true,
            recentSuccessGlow = recentSuccessGlow,
            ownedItems = profile?.inventory?.toSet() ?: emptySet(),
            avatarStyle = profile?.avatarStyle ?: AvatarStyle.POTTER_TEAL,
            reduceMotion = saveEnvelope.settings.reduceMotion,
            lightGraphics = saveEnvelope.settings.graphicsQuality == GraphicsQuality.LIGHT,
            jarRotationDeg = careTable.jarRotationDeg,
            jarLidOpen = careTable.jarLidOpen,
            careProgress = careTable.careProgress,
            lampOn = careTable.lampOn,
            avatarCelebrateTrigger = avatarCelebrateTrigger,
            gardenLane = gardenRun.lane,
            gardenProgress = gardenRun.stepIndex / 4f,
            gardenShortcut = gardenRun.isShortcut,
            gardenCarryingBasket = gardenRun.carryingBasket,
            gardenDeliveredBaskets = gardenRun.basketsDelivered,
            workshopFilledSlots = workshopGame.selectedSlots.size,
            workshopIsFloral = workshopGame.isFloralOrder
        )
    }
}

class GameViewModel(
    application: Application,
    private val storage: ProfileStorage,
    private val configRepository: ConfigRepository,
    private val soundEngine: SoundEngine
) : AndroidViewModel(application) {

    constructor(application: Application) : this(
        application = application,
        storage = ProfileStorage(application),
        configRepository = ConfigRepository(application),
        soundEngine = SoundEngine()
    )

    private val _uiState = MutableStateFlow(
        GameUiState(configSync = configRepository.loadInitialState())
    )
    val uiState: StateFlow<GameUiState> = _uiState.asStateFlow()

    private var pollingJob: Job? = null
    private var gardenTimerJob: Job? = null

    init {
        loadSavedProfiles()
        refreshRemoteConfigNow()
    }

    private fun loadSavedProfiles() {
        when (val result = storage.load()) {
            is SaveLoadResult.Loaded -> {
                soundEngine.isMuted = result.envelope.settings.muted
                val restoredActive = result.envelope.profiles.firstOrNull { it.profileId == result.envelope.activeProfileId }
                    ?: result.envelope.profiles.firstOrNull()
                _uiState.update {
                    it.copy(
                        saveEnvelope = result.envelope,
                        selectedLocation = restoredActive?.lastLocation ?: LocationId.HOME,
                        corruptionError = null,
                        corruptionHasBackup = false
                    )
                }
            }
            is SaveLoadResult.Corrupted -> {
                _uiState.update {
                    it.copy(
                        corruptionError = result.reason,
                        corruptionHasBackup = result.hasBackup
                    )
                }
            }
        }
    }

    fun recoverSaveFromBackup() {
        val recovered = storage.recoverFromBackup()
        if (recovered != null) {
            soundEngine.isMuted = recovered.settings.muted
            _uiState.update {
                it.copy(
                    saveEnvelope = recovered,
                    corruptionError = null,
                    corruptionHasBackup = false,
                    toastMessage = "فایل ذخیره از نسخهٔ پشتیبان با موفقیت بازیابی شد."
                )
            }
        } else {
            resetCorruptedSave()
        }
    }

    fun resetCorruptedSave() {
        val clean = storage.resetClean()
        _uiState.update {
            it.copy(
                saveEnvelope = clean,
                screen = AppScreen.TITLE,
                corruptionError = null,
                corruptionHasBackup = false,
                toastMessage = "ذخیره‌سازی تازه آماده شد."
            )
        }
    }

    // --- Foreground Remote Config Polling (every 45s while active, plus launch & resume) ---

    fun onForegroundResumed() {
        refreshRemoteConfigNow()
        pollingJob?.cancel()
        pollingJob = viewModelScope.launch {
            while (isActive) {
                delay(45_000L)
                refreshRemoteConfigNow()
            }
        }
    }

    fun onBackgroundPaused() {
        pollingJob?.cancel()
        pollingJob = null
        val env = _uiState.value.saveEnvelope
        if (env.profiles.isNotEmpty() || env.settings != AppSettings()) {
            persistEnvelope(env)
        }
    }

    fun refreshRemoteConfigNow() {
        viewModelScope.launch {
            val state = _uiState.value
            val url = state.saveEnvelope.settings.apiBaseUrl
            val missionActive = state.activeMissionLock != null
            val updated = configRepository.fetchRemoteConfig(url, state.configSync, missionActive)
            _uiState.update { it.copy(configSync = updated) }
        }
    }

    private fun applyPendingConfigIfIdle() {
        _uiState.update { state ->
            val pending = state.configSync.pendingConfig
            if (state.activeMissionLock == null && pending != null) {
                state.copy(
                    configSync = state.configSync.copy(
                        activeConfig = pending,
                        pendingConfig = null,
                        revisionDiagnostic = "نسخهٔ جدید ${pending.revision} بین مأموریت‌ها اعمال شد"
                    ),
                    toastMessage = "تنظیمات جدید محله (نسخه ${pending.revision}) اعمال شد."
                )
            } else state
        }
    }

    // --- Navigation & Profile Management ---

    fun startOrContinueFromTitle() {
        soundEngine.playWoodTap()
        val profile = _uiState.value.activeProfile
        if (profile == null) {
            createStarterProfileAndEnterCourtyard()
        } else {
            _uiState.update {
                it.copy(
                    screen = AppScreen.WORLD,
                    selectedLocation = profile.lastLocation
                )
            }
        }
    }

    private fun createStarterProfileAndEnterCourtyard() {
        val now = System.currentTimeMillis()
        val startingCoins = _uiState.value.configSync.activeConfig.economy.startingCoins
        val newProfileId = UUID.randomUUID().toString()
        val initialLedger = listOf(
            LedgerEntry(
                type = "STARTING_GRANT",
                amount = startingCoins,
                timestampMs = now,
                note = "اعتبار آغاز ورود به شهر کندو",
                refId = "start_$newProfileId"
            )
        )
        val profile = PlayerProfile(
            profileId = newProfileId,
            nickname = "هنرمند شهر کندو",
            mode = ProfileMode.FAMILY,
            avatarStyle = AvatarStyle.POTTER_TEAL,
            coins = startingCoins,
            startingGrantAwarded = true,
            ledger = initialLedger,
            startedAtMs = now,
            lastPlayedAtMs = now,
            earnedTodayDateKey = todayKey(),
            lastLocation = LocationId.HOME
        )
        val env = _uiState.value.saveEnvelope
        val updatedEnv = env.copy(
            activeProfileId = profile.profileId,
            profiles = env.profiles + profile
        )
        persistEnvelope(updatedEnv)
        _uiState.update {
            it.copy(
                saveEnvelope = updatedEnv,
                screen = AppScreen.WORLD,
                selectedLocation = LocationId.HOME,
                profileSwitcherOpen = false
            )
        }
    }

    fun openCreateProfile() {
        soundEngine.playWoodTap()
        _uiState.update { it.copy(screen = AppScreen.CREATE_PROFILE, profileSwitcherOpen = false) }
    }

    fun returnToTitle() {
        soundEngine.playWoodTap()
        cancelActiveMiniGames()
        _uiState.update {
            it.copy(
                screen = AppScreen.TITLE,
                notebookOpen = false,
                resultBanner = null
            )
        }
    }

    fun createProfile(nicknameRaw: String, mode: ProfileMode, avatarStyle: AvatarStyle): PlayerProfile {
        val nickname = nicknameRaw.trim().ifEmpty {
            if (mode == ProfileMode.FAMILY) "هنرمند کوچک" else "همسایهٔ کندو"
        }.take(20)
        val now = System.currentTimeMillis()
        val startingCoins = _uiState.value.configSync.activeConfig.economy.startingCoins
        val newProfileId = UUID.randomUUID().toString()
        val initialLedger = listOf(
            LedgerEntry(
                type = "STARTING_GRANT",
                amount = startingCoins,
                timestampMs = now,
                note = "اعتبار آغاز ورود به شهر کندو",
                refId = "start_$newProfileId"
            )
        )
        val profile = PlayerProfile(
            profileId = newProfileId,
            nickname = nickname,
            mode = mode,
            avatarStyle = avatarStyle,
            coins = startingCoins,
            startingGrantAwarded = true,
            ledger = initialLedger,
            startedAtMs = now,
            lastPlayedAtMs = now,
            earnedTodayDateKey = todayKey(),
            lastLocation = LocationId.GARDEN
        )
        val env = _uiState.value.saveEnvelope
        val updatedEnv = env.copy(
            activeProfileId = profile.profileId,
            profiles = env.profiles + profile
        )
        persistEnvelope(updatedEnv)
        soundEngine.playCoinReward()
        _uiState.update {
            it.copy(
                saveEnvelope = updatedEnv,
                screen = AppScreen.WORLD,
                selectedLocation = LocationId.GARDEN,
                profileSwitcherOpen = false,
                toastMessage = "خوش آمدی $nickname! با $startingCoins سکه و مسیر روشن باغچه شروع می‌کنی."
            )
        }
        return profile
    }

    fun selectProfile(profileId: String) {
        val env = _uiState.value.saveEnvelope
        val target = env.profiles.firstOrNull { it.profileId == profileId } ?: return
        val current = _uiState.value.activeProfile
        // Switching out of a child/family profile to an adult profile requires Adult Gate!
        if (current?.mode == ProfileMode.FAMILY && target.mode == ProfileMode.ADULT) {
            _uiState.update {
                it.copy(
                    profileSwitcherOpen = false,
                    adultGateOpen = true,
                    adultGateTargetAction = "SWITCH_PROFILE:$profileId"
                )
            }
            return
        }
        applyProfileSwitch(profileId)
    }

    private fun applyProfileSwitch(profileId: String) {
        val env = _uiState.value.saveEnvelope
        val updatedEnv = env.copy(activeProfileId = profileId)
        persistEnvelope(updatedEnv)
        cancelActiveMiniGames()
        soundEngine.playWoodTap()
        val switchedProfile = updatedEnv.profiles.firstOrNull { it.profileId == profileId }
        _uiState.update {
            it.copy(
                saveEnvelope = updatedEnv,
                profileSwitcherOpen = false,
                screen = AppScreen.WORLD,
                selectedLocation = switchedProfile?.lastLocation ?: LocationId.HOME,
                notebookOpen = false
            )
        }
    }

    fun requestAdultSettingsAccess() {
        val current = _uiState.value.activeProfile
        if (current?.mode == ProfileMode.FAMILY) {
            _uiState.update {
                it.copy(
                    adultGateOpen = true,
                    adultGateTargetAction = "OPEN_ADULT_SETTINGS"
                )
            }
        } else {
            openNotebook(NotebookTab.SETTINGS)
        }
    }

    fun onAdultGatePassed() {
        val action = _uiState.value.adultGateTargetAction
        _uiState.update { it.copy(adultGateOpen = false, adultGateTargetAction = null) }
        when {
            action == null -> Unit
            action.startsWith("SWITCH_PROFILE:") -> {
                applyProfileSwitch(action.removePrefix("SWITCH_PROFILE:"))
            }
            action == "OPEN_ADULT_SETTINGS" -> {
                openNotebook(NotebookTab.SETTINGS)
            }
            action == "CREATE_NEW_PROFILE" -> {
                openCreateProfile()
            }
        }
    }

    fun dismissAdultGate() {
        _uiState.update { it.copy(adultGateOpen = false, adultGateTargetAction = null) }
    }

    // --- World Interaction, Location Picking & Weather ---

    fun selectLocation(location: LocationId) {
        soundEngine.playWoodTap()
        _uiState.update { state ->
            val p = state.activeProfile
            val nextTut = if (p != null && p.tutorialStep == 0 && location == LocationId.GARDEN) 1 else p?.tutorialStep ?: 0
            val updatedEnv = if (p != null && (nextTut != p.tutorialStep || p.lastLocation != location)) {
                replaceProfile(
                    state.saveEnvelope,
                    p.copy(
                        tutorialStep = nextTut,
                        lastLocation = location,
                        lastPlayedAtMs = System.currentTimeMillis()
                    )
                )
            } else state.saveEnvelope
            if (updatedEnv !== state.saveEnvelope) persistEnvelope(updatedEnv)
            state.copy(
                saveEnvelope = updatedEnv,
                selectedLocation = location
            )
        }
    }

    fun toggleRainEvent() {
        soundEngine.playGlassChime()
        _uiState.update { state ->
            val nextRain = !state.isRaining
            state.copy(
                isRaining = nextRain,
                toastMessage = if (nextRain) {
                    "باران محله شروع شد! مسیر کوتاه باغ بسته است اما سفارش گل و بازار پاداش بیشتری دارند."
                } else {
                    "هوا دوباره آفتابی و کهربایی شد؛ همهٔ مسیرهای باغ باز هستند."
                }
            )
        }
    }

    fun openNotebook(tab: NotebookTab = NotebookTab.MISSIONS) {
        soundEngine.playWoodTap()
        val safeTab = if (tab == NotebookTab.PERSONAL_CARE && _uiState.value.activeProfile?.mode != ProfileMode.ADULT) {
            NotebookTab.MISSIONS
        } else tab
        _uiState.update { it.copy(notebookOpen = true, notebookTab = safeTab) }
    }

    fun closeNotebook() {
        _uiState.update { it.copy(notebookOpen = false) }
    }

    fun setGuideOpen(open: Boolean) {
        _uiState.update { it.copy(guideDialogOpen = open) }
    }

    fun setProfileSwitcherOpen(open: Boolean) {
        _uiState.update { it.copy(profileSwitcherOpen = open) }
    }

    fun openGardenRoutePicker() {
        soundEngine.playWoodTap()
        _uiState.update { it.copy(gardenRoutePickerOpen = true, selectedLocation = LocationId.GARDEN) }
    }

    fun closeGardenRoutePicker() {
        _uiState.update { it.copy(gardenRoutePickerOpen = false) }
    }

    fun dismissGuideHint() {
        _uiState.update { it.copy(guideHintDismissed = true) }
    }

    fun clearToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    fun dismissResultBanner() {
        val banner = _uiState.value.resultBanner
        _uiState.update { it.copy(resultBanner = null, recentSuccessGlow = false) }
        if (banner?.isFestivalUnlocked == true) {
            _uiState.update { it.copy(screen = AppScreen.FESTIVAL_ENDING) }
        }
        applyPendingConfigIfIdle()
    }

    // --- Weighted Mission Suggestions (prioritizes less-recently-played types) ---

    fun getOrderedMissions(): List<MissionConfig> {
        val state = _uiState.value
        val recent = state.activeProfile?.recentMissionHistory ?: emptyList()
        return state.configSync.activeConfig.missions
            .filter { it.enabled }
            .sortedBy { mission ->
                val lastIdx = recent.lastIndexOf(mission.type)
                if (lastIdx == -1) -1 else lastIdx
            }
    }

    fun computeVariantReward(mission: MissionConfig, variant: MissionVariant): Int {
        val rainBonus = if (_uiState.value.isRaining && variant.boostedInRain) 25 else 0
        return mission.reward + variant.bonusReward + rainBonus
    }

    // --- Starting Missions (Locks reward & revision at start!) ---

    fun startMission(variant: MissionVariant): Boolean {
        val state = _uiState.value
        if (variant.blockedInRain && state.isRaining) {
            _uiState.update {
                it.copy(toastMessage = "به خاطر باران مسیر کوتاه باغ لغزنده و بسته است؛ مسیر امن را انتخاب کن!")
            }
            return false
        }
        val missionCfg = state.configSync.activeConfig.missions.firstOrNull {
            it.enabled && it.type == variant.missionType
        } ?: return false

        val lockedReward = computeVariantReward(missionCfg, variant)
        val lock = ActiveMissionLock(
            runId = UUID.randomUUID().toString(),
            missionId = missionCfg.id,
            missionType = missionCfg.type,
            variantKey = variant.key,
            startedAtMs = System.currentTimeMillis(),
            lockedReward = lockedReward,
            lockedDurationSec = missionCfg.durationSec,
            configRevisionAtStart = state.configSync.activeConfig.revision
        )

        soundEngine.playMarketBell()

        when (variant.missionType) {
            "garden" -> {
                _uiState.update {
                    it.copy(
                        notebookOpen = false,
                        gardenRoutePickerOpen = false,
                        selectedLocation = LocationId.GARDEN,
                        activeMissionLock = lock,
                        gardenRun = GardenRunState(
                            active = true,
                            isShortcut = variant == MissionVariant.GARDEN_SHORTCUT,
                            lane = 1,
                            carryingBasket = false,
                            stepIndex = 0,
                            basketsDelivered = 0,
                            totalBaskets = 3,
                            windLaneBlocked = if (variant == MissionVariant.GARDEN_SHORTCUT) 0 else -1,
                            remainingSec = missionCfg.durationSec,
                            timerSkipped = it.activeProfile?.mode == ProfileMode.FAMILY && variant.untimed,
                            feedbackText = if (variant == MissionVariant.GARDEN_SHORTCUT) {
                                "سبد اول را بردار و با عبور از باد تند پل چوبی به مشتری برسان!"
                            } else {
                                "سبد اول را از باغچه بردار و از مسیر امن سنگ‌فرش به مشتری برسان."
                            }
                        )
                    )
                }
                startGardenTimerIfNeeded()
            }
            "workshop" -> {
                val isFloral = variant == MissionVariant.WORKSHOP_FLORAL_POTS
                val pattern = if (isFloral) listOf(2, 3, 0, 3) else listOf(0, 1, 0, 2)
                _uiState.update {
                    it.copy(
                        notebookOpen = false,
                        gardenRoutePickerOpen = false,
                        selectedLocation = LocationId.WORKSHOP,
                        activeMissionLock = lock,
                        workshopGame = WorkshopGameState(
                            active = true,
                            isFloralOrder = isFloral,
                            targetPattern = pattern,
                            selectedSlots = emptyList(),
                            attempts = 0,
                            feedbackText = if (isFloral) {
                                "سفارش گلدان‌های گل‌دار: ۴ قطعه را مطابق الگو بچین."
                            } else {
                                "سفارش کاشی فیروزه‌ای: ۴ قطعه را دقیق مطابق الگو بچین."
                            }
                        )
                    )
                }
            }
            "market" -> {
                val isFest = variant == MissionVariant.MARKET_FESTIVAL
                val upgraded = state.activeProfile?.stallUpgraded == true
                val customer = when {
                    isFest -> "استاد نادر (بازرس جشنواره)"
                    upgraded -> "سارا باغبان (مشتری ویژه)"
                    else -> "مریم بازارچه"
                }
                val budgetCap = when {
                    isFest -> 115
                    upgraded -> 105
                    else -> 95
                }
                val request = if (isFest) {
                    "برای شب جشنواره ۳ کالا شامل حداقل یک فانوس روشن و یک سفال لعاب‌دار می‌خواهم (سقف بودجه $budgetCap سکه)."
                } else {
                    "یک چیدمان ۳تایی شامل حداقل یک سفال لعاب‌دار و یک عطر بهارنارنج برای عصرانه می‌خواهم (سقف بودجه $budgetCap سکه)."
                }
                val reqCats = if (isFest) setOf("glow", "ceramic") else setOf("ceramic", "botanical")
                _uiState.update {
                    it.copy(
                        notebookOpen = false,
                        gardenRoutePickerOpen = false,
                        selectedLocation = LocationId.MARKET,
                        activeMissionLock = lock,
                        marketGame = MarketGameState(
                            active = true,
                            isFestivalOrder = isFest,
                            customerName = customer,
                            customerRequest = request,
                            budgetCap = budgetCap,
                            requiredCategories = reqCats,
                            goods = defaultMarketGoods(),
                            pickedOptionIds = emptySet(),
                            feedbackText = "۳ کالا برای $customer بچین؛ چند ترکیب درست در محدودهٔ بودجه پذیرفته می‌شود."
                        )
                    )
                }
            }
            "routine" -> {
                _uiState.update {
                    it.copy(
                        notebookOpen = false,
                        gardenRoutePickerOpen = false,
                        selectedLocation = LocationId.HOME,
                        activeMissionLock = lock,
                        careTable = CareTableState(
                            active = true,
                            jarRotationDeg = 18f,
                            jarRotatedEnough = false,
                            jarLidOpen = false,
                            careProgress = 0f,
                            lampOn = false,
                            completedRun = false
                        )
                    )
                }
            }
        }
        return true
    }

    fun openCareTableFreeExplore() {
        val routineMission = _uiState.value.configSync.activeConfig.missions.firstOrNull {
            it.enabled && it.type == "routine"
        }
        if (routineMission != null) {
            startMission(MissionVariant.ROUTINE_CARE_TABLE)
        } else {
            _uiState.update {
                it.copy(
                    selectedLocation = LocationId.HOME,
                    careTable = CareTableState(active = true)
                )
            }
        }
    }

    fun cancelActiveMiniGames() {
        gardenTimerJob?.cancel()
        gardenTimerJob = null
        _uiState.update {
            it.copy(
                activeMissionLock = null,
                gardenRun = GardenRunState(),
                workshopGame = WorkshopGameState(),
                marketGame = MarketGameState(),
                careTable = CareTableState()
            )
        }
        applyPendingConfigIfIdle()
    }

    // --- Garden Mini-Game Mechanics ---

    private fun startGardenTimerIfNeeded() {
        gardenTimerJob?.cancel()
        val g = _uiState.value.gardenRun
        if (!g.active || g.timerSkipped || !g.isShortcut) return
        gardenTimerJob = viewModelScope.launch {
            while (isActive) {
                delay(1000L)
                val curr = _uiState.value.gardenRun
                if (!curr.active || curr.timerSkipped) break
                val nextSec = curr.remainingSec - 1
                if (nextSec <= 0) {
                    _uiState.update {
                        it.copy(
                            gardenRun = curr.copy(
                                remainingSec = 0,
                                feedbackText = "زمان این تلاش تمام شد — می‌توانی بدون جریمه دوباره امتحان کنی!"
                            )
                        )
                    }
                    break
                } else {
                    _uiState.update { it.copy(gardenRun = curr.copy(remainingSec = nextSec)) }
                }
            }
        }
    }

    fun skipGardenTimer() {
        gardenTimerJob?.cancel()
        _uiState.update {
            it.copy(
                gardenRun = it.gardenRun.copy(
                    timerSkipped = true,
                    feedbackText = "تایمر کنار گذاشته شد؛ با آرامش سبدها را برسان!"
                )
            )
        }
    }

    fun steerGardenLane(lane: Int) {
        soundEngine.playWoodTap()
        _uiState.update { state ->
            val g = state.gardenRun
            if (!g.active) return@update state
            state.copy(gardenRun = g.copy(lane = lane.coerceIn(0, 2)))
        }
    }

    fun advanceGardenStep() {
        val state = _uiState.value
        val g = state.gardenRun
        if (!g.active) return

        // Step 0: Pick up the fresh woven basket from the garden first!
        if (!g.carryingBasket) {
            soundEngine.playGlassChime()
            _uiState.update {
                it.copy(
                    gardenRun = g.copy(
                        carryingBasket = true,
                        stepIndex = 0,
                        feedbackText = "سبد ${g.basketsDelivered + 1} را برداشتی! حالا به سمت مشتری حرکت کن."
                    )
                )
            }
            return
        }

        // On Shortcut path, stepping into a wind-gust lane nudges the player to switch lanes!
        if (g.isShortcut && g.lane == g.windLaneBlocked) {
            soundEngine.playWoodTap()
            _uiState.update {
                it.copy(
                    gardenRun = g.copy(
                        feedbackText = "باد تند این خط را بسته! اول به مسیر آزاد برو و بعد قدم بردار."
                    )
                )
            }
            return
        }

        soundEngine.playWoodTap()
        val nextStep = g.stepIndex + 1
        if (nextStep >= 4) {
            val nextDelivered = g.basketsDelivered + 1
            if (nextDelivered >= g.totalBaskets) {
                gardenTimerJob?.cancel()
                val lock = state.activeMissionLock
                _uiState.update { it.copy(gardenRun = GardenRunState()) }
                if (lock != null) {
                    completeMissionRun(lock, "هر ۳ سبد باغچه با سلامت به دست مشتری رسید!")
                }
            } else {
                soundEngine.playGlassChime()
                val nextWind = if (g.isShortcut) (g.windLaneBlocked + 1) % 3 else -1
                _uiState.update {
                    it.copy(
                        gardenRun = g.copy(
                            carryingBasket = false,
                            stepIndex = 0,
                            basketsDelivered = nextDelivered,
                            windLaneBlocked = nextWind,
                            feedbackText = "سبد $nextDelivered تحویل داده شد! حالا سبد بعدی را بردار."
                        )
                    )
                }
            }
        } else {
            val nextWind = if (g.isShortcut) (g.windLaneBlocked + 2) % 3 else -1
            _uiState.update {
                it.copy(
                    gardenRun = g.copy(
                        stepIndex = nextStep,
                        windLaneBlocked = nextWind,
                        feedbackText = "قدم $nextStep از ۴ در مسیر تحویل سبد ${g.basketsDelivered + 1}"
                    )
                )
            }
        }
    }

    // --- Workshop Mini-Game Mechanics (Rewards accuracy, never rush) ---

    fun pickWorkshopPiece(pieceCode: Int) {
        val state = _uiState.value
        val w = state.workshopGame
        if (!w.active) return
        val nextIdx = w.selectedSlots.size
        if (nextIdx >= w.targetPattern.size) return

        if (w.targetPattern[nextIdx] == pieceCode) {
            soundEngine.playGlassChime()
            val updated = w.selectedSlots + pieceCode
            if (updated.size == w.targetPattern.size) {
                val lock = state.activeMissionLock
                _uiState.update { it.copy(workshopGame = WorkshopGameState()) }
                if (lock != null) {
                    completeMissionRun(lock, "سفارش کارگاه با دقت و ظرافت کامل تحویل شد!")
                }
            } else {
                _uiState.update {
                    it.copy(
                        workshopGame = w.copy(
                            selectedSlots = updated,
                            feedbackText = "دقیق بود! قطعهٔ ${updated.size + 1} از ${w.targetPattern.size} را بگذار."
                        )
                    )
                }
            }
        } else {
            soundEngine.playWoodTap()
            _uiState.update {
                it.copy(
                    workshopGame = w.copy(
                        attempts = w.attempts + 1,
                        feedbackText = "این قطعه با الگوی سفارش یکی نیست؛ با آرامش دوباره نگاه کن."
                    )
                )
            }
        }
    }

    // --- Market Showcase Mini-Game Mechanics ---

    fun toggleMarketOption(optionId: String) {
        soundEngine.playWoodTap()
        _uiState.update { state ->
            val m = state.marketGame
            if (!m.active) return@update state
            val nextSet = if (optionId in m.pickedOptionIds) {
                m.pickedOptionIds - optionId
            } else if (m.pickedOptionIds.size < 3) {
                m.pickedOptionIds + optionId
            } else m.pickedOptionIds
            state.copy(marketGame = m.copy(pickedOptionIds = nextSet))
        }
    }

    fun submitMarketOrder() {
        val state = _uiState.value
        val m = state.marketGame
        if (!m.active || m.pickedOptionIds.size != 3) return
        val pickedGoods = m.goods.filter { it.id in m.pickedOptionIds }
        val totalCost = pickedGoods.sumOf { it.price }
        if (totalCost > m.budgetCap) {
            soundEngine.playWoodTap()
            _uiState.update {
                it.copy(
                    marketGame = m.copy(
                        feedbackText = "مجموع سبد ($totalCost سکه) از سقف بودجهٔ ${m.budgetCap} سکه‌ای مشتری بیشتر شد؛ کالای سبک‌تری جایگزین کن."
                    )
                )
            }
            return
        }
        val coveredCategories = pickedGoods.map { it.category }.toSet()
        val missing = m.requiredCategories - coveredCategories
        if (missing.isEmpty()) {
            val savedCoins = m.budgetCap - totalCost
            val namesSummary = pickedGoods.joinToString(" + ") { it.title }
            val savingNote = if (savedCoins > 0) " و $savedCoins سکه هم برایش صرفه‌جویی شد" else " و دقیقاً با بودجه هماهنگ بود"
            val lock = state.activeMissionLock
            _uiState.update { it.copy(marketGame = MarketGameState()) }
            if (lock != null) {
                completeMissionRun(
                    lock,
                    "${m.customerName} از ترکیب «$namesSummary» (جمع $totalCost سکه$savingNote) بسیار راضی شد!"
                )
            }
        } else {
            val missingHint = when (missing.first()) {
                "ceramic" -> "حداقل یک سفال لعاب‌دار (ظرف یا گلدان)"
                "botanical" -> "دستهٔ بهارنارنج باغچه"
                "glow" -> "فانوس برنجی کهربایی"
                else -> "کالای هماهنگ با سفارش"
            }
            soundEngine.playWoodTap()
            _uiState.update {
                it.copy(
                    marketGame = m.copy(
                        feedbackText = "بودجه مناسب است اما هنوز $missingHint در ترکیب سه‌تایی تو نیست."
                    )
                )
            }
        }
    }

    // --- Interactive 3D Care Table Gestures ---

    fun onJarRotated(deltaDeg: Float) {
        _uiState.update { state ->
            val c = state.careTable
            if (!c.active) return@update state
            val nextRot = (c.jarRotationDeg + deltaDeg) % 360f
            state.copy(
                careTable = c.copy(
                    jarRotationDeg = nextRot,
                    jarRotatedEnough = true
                )
            )
        }
    }

    fun onJarLidToggled() {
        soundEngine.playGlassChime()
        _uiState.update { state ->
            val c = state.careTable
            if (!c.active) return@update state
            state.copy(careTable = c.copy(jarLidOpen = !c.jarLidOpen))
        }
    }

    fun onCareSwiped(deltaProgress: Float) {
        val state = _uiState.value
        val c = state.careTable
        if (!c.active || !c.jarLidOpen || c.completedRun) return
        val next = (c.careProgress + deltaProgress).coerceIn(0f, 1f)
        if (next >= 1f) {
            soundEngine.playCoinReward()
            val lock = state.activeMissionLock
            _uiState.update {
                it.copy(
                    careTable = c.copy(
                        careProgress = 1f,
                        lampOn = true,
                        completedRun = true
                    ),
                    avatarCelebrateTrigger = it.avatarCelebrateTrigger + 1
                )
            }
            if (lock != null) {
                completeMissionRun(lock, "چراغ میز روشن شد و روتین آواتار با موفقیت انجام شد!")
            }
        } else {
            _uiState.update { it.copy(careTable = c.copy(careProgress = next)) }
        }
    }

    // --- Idempotent Reward Settlement, Economy & Episode Progression ---

    fun completeMissionRun(lock: ActiveMissionLock, summaryMessage: String): Int {
        val state = _uiState.value
        val profile = state.activeProfile ?: return 0

        // Idempotency guard: never reward the same runId twice!
        if (profile.completedMissions.any { it.runId == lock.runId } ||
            profile.ledger.any { it.refId == lock.runId }) {
            return 0
        }

        val today = todayKey()
        val earnedSoFarToday = if (profile.earnedTodayDateKey == today) profile.earnedTodayCoins else 0
        val cap = state.configSync.activeConfig.economy.dailyEarnCap
        val remainingCap = (cap - earnedSoFarToday).coerceAtLeast(0)
        val awarded = lock.lockedReward.coerceAtMost(remainingCap)
        val now = System.currentTimeMillis()

        val record = CompletedMissionRecord(
            runId = lock.runId,
            missionId = lock.missionId,
            missionType = lock.missionType,
            variantKey = lock.variantKey,
            startedAtMs = lock.startedAtMs,
            endedAtMs = now,
            lockedReward = lock.lockedReward,
            awardedAmount = awarded
        )

        val newLedger = if (awarded > 0) {
            profile.ledger + LedgerEntry(
                type = "MISSION_REWARD",
                amount = awarded,
                timestampMs = now,
                note = "پاداش ${lock.missionType} (نسخه ${lock.configRevisionAtStart})",
                refId = lock.runId
            )
        } else profile.ledger

        val nextHistory = (profile.recentMissionHistory + lock.missionType).takeLast(8)
        val nextTutorial = if (profile.tutorialStep < 2 && lock.missionType == "garden") 2 else profile.tutorialStep

        var updatedProfile = profile.copy(
            coins = profile.coins + awarded,
            ledger = newLedger,
            completedMissions = profile.completedMissions + record,
            recentMissionHistory = nextHistory,
            tutorialStep = nextTutorial,
            lastPlayedAtMs = now,
            earnedTodayDateKey = today,
            earnedTodayCoins = earnedSoFarToday + awarded
        )

        val (epProfile, epUnlocked, festUnlocked) = evaluateEpisodeProgression(updatedProfile)
        updatedProfile = epProfile

        val updatedEnv = replaceProfile(state.saveEnvelope, updatedProfile)
        persistEnvelope(updatedEnv)

        if (festUnlocked) {
            soundEngine.playFestivalFanfare()
        } else {
            soundEngine.playCoinReward()
        }

        val capNotice = if (awarded < lock.lockedReward) {
            "$summaryMessage (سقف سکهٔ روزانه پر شده، اما پیشرفت داستانی ثبت شد!)"
        } else summaryMessage

        _uiState.update {
            it.copy(
                saveEnvelope = updatedEnv,
                activeMissionLock = null,
                recentSuccessGlow = true,
                avatarCelebrateTrigger = it.avatarCelebrateTrigger + 1,
                resultBanner = MissionResultBanner(
                    title = if (festUnlocked) "جشنوارهٔ شهر کندو روشن شد!" else "کار با موفقیت انجام شد",
                    subtitle = capNotice,
                    coinsAwarded = awarded,
                    episodeUnlocked = epUnlocked,
                    isFestivalUnlocked = festUnlocked
                )
            )
        }
        return awarded
    }

    // --- Virtual Shop Purchase & Festival Stall Choice ---

    fun purchaseItem(item: ItemConfig): Boolean {
        val state = _uiState.value
        val profile = state.activeProfile ?: return false
        if (item.id in profile.inventory) {
            _uiState.update { it.copy(toastMessage = "این آیتم از قبل در کیف تو موجود است.") }
            return false
        }
        if (profile.coins < item.cost) {
            _uiState.update { it.copy(toastMessage = "سکهٔ کافی نداری؛ با یک شیفت باغ یا کارگاه سکه جمع کن!") }
            return false
        }

        val now = System.currentTimeMillis()
        val entry = LedgerEntry(
            type = "ITEM_PURCHASE",
            amount = -item.cost,
            timestampMs = now,
            note = "خرید مجازی ${item.title}",
            refId = "buy_${item.id}"
        )

        var updatedProfile = profile.copy(
            coins = profile.coins - item.cost,
            inventory = profile.inventory + item.id,
            ledger = profile.ledger + entry,
            tutorialStep = if (item.id == "starter_jar" && profile.tutorialStep < 3) 3 else profile.tutorialStep,
            lastPlayedAtMs = now
        )
        val (epProfile, epUnlocked, festUnlocked) = evaluateEpisodeProgression(updatedProfile)
        updatedProfile = epProfile

        val updatedEnv = replaceProfile(state.saveEnvelope, updatedProfile)
        persistEnvelope(updatedEnv)
        soundEngine.playGlassChime()

        _uiState.update {
            it.copy(
                saveEnvelope = updatedEnv,
                toastMessage = "«${item.title}» خریداری و روی میز و محله چیده شد!",
                avatarCelebrateTrigger = it.avatarCelebrateTrigger + 1,
                resultBanner = if (epUnlocked != null || festUnlocked) {
                    MissionResultBanner(
                        title = if (festUnlocked) "جشنوارهٔ شهر کندو آماده است!" else "فصلک $epUnlocked باز شد!",
                        subtitle = "چیدمان تازه‌ات محله را یک قدم به جشنواره نزدیک‌تر کرد.",
                        coinsAwarded = 0,
                        episodeUnlocked = epUnlocked,
                        isFestivalUnlocked = festUnlocked
                    )
                } else it.resultBanner
            )
        }
        return true
    }

    fun chooseFestivalItem(itemId: String) {
        val state = _uiState.value
        val profile = state.activeProfile ?: return
        if (itemId !in profile.inventory) return

        var updated = profile.copy(
            festivalChoiceItemId = itemId,
            lastPlayedAtMs = System.currentTimeMillis()
        )
        val (epProfile, epUnlocked, festUnlocked) = evaluateEpisodeProgression(updated)
        updated = epProfile

        val updatedEnv = replaceProfile(state.saveEnvelope, updated)
        persistEnvelope(updatedEnv)
        soundEngine.playMarketBell()
        _uiState.update {
            it.copy(
                saveEnvelope = updatedEnv,
                toastMessage = "آیتم ویژهٔ جشنواره برای غرفهٔ تو کنار گذاشته شد!",
                resultBanner = if (epUnlocked != null || festUnlocked) {
                    MissionResultBanner(
                        title = if (festUnlocked) "جشنوارهٔ شهر کندو روشن شد!" else "فصلک $epUnlocked باز شد!",
                        subtitle = "مجوز غرفه آماده شد! حالا وقت روشن کردن فانوس‌های بازار است.",
                        coinsAwarded = 0,
                        episodeUnlocked = epUnlocked,
                        isFestivalUnlocked = festUnlocked
                    )
                } else it.resultBanner
            )
        }
    }

    fun upgradeMarketStall(): Boolean {
        val state = _uiState.value
        val profile = state.activeProfile ?: return false
        if (profile.stallUpgraded) return false
        val cost = 55
        if (profile.coins < cost) {
            _uiState.update { it.copy(toastMessage = "برای ارتقای غرفه به $cost سکه نیاز است.") }
            return false
        }
        val now = System.currentTimeMillis()
        val updated = profile.copy(
            coins = profile.coins - cost,
            stallUpgraded = true,
            ledger = profile.ledger + LedgerEntry(
                type = "STALL_UPGRADE",
                amount = -cost,
                timestampMs = now,
                note = "ارتقای غرفهٔ بازار و باز شدن سفارش سارا باغبان",
                refId = "upgrade_stall"
            ),
            lastPlayedAtMs = now
        )
        val updatedEnv = replaceProfile(state.saveEnvelope, updated)
        persistEnvelope(updatedEnv)
        soundEngine.playMarketBell()
        _uiState.update {
            it.copy(
                saveEnvelope = updatedEnv,
                toastMessage = "غرفهٔ بازار ارتقا یافت! شخصیت «سارا باغبان» و سفارش تازه باز شد."
            )
        }
        return true
    }

    /**
     * Evaluates the 3 connected story episodes cleanly:
     * - Episode 1 -> 2: Complete >= 1 work mission + own starter_jar + complete >= 1 routine on care table.
     * - Episode 2 -> 3: Complete >= 2 distinct work types (e.g. workshop + garden/market) + choose a festival showcase item.
     * - Episode 3 -> Festival Ending: Complete >= 1 market order while in Episode 3 (or total >= 4 completed missions incl. market & routine).
     */
    private fun evaluateEpisodeProgression(profile: PlayerProfile): Triple<PlayerProfile, Int?, Boolean> {
        var ep = profile.episode
        var fest = profile.festivalCompleted
        var unlockedEp: Int? = null
        var unlockedFest = false

        val hasWork = profile.completedMissions.any { it.missionType != "routine" }
        val hasJar = "starter_jar" in profile.inventory
        val hasRoutine = profile.completedMissions.any { it.missionType == "routine" }

        if (ep == 1 && hasWork && hasJar && hasRoutine) {
            ep = 2
            unlockedEp = 2
        }

        val distinctWorkTypes = profile.completedMissions
            .filter { it.missionType != "routine" }
            .map { it.missionType }
            .toSet()
        val hasFestivalChoice = profile.festivalChoiceItemId != null

        if (ep == 2 && distinctWorkTypes.size >= 2 && hasFestivalChoice) {
            ep = 3
            unlockedEp = 3
        }

        val hasMarket = profile.completedMissions.any { it.missionType == "market" }
        val totalDone = profile.completedMissions.size
        if (ep == 3 && !fest && hasMarket && totalDone >= 4) {
            fest = true
            unlockedFest = true
        }

        val nextTut = if (ep >= 2) 4 else profile.tutorialStep
        return Triple(
            profile.copy(episode = ep, festivalCompleted = fest, tutorialStep = nextTut),
            unlockedEp,
            unlockedFest
        )
    }

    fun continueAfterFestival() {
        soundEngine.playWoodTap()
        _uiState.update { it.copy(screen = AppScreen.WORLD, selectedLocation = LocationId.MARKET) }
    }

    fun replaySeasonKeepProfile() {
        val state = _uiState.value
        val profile = state.activeProfile ?: return
        val startCoins = state.configSync.activeConfig.economy.startingCoins
        val now = System.currentTimeMillis()
        val resetProfile = profile.copy(
            coins = startCoins,
            inventory = emptyList(),
            completedMissions = emptyList(),
            episode = 1,
            festivalCompleted = false,
            festivalChoiceItemId = null,
            stallUpgraded = false,
            tutorialStep = 0,
            recentMissionHistory = emptyList(),
            ledger = profile.ledger + LedgerEntry(
                type = "SEASON_REPLAY",
                amount = 0,
                timestampMs = now,
                note = "شروع دوبارهٔ فصل شهر کندو",
                refId = "replay_$now"
            ),
            lastPlayedAtMs = now
        )
        val updatedEnv = replaceProfile(state.saveEnvelope, resetProfile)
        persistEnvelope(updatedEnv)
        soundEngine.playMarketBell()
        _uiState.update {
            it.copy(
                saveEnvelope = updatedEnv,
                screen = AppScreen.WORLD,
                selectedLocation = LocationId.HOME,
                resultBanner = null,
                toastMessage = "فصل تازه با $startCoins سکه آغاز شد!"
            )
        }
    }

    // --- Adult Optional Non-Commercial "Personal Care" Section ---

    fun updateAdultPersonalCare(note: AdultPersonalCareNote) {
        val state = _uiState.value
        val profile = state.activeProfile ?: return
        if (profile.mode != ProfileMode.ADULT) return
        val updated = profile.copy(personalCareNote = note, lastPlayedAtMs = System.currentTimeMillis())
        val updatedEnv = replaceProfile(state.saveEnvelope, updated)
        persistEnvelope(updatedEnv)
        soundEngine.playGlassChime()
        _uiState.update {
            it.copy(
                saveEnvelope = updatedEnv,
                toastMessage = "برنامهٔ مراقبت شخصی ذخیره شد."
            )
        }
    }

    // --- Settings Updates ---

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val env = _uiState.value.saveEnvelope
        val nextSettings = transform(env.settings)
        soundEngine.isMuted = nextSettings.muted
        val updatedEnv = env.copy(settings = nextSettings)
        persistEnvelope(updatedEnv)
        _uiState.update { it.copy(saveEnvelope = updatedEnv) }
    }

    fun saveApiBaseUrlAndSync(url: String) {
        updateSettings { it.copy(apiBaseUrl = url.trim()) }
        refreshRemoteConfigNow()
    }

    // --- Helpers ---

    private fun replaceProfile(env: SaveEnvelope, updated: PlayerProfile): SaveEnvelope {
        val list = env.profiles.map { if (it.profileId == updated.profileId) updated else it }
        return env.copy(profiles = list)
    }

    private fun persistEnvelope(envelope: SaveEnvelope) {
        storage.save(envelope)
    }

    override fun onCleared() {
        pollingJob?.cancel()
        gardenTimerJob?.cancel()
        val env = _uiState.value.saveEnvelope
        if (env.profiles.isNotEmpty() || env.settings != AppSettings()) {
            runCatching { storage.save(env) }
        }
        super.onCleared()
    }

    private fun todayKey(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
}
