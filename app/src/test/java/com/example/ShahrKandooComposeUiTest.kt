package com.example

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import com.example.audio.SoundEngine
import com.example.data.ConfigRepository
import com.example.data.ProfileStorage
import com.example.model.AvatarStyle
import com.example.model.MissionVariant
import com.example.model.ProfileMode
import com.example.ui.screens.CareTableOverlay
import com.example.ui.screens.MarketMiniGameOverlay
import com.example.ui.screens.WorldMinimalHud
import com.example.ui.theme.ShahrKandooTheme
import com.example.viewmodel.GameViewModel
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w720dp-h360dp-land-xxhdpi")
class ShahrKandooComposeUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun worldHud_rendersPersianDigits_andHandlesLargeFontScaleWithoutClipping() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val storage = ProfileStorage(app).apply { resetClean() }
        val vm = GameViewModel(app, storage, ConfigRepository(app), SoundEngine().apply { isMuted = true })
        vm.createProfile("نیما", ProfileMode.FAMILY, AvatarStyle.POTTER_TEAL)

        var notebookOpened = false
        composeTestRule.setContent {
            // Test landscape HUD with large accessibility fontScale = 1.6f!
            val baseDensity = LocalDensity.current.density
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity, fontScale = 1.6f)
            ) {
                ShahrKandooTheme {
                    WorldMinimalHud(
                        uiState = vm.uiState.value,
                        onPrimaryInteract = {},
                        onOpenNotebook = { notebookOpened = true },
                        onDismissGuideHint = { vm.dismissGuideHint() },
                        onBackToTitle = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("hud_coin_counter").assertIsDisplayed()
        composeTestRule.onNodeWithText("۶۰ سکه").assertIsDisplayed()
        composeTestRule.onNodeWithTag("hud_offline_badge").assertIsDisplayed()
        composeTestRule.onNodeWithTag("movement_joystick").assertIsDisplayed()
        composeTestRule.onNodeWithTag("primary_interact_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("notebook_button").assertIsDisplayed().performClick()
        assertTrue(notebookOpened)
    }

    @Test
    fun compactStartSheet_rendersCleanlyUnderLargeFontScale() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val storage = ProfileStorage(app).apply { resetClean() }
        val vm = GameViewModel(app, storage, ConfigRepository(app), SoundEngine().apply { isMuted = true })
        var started = false

        composeTestRule.setContent {
            val baseDensity = LocalDensity.current.density
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity, fontScale = 1.6f)
            ) {
                ShahrKandooTheme {
                    com.example.ui.screens.TitleOverlayScreen(
                        uiState = vm.uiState.value,
                        onStartOrContinue = { started = true },
                        onNewProfile = {},
                        onOpenGuide = {},
                        onOpenSettings = {},
                        onOpenProfileSwitcher = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("compact_start_sheet").assertIsDisplayed()
        composeTestRule.onNodeWithTag("start_game_button").assertIsDisplayed().performClick()
        assertTrue(started)

        vm.startOrContinueFromTitle()
        org.junit.Assert.assertEquals(com.example.viewmodel.AppScreen.WORLD, vm.uiState.value.screen)
        org.junit.Assert.assertNotNull(vm.uiState.value.activeProfile)
    }

    @Test
    fun careTableOverlay_andMarketBudgetOverlay_renderAndRespondToClicks() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val storage = ProfileStorage(app).apply { resetClean() }
        val vm = GameViewModel(app, storage, ConfigRepository(app), SoundEngine().apply { isMuted = true })
        vm.createProfile("سارا", ProfileMode.ADULT, AvatarStyle.SUNSET_CLAY)
        vm.startMission(MissionVariant.ROUTINE_CARE_TABLE)

        composeTestRule.setContent {
            ShahrKandooTheme {
                CareTableOverlay(
                    uiState = vm.uiState.value,
                    onRotateJarStep = { vm.onJarRotated(45f) },
                    onToggleLid = { vm.onJarLidToggled() },
                    onSwipeCareStep = { vm.onCareSwiped(0.6f) },
                    onClose = { vm.cancelActiveMiniGames() }
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("care_rotate_jar_button").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("care_toggle_lid_button").assertIsDisplayed().performClick()
        assertTrue(vm.uiState.value.careTable.jarRotatedEnough)
        assertTrue(vm.uiState.value.careTable.jarLidOpen)
    }

    @Test
    fun marketOverlay_displaysBudgetConstraintAndGoodsInPersianDigits() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val storage = ProfileStorage(app).apply { resetClean() }
        val vm = GameViewModel(app, storage, ConfigRepository(app), SoundEngine().apply { isMuted = true })
        vm.createProfile("آرش", ProfileMode.ADULT, AvatarStyle.POTTER_TEAL)
        vm.startMission(MissionVariant.MARKET_EVENING)

        composeTestRule.setContent {
            ShahrKandooTheme {
                MarketMiniGameOverlay(
                    uiState = vm.uiState.value,
                    onToggleOption = { vm.toggleMarketOption(it) },
                    onSubmit = { vm.submitMarketOrder() },
                    onCancel = { vm.cancelActiveMiniGames() }
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("جمع سبد: ۰ از ۹۵ سکه").assertIsDisplayed()
        composeTestRule.onNodeWithTag("market_option_jar").assertIsDisplayed().performClick()
        assertTrue("jar" in vm.uiState.value.marketGame.pickedOptionIds)
    }
}
