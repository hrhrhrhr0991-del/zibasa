package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.gl.ShahrKandooGLView
import com.example.model.LocationId
import com.example.model.MissionVariant
import com.example.ui.screens.AdultGateDialog
import com.example.ui.screens.CareTableOverlay
import com.example.ui.screens.CreateProfileScreen
import com.example.ui.screens.FestivalEndingOverlay
import com.example.ui.screens.GardenRoutePickerOverlay
import com.example.ui.screens.GardenRunOverlay
import com.example.ui.screens.MarketMiniGameOverlay
import com.example.ui.screens.MissionResultDialog
import com.example.ui.screens.NotebookBottomSheet
import com.example.ui.screens.ProfileSwitcherDialog
import com.example.ui.screens.QuickGuideDialog
import com.example.ui.screens.SaveCorruptionRecoveryDialog
import com.example.ui.screens.TitleOverlayScreen
import com.example.ui.screens.WorkshopMiniGameOverlay
import com.example.ui.screens.WorldMinimalHud
import com.example.ui.theme.CreamSoft
import com.example.ui.theme.DeepForest
import com.example.ui.theme.ShahrKandooTheme
import com.example.ui.theme.fa
import com.example.viewmodel.AppScreen
import com.example.viewmodel.GameViewModel
import com.example.viewmodel.NotebookTab
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ShahrKandooApp()
        }
    }
}

