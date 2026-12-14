package com.example

import android.app.Application
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ApplicationProvider
import com.example.audio.SoundEngine
import com.example.data.ConfigRepository
import com.example.data.ProfileStorage
import com.example.data.SaveLoadResult
import com.example.model.AvatarStyle
import com.example.model.ConfigSource
import com.example.model.LocationId
import com.example.model.MissionVariant
import com.example.model.ProfileMode
import com.example.ui.theme.fa
import com.example.viewmodel.AppScreen
import com.example.viewmodel.GameViewModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ShahrKandooEndToEndTest {

    private lateinit var app: Application
    private lateinit var storage: ProfileStorage
    private lateinit var configRepo: ConfigRepository
    private lateinit var mutedAudio: SoundEngine

    @Before
    fun setup() {
        app = ApplicationProvider.getApplicationContext()
        storage = ProfileStorage(app)
        storage.resetClean()
        configRepo = ConfigRepository(app)
        mutedAudio = SoundEngine().apply { isMuted = true }
    }

    @Test
    fun androidViewModelFactory_instantiatesGameViewModel() {
        val factory = ViewModelProvider.AndroidViewModelFactory.getInstance(app)
        val vm = factory.create(GameViewModel::class.java)
        assertNotNull(vm)
        assertEquals(ConfigSource.SEED, vm.uiState.value.configSync.source)
    }

    @Test
    fun persianDigitsFormatter_convertsAllDigitsAccurately() {
        assertEquals("۶۰", 60.fa())
        assertEquals("۱۲۵ سکه", "125 سکه".fa())
        assertEquals("فصلک ۳", "فصلک 3".fa())
    }

    @Test
    fun fullPlaythrough_newGame_gardenPickupDeliver_purchase_careTable_workshop_marketBudget_festival_andRestart() {
        val vm = GameViewModel(app, storage, configRepo, mutedAudio)

        // 1. New Game: 60 starting coins awarded once
        val profile = vm.createProfile("نیما", ProfileMode.FAMILY, AvatarStyle.POTTER_TEAL)
        assertEquals(60, vm.uiState.value.activeProfile?.coins)
        assertEquals(1, vm.uiState.value.activeProfile?.episode)

        // Insufficient balance guard: cannot buy 80-coin jar with 60 coins
        val jarItem = vm.uiState.value.configSync.activeConfig.items.first { it.id == "starter_jar" }
        assertFalse(vm.purchaseItem(jarItem))
        assertEquals(60, vm.uiState.value.activeProfile?.coins)

        // 2. Garden: choose Safe route, pick up & deliver 3 baskets (each basket = 1 pickup + 4 steps = 5 taps, 3x5=15)
        vm.openGardenRoutePicker()
        assertTrue(vm.uiState.value.gardenRoutePickerOpen)
        assertTrue(vm.startMission(MissionVariant.GARDEN_SAFE))
        val firstRunLock = vm.uiState.value.activeMissionLock!!
        assertFalse(vm.uiState.value.gardenRun.carryingBasket)
        vm.advanceGardenStep()
        assertTrue(vm.uiState.value.gardenRun.carryingBasket)
        repeat(14) { vm.advanceGardenStep() }
        assertEquals(125, vm.uiState.value.activeProfile?.coins)

        // Double-tap reward idempotency guard: re-claiming same runId awards 0
        assertEquals(0, vm.completeMissionRun(firstRunLock, "double_tap"))
        assertEquals(125, vm.uiState.value.activeProfile?.coins)
        vm.dismissResultBanner()

        // 3. Virtual purchase: starter_jar (80 coins -> 45 coins left)
        assertTrue(vm.purchaseItem(jarItem))
        assertEquals(45, vm.uiState.value.activeProfile?.coins)
        assertTrue("starter_jar" in vm.uiState.value.activeProfile!!.inventory)

        // 4. Interactive 3D Care Table: rotate jar -> open hexagonal lid -> swipe avatar -> unlocks Episode 2
        assertTrue(vm.startMission(MissionVariant.ROUTINE_CARE_TABLE))
        vm.onJarRotated(45f)
        assertTrue(vm.uiState.value.careTable.jarRotatedEnough)
        vm.onJarLidToggled()
        assertTrue(vm.uiState.value.careTable.jarLidOpen)
        vm.onCareSwiped(0.6f)
        vm.onCareSwiped(0.6f)
        assertEquals(70, vm.uiState.value.activeProfile?.coins)
        assertEquals(2, vm.uiState.value.activeProfile?.episode)
        vm.dismissResultBanner()

        // 5. Workshop: arrange target tile pattern (+90 coins -> 160 coins)
        assertTrue(vm.startMission(MissionVariant.WORKSHOP_TILES))
        val pattern = vm.uiState.value.workshopGame.targetPattern
        pattern.forEach { vm.pickWorkshopPiece(it) }
        assertEquals(160, vm.uiState.value.activeProfile?.coins)
        vm.dismissResultBanner()

        // Buy Glazed Pot (120 coins -> 40 coins) & select for festival -> unlocks Episode 3
        val potItem = vm.uiState.value.configSync.activeConfig.items.first { it.id == "glazed_pot" }
        assertTrue(vm.purchaseItem(potItem))
        assertEquals(40, vm.uiState.value.activeProfile?.coins)
        vm.chooseFestivalItem(potItem.id)
        assertEquals(3, vm.uiState.value.activeProfile?.episode)
        vm.dismissResultBanner()

        // 6. Market: verify over-budget rejection first, then exact budget + order match -> Festival Ending!
        assertTrue(vm.startMission(MissionVariant.MARKET_FESTIVAL))
        // Pick expensive combo exceeding 115-coin budget: mirror_box (65) + pot (45) + jar (35) = 145 > 115
        vm.toggleMarketOption("mirror_box")
        vm.toggleMarketOption("pot")
        vm.toggleMarketOption("jar")
        vm.submitMarketOrder()
        assertTrue(vm.uiState.value.marketGame.active) // Must stay active when over budget!
        // Switch mirror_box -> lantern: 45 + 35 + 30 = 110 <= 115 and matches required tags
        vm.toggleMarketOption("mirror_box")
        vm.toggleMarketOption("lantern")
        vm.submitMarketOrder()
        assertFalse(vm.uiState.value.marketGame.active)
        assertEquals(145, vm.uiState.value.activeProfile?.coins)
        assertTrue(vm.uiState.value.activeProfile!!.festivalCompleted)
        vm.dismissResultBanner()
        assertEquals(AppScreen.FESTIVAL_ENDING, vm.uiState.value.screen)

        // 7. Simulated full app exit & restart -> Continue Game retains exact progress!
        vm.onBackgroundPaused()
        val restartedVm = GameViewModel(app, ProfileStorage(app), ConfigRepository(app), mutedAudio)
        val loaded = restartedVm.uiState.value.activeProfile
        assertNotNull(loaded)
        assertEquals(profile.profileId, loaded!!.profileId)
        assertEquals(145, loaded.coins)
        assertEquals(3, loaded.episode)
        assertTrue(loaded.festivalCompleted)
        assertEquals(potItem.id, loaded.festivalChoiceItemId)
        assertTrue("starter_jar" in loaded.inventory)
        assertTrue("glazed_pot" in loaded.inventory)
        assertEquals(4, loaded.completedMissions.size)
        restartedVm.startOrContinueFromTitle()
        assertEquals(AppScreen.WORLD, restartedVm.uiState.value.screen)
    }

    @Test
    fun backPressMidMission_cancelsCleanlyWithoutCorruptingCoinsOrProgress() {
        val vm = GameViewModel(app, storage, configRepo, mutedAudio)
        vm.createProfile("مریم", ProfileMode.ADULT, AvatarStyle.SUNSET_CLAY)
        assertTrue(vm.startMission(MissionVariant.GARDEN_SAFE))
        vm.advanceGardenStep() // pick up basket
        vm.advanceGardenStep() // 1 step
        // Simulate Android Back mid-mission
        vm.cancelActiveMiniGames()
        assertFalse(vm.uiState.value.gardenRun.active)
        assertNull(vm.uiState.value.activeMissionLock)
        assertEquals(60, vm.uiState.value.activeProfile?.coins)
        assertEquals(0, vm.uiState.value.activeProfile?.completedMissions?.size)
    }

    @Test
    fun offlineOrUnreachablePanelUrl_preservesValidSeedConfigAndPlayerSave() = runBlocking {
        val vm = GameViewModel(app, storage, configRepo, mutedAudio)
        vm.createProfile("آرش", ProfileMode.ADULT, AvatarStyle.LANTERN_AMBER)

        val initialState = configRepo.loadInitialState()
        val afterOfflineFetch = configRepo.fetchRemoteConfig(
            apiBaseUrl = "https://unreachable.invalid.local",
            currentState = initialState,
            isMissionActive = false
        )
        assertEquals(ConfigSource.SEED, afterOfflineFetch.source)
        assertNotNull(afterOfflineFetch.lastError)
        assertEquals(1, afterOfflineFetch.activeConfig.revision)
        // Player save remains completely intact
        assertEquals(60, vm.uiState.value.activeProfile?.coins)
    }

    @Test
    fun twoSeparateProfiles_andAdultGate_andRainRuleChange() {
        val vm = GameViewModel(app, storage, configRepo, mutedAudio)
        val child = vm.createProfile("کودک", ProfileMode.FAMILY, AvatarStyle.GARDEN_SAGE)
        val adult = vm.createProfile("بزرگسال", ProfileMode.ADULT, AvatarStyle.SUNSET_CLAY)

        assertEquals(2, vm.uiState.value.saveEnvelope.profiles.size)
        vm.selectProfile(child.profileId)
        assertEquals(child.profileId, vm.uiState.value.activeProfile?.profileId)

        // Child -> Adult triggers Adult Gate
        vm.selectProfile(adult.profileId)
        assertTrue(vm.uiState.value.adultGateOpen)
        vm.onAdultGatePassed()
        assertEquals(adult.profileId, vm.uiState.value.activeProfile?.profileId)

        // Rain blocks Garden Shortcut and boosts Workshop Floral reward
        val workshopMission = vm.uiState.value.configSync.activeConfig.missions.first { it.type == "workshop" }
        val sunnyFloral = vm.computeVariantReward(workshopMission, MissionVariant.WORKSHOP_FLORAL_POTS)
        vm.toggleRainEvent()
        assertFalse(vm.startMission(MissionVariant.GARDEN_SHORTCUT))
        assertEquals(sunnyFloral + 25, vm.computeVariantReward(workshopMission, MissionVariant.WORKSHOP_FLORAL_POTS))
    }

    @Test
    fun saveCorruption_detectedAndRecoveredFromBackup() {
        val vm = GameViewModel(app, storage, configRepo, mutedAudio)
        vm.createProfile("سارا", ProfileMode.FAMILY, AvatarStyle.LANTERN_AMBER)
        vm.selectLocation(LocationId.GARDEN)
        vm.updateSettings { it.copy(muted = true) }

        storage.writeRawForTesting("{broken_json!!!")
        val loadResult = storage.load()
        assertTrue(loadResult is SaveLoadResult.Corrupted)
        assertTrue((loadResult as SaveLoadResult.Corrupted).hasBackup)

        val vmAfterCrash = GameViewModel(app, storage, configRepo, mutedAudio)
        assertNotNull(vmAfterCrash.uiState.value.corruptionError)
        vmAfterCrash.recoverSaveFromBackup()
        assertEquals("سارا", vmAfterCrash.uiState.value.activeProfile?.nickname)
        assertEquals(60, vmAfterCrash.uiState.value.activeProfile?.coins)
    }

    @Test
    fun configValidation_rejectsIncompatibleSchema_andFallsBackUnknownKeys() {
        val badSchema = """{"schemaVersion":99,"revision":5,"world":{"title":"x","notice":"","theme":"amber","chapter":""},"economy":{"startingCoins":60,"dailyEarnCap":450},"missions":[],"items":[]}"""
        assertTrue(configRepo.parseAndValidate(badSchema).isFailure)

        val unknownKeysAndHtml = """
            {
              "schemaVersion": 1,
              "revision": 3,
              "world": {"title": "<b>شهر کندو</b>", "notice": "خبر تازه", "theme": "neon_unknown", "chapter": "فصل"},
              "economy": {"startingCoins": 70, "dailyEarnCap": 500},
              "missions": [
                {"id": "garden", "title": "باغ", "description": "توضیح", "type": "garden", "reward": 75, "durationSec": 80, "enabled": true},
                {"id": "disabled_m", "title": "خاموش", "description": "", "type": "market", "reward": 100, "durationSec": 90, "enabled": false}
              ],
              "items": [
                {"id": "custom_item", "title": "آیتم جدید", "cost": 90, "modelKey": "unknown_glb", "enabled": true}
              ]
            }
        """.trimIndent()
        val parsed = configRepo.parseAndValidate(unknownKeysAndHtml).getOrThrow()
        assertEquals(3, parsed.revision)
        assertEquals("شهر کندو", parsed.world.title)
        assertEquals("amber", parsed.world.theme)
        assertEquals(1, parsed.missions.size)
        assertEquals("jar", parsed.items.first().modelKey)
    }

    @Test
    fun marketMultiSolutionOrders_andWorkshopCloseup_andStallUpgradeSpendingDecision() {
        val vm = GameViewModel(app, storage, configRepo, mutedAudio)
        vm.createProfile("لیلا", ProfileMode.ADULT, AvatarStyle.POTTER_TEAL)

        // Workshop triggers live 3D workbench closeup camera and updates slot count
        assertTrue(vm.startMission(MissionVariant.WORKSHOP_TILES))
        assertEquals(com.example.gl.CameraMode.WORKSHOP_TABLE_CLOSEUP, vm.uiState.value.toSceneSnapshot().cameraMode)
        val firstPiece = vm.uiState.value.workshopGame.targetPattern.first()
        vm.pickWorkshopPiece(firstPiece)
        assertEquals(1, vm.uiState.value.toSceneSnapshot().workshopFilledSlots)
        vm.cancelActiveMiniGames()

        // Market Solution A: pot(45) + herb(20) + tile(25) = 90 <= 95 (ceramic + botanical + craft)
        assertTrue(vm.startMission(MissionVariant.MARKET_EVENING))
        vm.toggleMarketOption("pot")
        vm.toggleMarketOption("herb")
        vm.toggleMarketOption("tile")
        vm.submitMarketOrder()
        assertFalse(vm.uiState.value.marketGame.active)
        assertTrue(vm.uiState.value.resultBanner!!.subtitle.contains("صرفه‌جویی"))
        vm.dismissResultBanner()

        // Market Solution B (different valid combo!): jar(35) + herb(20) + lantern(30) = 85 <= 95
        assertTrue(vm.startMission(MissionVariant.MARKET_EVENING))
        vm.toggleMarketOption("jar")
        vm.toggleMarketOption("herb")
        vm.toggleMarketOption("lantern")
        vm.submitMarketOrder()
        assertFalse(vm.uiState.value.marketGame.active)
        vm.dismissResultBanner()

        // Spending decision: upgrade bazaar stall for 55 coins unlocks Sara Bagheban & higher budget (105)
        assertTrue(vm.upgradeMarketStall())
        assertTrue(vm.uiState.value.toSceneSnapshot().stallUpgraded)
        assertTrue(vm.startMission(MissionVariant.MARKET_EVENING))
        assertEquals(105, vm.uiState.value.marketGame.budgetCap)
        assertTrue(vm.uiState.value.marketGame.customerName.contains("سارا"))
    }

    @Test
    fun coldRestart_preservesLastLocation_coins_inventory_andUpgradesV1SavesWithoutLoss() {
        val vm1 = GameViewModel(app, storage, configRepo, mutedAudio)
        vm1.createProfile("مریم", ProfileMode.ADULT, AvatarStyle.SUNSET_CLAY)
        vm1.selectLocation(LocationId.WORKSHOP)
        vm1.onBackgroundPaused()

        // Cold restart: fresh ViewModel reading disk
        val vm2 = GameViewModel(app, storage, configRepo, mutedAudio)
        assertEquals("مریم", vm2.uiState.value.activeProfile?.nickname)
        assertEquals(LocationId.WORKSHOP, vm2.uiState.value.selectedLocation)
        vm2.startOrContinueFromTitle()
        assertEquals(LocationId.WORKSHOP, vm2.uiState.value.selectedLocation)

        // Legacy v1 save JSON without "lastLocation" must upgrade cleanly without losing progress
        val legacyJson = """
            {
              "schemaVersion": 1,
              "activeProfileId": "legacy-1",
              "settings": {"apiBaseUrl": "", "muted": true, "reduceMotion": false, "graphicsQuality": "STANDARD"},
              "profiles": [{
                "schemaVersion": 1,
                "profileId": "legacy-1",
                "nickname": "بازیکن قدیم",
                "mode": "FAMILY",
                "avatarStyle": "potter_teal",
                "coins": 145,
                "startingGrantAwarded": true,
                "inventory": ["starter_jar"],
                "ledger": [],
                "completedMissions": [],
                "episode": 2,
                "festivalCompleted": false,
                "stallUpgraded": false,
                "tutorialStep": 3,
                "recentMissionHistory": []
              }]
            }
        """.trimIndent()
        storage.writeRawForTesting(legacyJson)
        val vmUpgraded = GameViewModel(app, storage, configRepo, mutedAudio)
        assertNull(vmUpgraded.uiState.value.corruptionError)
        assertEquals("بازیکن قدیم", vmUpgraded.uiState.value.activeProfile?.nickname)
        assertEquals(145, vmUpgraded.uiState.value.activeProfile?.coins)
        assertTrue("starter_jar" in vmUpgraded.uiState.value.activeProfile!!.inventory)
        assertEquals(2, vmUpgraded.uiState.value.activeProfile?.episode)
        assertEquals(LocationId.HOME, vmUpgraded.uiState.value.selectedLocation)
    }
}