@Composable
fun ShahrKandooApp(
    viewModel: GameViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current

    // Foreground-only panel config polling + GLSurfaceView lifecycle sync
    val glView = remember {
        ShahrKandooGLView(
            context = context,
            onLocationPicked = { loc -> viewModel.selectLocation(loc) },
            onJarRotated = { delta -> viewModel.onJarRotated(delta) },
            onJarLidToggled = { viewModel.onJarLidToggled() },
            onCareSwiped = { delta -> viewModel.onCareSwiped(delta) }
        )
    }

    DisposableEffect(lifecycleOwner, glView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    glView.onResume()
                    viewModel.onForegroundResumed()
                }
                Lifecycle.Event.ON_PAUSE -> {
                    glView.setJoystickInput(0f, 0f)
                    glView.onPause()
                    viewModel.onBackgroundPaused()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(uiState.screen, uiState.gardenRun.active, uiState.workshopGame.active, uiState.marketGame.active, uiState.careTable.active) {
        if (uiState.screen != AppScreen.WORLD ||
            uiState.gardenRun.active || uiState.workshopGame.active || uiState.marketGame.active || uiState.careTable.active
        ) {
            glView.setJoystickInput(0f, 0f)
        }
    }

    // Auto-dismiss transient toast banner
    LaunchedEffect(uiState.toastMessage) {
        if (uiState.toastMessage != null) {
            delay(3200L)
            viewModel.clearToast()
        }
    }

    // Back button behavior for all secondary overlays and screens
    BackHandler(
        enabled = uiState.notebookOpen ||
            uiState.gardenRoutePickerOpen ||
            uiState.gardenRun.active ||
            uiState.workshopGame.active ||
            uiState.marketGame.active ||
            uiState.careTable.active ||
            uiState.screen != AppScreen.TITLE
    ) {
        when {
            uiState.notebookOpen -> viewModel.closeNotebook()
            uiState.gardenRoutePickerOpen -> viewModel.closeGardenRoutePicker()
            uiState.gardenRun.active || uiState.workshopGame.active || uiState.marketGame.active || uiState.careTable.active ->
                viewModel.cancelActiveMiniGames()
            uiState.screen == AppScreen.FESTIVAL_ENDING -> viewModel.continueAfterFestival()
            else -> viewModel.returnToTitle()
        }
    }

    ShahrKandooTheme(worldTheme = uiState.effectiveTheme) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Persistent Live OpenGL ES 3D Neighborhood & Care Table Canvas
            AndroidView(
                factory = { glView },
                update = { view -> view.updateScene(uiState.toSceneSnapshot()) },
                modifier = Modifier.fillMaxSize()
            )

            // Active UI Layer over the real-time 3D scene
            when (uiState.screen) {
                AppScreen.TITLE -> {
                    TitleOverlayScreen(
                        uiState = uiState,
                        onStartOrContinue = { viewModel.startOrContinueFromTitle() },
                        onNewProfile = { viewModel.openCreateProfile() },
                        onOpenGuide = { viewModel.setGuideOpen(true) },
                        onOpenSettings = { viewModel.requestAdultSettingsAccess() },
                        onOpenProfileSwitcher = { viewModel.setProfileSwitcherOpen(true) }
                    )
                }

                AppScreen.CREATE_PROFILE -> {
                    CreateProfileScreen(
                        startingCoins = uiState.configSync.activeConfig.economy.startingCoins,
                        onCreate = { nick, mode, style -> viewModel.createProfile(nick, mode, style) },
                        onBack = { viewModel.returnToTitle() }
                    )
                }

                AppScreen.WORLD -> {
                    when {
                        uiState.gardenRun.active -> {
                            GardenRunOverlay(
                                uiState = uiState,
                                onSteerLane = { viewModel.steerGardenLane(it) },
                                onStepForward = { viewModel.advanceGardenStep() },
                                onSkipTimer = { viewModel.skipGardenTimer() },
                                onCancel = { viewModel.cancelActiveMiniGames() }
                            )
                        }
                        uiState.workshopGame.active -> {
                            WorkshopMiniGameOverlay(
                                uiState = uiState,
                                onPickPiece = { viewModel.pickWorkshopPiece(it) },
                                onCancel = { viewModel.cancelActiveMiniGames() }
                            )
                        }
                        uiState.marketGame.active -> {
                            MarketMiniGameOverlay(
                                uiState = uiState,
                                onToggleOption = { viewModel.toggleMarketOption(it) },
                                onSubmit = { viewModel.submitMarketOrder() },
                                onCancel = { viewModel.cancelActiveMiniGames() }
                            )
                        }
                        uiState.careTable.active -> {
                            CareTableOverlay(
                                uiState = uiState,
                                onRotateJarStep = { viewModel.onJarRotated(45f) },
                                onToggleLid = { viewModel.onJarLidToggled() },
                                onSwipeCareStep = { viewModel.onCareSwiped(0.55f) },
                                onClose = { viewModel.cancelActiveMiniGames() }
                            )
                        }
                        else -> {
                            WorldMinimalHud(
                                uiState = uiState,
                                onPrimaryInteract = {
                                    when (uiState.selectedLocation) {
                                        LocationId.HOME -> viewModel.openCareTableFreeExplore()
                                        LocationId.GARDEN -> viewModel.openGardenRoutePicker()
                                        LocationId.WORKSHOP -> viewModel.startMission(MissionVariant.WORKSHOP_TILES)
                                        LocationId.MARKET -> viewModel.startMission(MissionVariant.MARKET_EVENING)
                                    }
                                },
                                onOpenNotebook = { tab -> viewModel.openNotebook(tab) },
                                onDismissGuideHint = { viewModel.dismissGuideHint() },
                                onBackToTitle = { viewModel.returnToTitle() },
                                onJoystickMove = { jx, jy -> glView.setJoystickInput(jx, jy) }
                            )
                            if (uiState.gardenRoutePickerOpen) {
                                val gardenCfg = uiState.configSync.activeConfig.missions.firstOrNull { it.type == "garden" }
                                val safeReward = gardenCfg?.let { viewModel.computeVariantReward(it, MissionVariant.GARDEN_SAFE) } ?: 65
                                val shortReward = gardenCfg?.let { viewModel.computeVariantReward(it, MissionVariant.GARDEN_SHORTCUT) } ?: 85
                                GardenRoutePickerOverlay(
                                    safeReward = safeReward,
                                    shortcutReward = shortReward,
                                    isRaining = uiState.isRaining,
                                    onPickVariant = { viewModel.startMission(it) },
                                    onDismiss = { viewModel.closeGardenRoutePicker() }
                                )
                            }
                        }
                    }
                }

                AppScreen.FESTIVAL_ENDING -> {
                    FestivalEndingOverlay(
                        uiState = uiState,
                        onContinuePlaying = { viewModel.continueAfterFestival() },
                        onReplaySeason = { viewModel.replaySeasonKeepProfile() }
                    )
                }
            }

            // Bottom Sheet Notebook (Bag/Shop, Missions, Story, Adult Personal Care, Settings)
            if (uiState.notebookOpen && (uiState.activeProfile != null || uiState.notebookTab == NotebookTab.SETTINGS)) {
                NotebookBottomSheet(
                    uiState = uiState,
                    viewModel = viewModel,
                    onDismiss = { viewModel.closeNotebook() }
                )
            }

            // Result Banner after completing a mission or unlocking an episode
            val resultBanner = uiState.resultBanner
            if (resultBanner != null) {
                MissionResultDialog(
                    banner = resultBanner,
                    onDismiss = { viewModel.dismissResultBanner() }
                )
            }

            // Modal Dialogs
            if (uiState.guideDialogOpen) {
                QuickGuideDialog(onDismiss = { viewModel.setGuideOpen(false) })
            }

            if (uiState.profileSwitcherOpen) {
                ProfileSwitcherDialog(
                    uiState = uiState,
                    onSelect = { viewModel.selectProfile(it) },
                    onCreateNew = { viewModel.openCreateProfile() },
                    onDismiss = { viewModel.setProfileSwitcherOpen(false) }
                )
            }

            if (uiState.adultGateOpen) {
                AdultGateDialog(
                    onPassed = { viewModel.onAdultGatePassed() },
                    onDismiss = { viewModel.dismissAdultGate() }
                )
            }

            val corruptionErr = uiState.corruptionError
            if (corruptionErr != null) {
                SaveCorruptionRecoveryDialog(
                    reason = corruptionErr,
                    hasBackup = uiState.corruptionHasBackup,
                    onRecoverBackup = { viewModel.recoverSaveFromBackup() },
                    onResetClean = { viewModel.resetCorruptedSave() }
                )
            }

            // Subtle floating Persian toast feedback
            AnimatedVisibility(
                visible = uiState.toastMessage != null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(top = 56.dp, start = 20.dp, end = 20.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = DeepForest.copy(alpha = 0.94f),
                    shadowElevation = 6.dp
                ) {
                    Text(
                        text = uiState.toastMessage.orEmpty().fa(),
                        style = MaterialTheme.typography.bodySmall,
                        color = CreamSoft,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }
}
