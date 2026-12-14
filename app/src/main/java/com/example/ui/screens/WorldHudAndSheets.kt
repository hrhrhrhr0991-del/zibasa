package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.hypot
import com.example.model.AdultPersonalCareNote
import com.example.model.ConfigSource
import com.example.model.GraphicsQuality
import com.example.model.ItemConfig
import com.example.model.LocationId
import com.example.model.MissionVariant
import com.example.model.ProfileMode
import com.example.ui.theme.CreamCard
import com.example.ui.theme.CreamSoft
import com.example.ui.theme.CreamSurface
import com.example.ui.theme.DeepForest
import com.example.ui.theme.PersianTileTeal
import com.example.ui.theme.RainSlate
import com.example.ui.theme.TerracottaClay
import com.example.ui.theme.WarmAmber
import com.example.ui.theme.fa
import com.example.viewmodel.GameUiState
import com.example.viewmodel.GameViewModel
import com.example.viewmodel.NotebookTab

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorldMinimalHud(
    uiState: GameUiState,
    onPrimaryInteract: () -> Unit,
    onOpenNotebook: (NotebookTab) -> Unit,
    onDismissGuideHint: () -> Unit,
    onBackToTitle: () -> Unit,
    onJoystickMove: (Float, Float) -> Unit = { _, _ -> }
) {
    val profile = uiState.activeProfile ?: return
    val loc = uiState.selectedLocation
    val hostLayoutDir = LocalLayoutDirection.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        // TOP BAR: Clean & minimal for landscape — Location, subtle dismissible hint, and Coin Counter
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = CreamSoft.copy(alpha = 0.93f),
                    border = BorderStroke(1.dp, WarmAmber.copy(alpha = 0.65f)),
                    shadowElevation = 4.dp
                ) {
                    Row(
                        modifier = Modifier.padding(start = 2.dp, end = 10.dp, top = 2.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onBackToTitle,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("hud_back_button")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "بازگشت به صفحهٔ اصلی",
                                tint = DeepForest
                            )
                        }
                        Column(modifier = Modifier.padding(vertical = 2.dp)) {
                            Text(
                                text = loc.persianName,
                                style = MaterialTheme.typography.titleSmall,
                                color = DeepForest,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("hud_location_name")
                            )
                            val subtitle = if (uiState.configSync.source != ConfigSource.ONLINE_PANEL) {
                                "فصلک ${profile.episode.fa()} • آفلاین"
                            } else {
                                "فصلک ${profile.episode.fa()}"
                            }
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = PersianTileTeal,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("hud_offline_badge")
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = DeepForest.copy(alpha = 0.93f),
                    border = BorderStroke(1.2.dp, WarmAmber),
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clickable { onOpenNotebook(NotebookTab.SHOP) }
                        .testTag("hud_coin_counter")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.MonetizationOn,
                            contentDescription = "سکه",
                            tint = WarmAmber,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "${profile.coins.fa()} سکه",
                            style = MaterialTheme.typography.titleSmall,
                            color = CreamSoft,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }

            // Compact dismissible hint strip (stays slim along top edge in landscape)
            val tutorialHint = if (uiState.guideHintDismissed) null else when {
                profile.episode == 1 && profile.completedMissions.none { it.missionType != "routine" } ->
                    "راهنما: با اهرم چپ روی سنگ‌فرش به سمت حیاط و باغچه حرکت کن."
                profile.episode == 1 && "starter_jar" !in profile.inventory ->
                    "راهنما: از دفترچه، «ظرف مراقبت مجازی» (۸۰ سکه) را برای میزت بخر."
                profile.episode == 1 && profile.completedMissions.none { it.missionType == "routine" } ->
                    "راهنما: به خانه برو، میز مراقبت سه‌بعدی را باز کن و ظرف را بچرخان."
                profile.episode == 2 && profile.festivalChoiceItemId == null ->
                    "فصلک ۲: دو سفارش متفاوت انجام بده و یک آیتم را برای جشنواره کنار بگذار."
                profile.episode == 3 && !profile.festivalCompleted ->
                    "فصلک ۳: سفارش بازار را تحویل بده تا چراغ‌های شب جشنواره روشن شوند."
                else -> null
            }

            if (tutorialHint != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = CreamSoft.copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, PersianTileTeal.copy(alpha = 0.50f)),
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .widthIn(max = 460.dp)
                        .testTag("scene_tutorial_hint")
                ) {
                    Row(
                        modifier = Modifier.padding(start = 10.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = tutorialHint,
                            style = MaterialTheme.typography.labelLarge,
                            color = DeepForest,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        IconButton(
                            onClick = onDismissGuideHint,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("dismiss_guide_hint_button")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "بستن راهنما", tint = DeepForest, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }

        // BOTTOM LANDSCAPE THUMB CONTROLS (explicit physical Left / Right regardless of RTL locale):
        // Left thumb -> Virtual movement thumbstick | Right thumb -> Contextual action + Notebook
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                VirtualMovementJoystick(
                    onJoystickMove = onJoystickMove,
                    modifier = Modifier.testTag("movement_joystick")
                )

                FlowRow(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CompositionLocalProvider(LocalLayoutDirection provides hostLayoutDir) {
                        val primaryLabel = when (loc) {
                            LocationId.HOME -> "باز کردن میز مراقبت"
                            LocationId.GARDEN -> "شروع کار باغچه"
                            LocationId.WORKSHOP -> "سفارش کارگاه سفال"
                            LocationId.MARKET -> "چیدمان غرفهٔ بازار"
                        }

                        FilledTonalButton(
                            onClick = { onOpenNotebook(NotebookTab.MAP) },
                            modifier = Modifier
                                .heightIn(min = 52.dp)
                                .testTag("notebook_button"),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = DeepForest.copy(alpha = 0.93f),
                                contentColor = CreamSoft
                            )
                        ) {
                            Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = "دفترچه و نقشه", modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "دفترچه",
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1
                            )
                        }

                        Button(
                            onClick = onPrimaryInteract,
                            modifier = Modifier
                                .widthIn(min = 120.dp, max = 230.dp)
                                .heightIn(min = 52.dp)
                                .testTag("primary_interact_button"),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = WarmAmber, contentColor = DeepForest)
                        ) {
                            Icon(locationIcon(loc), contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = primaryLabel,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VirtualMovementJoystick(
    onJoystickMove: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val maxRadiusPx = remember(density) { with(density) { 38.dp.toPx() } }
    var knobOffsetX by remember { mutableFloatStateOf(0f) }
    var knobOffsetY by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = modifier
            .size(112.dp)
            .semantics { contentDescription = "اهرم حرکت آواتار" }
            .pointerInput(maxRadiusPx) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    val center = Offset(size.width / 2f, size.height / 2f)

                    fun emitFromPosition(pos: Offset) {
                        val rawDx = pos.x - center.x
                        val rawDy = pos.y - center.y
                        val dist = hypot(rawDx, rawDy)
                        val clampedDist = dist.coerceAtMost(maxRadiusPx)
                        val scale = if (dist > 1e-4f) clampedDist / dist else 0f
                        knobOffsetX = rawDx * scale
                        knobOffsetY = rawDy * scale
                        // Screen up (-Y) maps to +1 forward movement
                        onJoystickMove(
                            (knobOffsetX / maxRadiusPx).coerceIn(-1f, 1f),
                            (-knobOffsetY / maxRadiusPx).coerceIn(-1f, 1f)
                        )
                    }

                    emitFromPosition(down.position)
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                        if (change == null || !change.pressed) {
                            knobOffsetX = 0f
                            knobOffsetY = 0f
                            onJoystickMove(0f, 0f)
                            break
                        }
                        change.consume()
                        emitFromPosition(change.position)
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val baseRadius = size.minDimension * 0.41f
            drawCircle(
                color = CreamSurface.copy(alpha = 0.56f),
                radius = baseRadius,
                center = center
            )
            drawCircle(
                color = DeepForest.copy(alpha = 0.38f),
                radius = baseRadius,
                center = center,
                style = Stroke(width = 2.dp.toPx())
            )
            // Subtle directional tick marks on cardinal axes
            val tickOffset = baseRadius * 0.72f
            val tickColor = DeepForest.copy(alpha = 0.45f)
            drawCircle(tickColor, radius = 2.5.dp.toPx(), center = Offset(center.x, center.y - tickOffset))
            drawCircle(tickColor, radius = 2.5.dp.toPx(), center = Offset(center.x, center.y + tickOffset))
            drawCircle(tickColor, radius = 2.5.dp.toPx(), center = Offset(center.x - tickOffset, center.y))
            drawCircle(tickColor, radius = 2.5.dp.toPx(), center = Offset(center.x + tickOffset, center.y))

            val knobCenter = Offset(center.x + knobOffsetX, center.y + knobOffsetY)
            drawCircle(
                color = DeepForest.copy(alpha = 0.22f),
                radius = 22.dp.toPx(),
                center = Offset(knobCenter.x, knobCenter.y + 2.dp.toPx())
            )
            drawCircle(
                color = WarmAmber.copy(alpha = 0.94f),
                radius = 20.dp.toPx(),
                center = knobCenter
            )
            drawCircle(
                color = DeepForest.copy(alpha = 0.70f),
                radius = 20.dp.toPx(),
                center = knobCenter,
                style = Stroke(width = 2.dp.toPx())
            )
        }
    }
}

private fun locationIcon(loc: LocationId): ImageVector = when (loc) {
    LocationId.HOME -> Icons.Default.Home
    LocationId.GARDEN -> Icons.Default.Eco
    LocationId.WORKSHOP -> Icons.Default.Work
    LocationId.MARKET -> Icons.Default.Storefront
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotebookBottomSheet(
    uiState: GameUiState,
    viewModel: GameViewModel,
    onDismiss: () -> Unit
) {
    val profile = uiState.activeProfile
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val visibleTabs = remember(profile?.mode) {
        if (profile == null) {
            listOf(NotebookTab.SETTINGS)
        } else {
            NotebookTab.entries.filter {
                it != NotebookTab.PERSONAL_CARE || profile.mode == ProfileMode.ADULT
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CreamSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                visibleTabs.forEach { tab ->
                    FilterChip(
                        selected = uiState.notebookTab == tab,
                        onClick = { viewModel.openNotebook(tab) },
                        label = { Text(tab.persianTitle, style = MaterialTheme.typography.labelMedium) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("notebook_tab_${tab.name.lowercase()}")
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (uiState.notebookTab) {
                    NotebookTab.MAP -> MapTabContent(uiState, viewModel, onDismiss)
                    NotebookTab.MISSIONS -> MissionsTabContent(uiState, viewModel)
                    NotebookTab.SHOP -> ShopTabContent(uiState, viewModel)
                    NotebookTab.STORY -> StoryTabContent(uiState, viewModel)
                    NotebookTab.PERSONAL_CARE -> AdultPersonalCareTab(uiState, viewModel)
                    NotebookTab.SETTINGS -> SettingsTabContent(uiState, viewModel)
                }
            }
        }
    }
}

@Composable
private fun MapTabContent(
    uiState: GameUiState,
    viewModel: GameViewModel,
    onDismiss: () -> Unit
) {
    Text(
        text = "نقشهٔ محلهٔ شهر کندو",
        style = MaterialTheme.typography.titleLarge,
        color = DeepForest
    )
    Text(
        text = "هر مکان را انتخاب کن تا آواتار روی مسیر سنگ‌فرش به آنجا برود (یا مستقیم روی ساختمان‌های سه‌بعدی در حیاط بزن).",
        style = MaterialTheme.typography.bodySmall,
        color = DeepForest.copy(alpha = 0.85f)
    )

    LocationId.entries.forEach { target ->
        val selected = target == uiState.selectedLocation
        val desc = when (target) {
            LocationId.HOME -> "میز چوبی مراقبت، آینه و ظرف شیشه‌ای با درِ شش‌ضلعی"
            LocationId.GARDEN -> "برداشت و تحویل ۳ سبد از مسیر امن یا پل چوبی"
            LocationId.WORKSHOP -> "چیدمان دقیق کاشی فیروزه‌ای و گلدان‌های لعاب‌دار"
            LocationId.MARKET -> "سفارش همسایه‌ها متناسب با بودجه و نورپردازی جشنواره"
        }
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (selected) PersianTileTeal.copy(alpha = 0.16f) else CreamSoft
            ),
            border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) PersianTileTeal else WarmAmber.copy(alpha = 0.45f)),
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    viewModel.selectLocation(target)
                    onDismiss()
                }
                .testTag("map_loc_${target.name.lowercase()}")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(locationIcon(target), contentDescription = null, tint = PersianTileTeal, modifier = Modifier.size(26.dp))
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(target.persianName, style = MaterialTheme.typography.titleMedium, color = DeepForest)
                    Text(desc, style = MaterialTheme.typography.bodySmall, color = DeepForest.copy(alpha = 0.8f))
                }
            }
        }
    }
}

@Composable
private fun MissionsTabContent(uiState: GameUiState, viewModel: GameViewModel) {
    val profile = uiState.activeProfile ?: return
    val ordered = viewModel.getOrderedMissions()

    if (uiState.isRaining) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = RainSlate.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, RainSlate)
        ) {
            Text(
                text = "رویداد باران فعال است: مسیر کوتاه باغچه بسته است، اما سفارش گلدان‌های گل‌دار و چیدمان جشنواره ۲۵ سکه پاداش بیشتر دارند.",
                style = MaterialTheme.typography.bodySmall,
                color = DeepForest,
                modifier = Modifier.padding(12.dp)
            )
        }
    }

    Text(
        text = "مأموریت‌های محله (پاداش شفاف و یک‌باره):",
        style = MaterialTheme.typography.titleMedium,
        color = DeepForest
    )

    ordered.forEach { mission ->
        val variants = MissionVariant.entries.filter { it.missionType == mission.type }
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = CreamSoft),
            border = BorderStroke(1.dp, WarmAmber.copy(alpha = 0.45f))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(mission.title, style = MaterialTheme.typography.titleMedium, color = DeepForest)
                Text(mission.description, style = MaterialTheme.typography.bodySmall, color = DeepForest.copy(alpha = 0.82f))

                variants.forEach { variant ->
                    val reward = viewModel.computeVariantReward(mission, variant)
                    val blocked = variant.blockedInRain && uiState.isRaining
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (blocked) Color.LightGray.copy(alpha = 0.35f) else CreamCard.copy(alpha = 0.7f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(variant.title, style = MaterialTheme.typography.titleSmall, color = DeepForest)
                                Text(
                                    text = if (blocked) "در باران بسته است" else variant.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (blocked) TerracottaClay else DeepForest.copy(alpha = 0.8f)
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Button(
                                onClick = { viewModel.startMission(variant) },
                                enabled = !blocked,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = WarmAmber, contentColor = DeepForest),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("start_variant_${variant.key}")
                            ) {
                                Text("+${reward.fa()} سکه", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }
    }

    if (!profile.stallUpgraded) {
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = PersianTileTeal.copy(alpha = 0.14f)),
            border = BorderStroke(1.dp, PersianTileTeal)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("ارتقای غرفهٔ بازار (۵۵ سکه)", style = MaterialTheme.typography.titleSmall, color = DeepForest)
                    Text(
                        "شخصیت «سارا باغبان» و سفارش ویژهٔ بازار را باز می‌کند.",
                        style = MaterialTheme.typography.bodySmall,
                        color = DeepForest.copy(alpha = 0.85f)
                    )
                }
                Spacer(Modifier.width(8.dp))
                FilledTonalButton(
                    onClick = { viewModel.upgradeMarketStall() },
                    enabled = profile.coins >= 55,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("upgrade_stall_button")
                ) {
                    Text("ارتقا")
                }
            }
        }
    }
}

@Composable
private fun ShopTabContent(uiState: GameUiState, viewModel: GameViewModel) {
    val profile = uiState.activeProfile ?: return
    val items = uiState.configSync.activeConfig.items.filter { it.enabled }

    Text(
        text = "ویترین سکهٔ درون‌بازی (موجودی: ${profile.coins.fa()} سکه)",
        style = MaterialTheme.typography.titleMedium,
        color = DeepForest
    )
    Text(
        text = "سکه فقط امتیاز درون‌بازی است (هرگز معادل ریال یا تومان نیست). تصمیم امروزت: همین حالا وسیلهٔ میز مراقبت بخر یا ۵۵ سکه برای ارتقای غرفهٔ بازار و مشتری‌های تازه پس‌انداز کن.",
        style = MaterialTheme.typography.bodySmall,
        color = DeepForest.copy(alpha = 0.86f)
    )

    if (!profile.stallUpgraded) {
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = PersianTileTeal.copy(alpha = 0.14f)),
            border = BorderStroke(1.2.dp, PersianTileTeal),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("shop_stall_tradeoff_card")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("پس‌انداز برای ارتقای غرفهٔ بازار (۵۵ سکه)", style = MaterialTheme.typography.titleSmall, color = DeepForest)
                    Text(
                        "مشتری ویژه «سارا باغبان» و سفارش‌های با بودجهٔ بالاتر (۱۰۵ سکه) را باز می‌کند.",
                        style = MaterialTheme.typography.bodySmall,
                        color = DeepForest.copy(alpha = 0.85f)
                    )
                }
                Spacer(Modifier.width(8.dp))
                FilledTonalButton(
                    onClick = { viewModel.upgradeMarketStall() },
                    enabled = profile.coins >= 55,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("shop_upgrade_stall_button")
                ) {
                    Text("ارتقا")
                }
            }
        }
    }

    items.forEach { item: ItemConfig ->
        val owned = item.id in profile.inventory
        val isChosenForFestival = profile.festivalChoiceItemId == item.id
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = CreamSoft),
            border = BorderStroke(1.dp, if (owned) PersianTileTeal else WarmAmber.copy(alpha = 0.55f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(item.title, style = MaterialTheme.typography.titleMedium, color = DeepForest)
                    Text(
                        text = when (item.modelKey) {
                            "jar" -> "ظرف شیشه‌ای با درِ شش‌ضلعی برای میز مراقبت سه‌بعدی"
                            "pot" -> "گلدان لعاب‌دار دست‌ساز برای ویترین و جشنواره"
                            else -> "روبان و فانوس کاغذی گرم برای روشنایی غرفه"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = DeepForest.copy(alpha = 0.8f)
                    )
                }
                Spacer(Modifier.width(10.dp))
                if (!owned) {
                    Button(
                        onClick = { viewModel.purchaseItem(item) },
                        enabled = profile.coins >= item.cost,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = WarmAmber, contentColor = DeepForest),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("buy_item_${item.id}")
                    ) {
                        Text("${item.cost.fa()} سکه", style = MaterialTheme.typography.labelMedium)
                    }
                } else {
                    Column(horizontalAlignment = Alignment.End) {
                        Text("موجود در کیف", style = MaterialTheme.typography.labelMedium, color = PersianTileTeal)
                        Spacer(Modifier.height(4.dp))
                        OutlinedButton(
                            onClick = { viewModel.chooseFestivalItem(item.id) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("choose_festival_${item.id}")
                        ) {
                            Text(if (isChosenForFestival) "انتخاب‌شده ✓" else "کنارگذاری جشنواره")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StoryTabContent(uiState: GameUiState, viewModel: GameViewModel) {
    val profile = uiState.activeProfile ?: return
    val hasWork = profile.completedMissions.any { it.missionType != "routine" }
    val hasJar = "starter_jar" in profile.inventory
    val hasRoutine = profile.completedMissions.any { it.missionType == "routine" }
    val distinctWork = profile.completedMissions.filter { it.missionType != "routine" }.map { it.missionType }.toSet().size
    val hasMarket = profile.completedMissions.any { it.missionType == "market" }

    Text("قوس داستانی سه‌فصلکی شهر کندو", style = MaterialTheme.typography.titleMedium, color = DeepForest)

    EpisodeCard(
        title = "فصلک ۱: احیای میز مراقبت",
        unlocked = true,
        completed = profile.episode >= 2,
        checklist = listOf(
            "انجام اولین کار در باغ یا کارگاه" to hasWork,
            "خرید مجازی ظرف مراقبت (۸۰ سکه)" to hasJar,
            "انجام یک روتین آواتار روی میز سه‌بعدی" to hasRoutine
        )
    )
    EpisodeCard(
        title = "فصلک ۲: مجوز غرفه و انتخاب جشنواره",
        unlocked = profile.episode >= 2,
        completed = profile.episode >= 3,
        checklist = listOf(
            "انجام دو نوع سفارش متفاوت (${distinctWork.fa()} از ۲)" to (distinctWork >= 2),
            "انتخاب و کنارگذاری یک آیتم برای غرفهٔ جشنواره" to (profile.festivalChoiceItemId != null)
        )
    )
    EpisodeCard(
        title = "فصلک ۳: شب جشنواره و روشنایی محله",
        unlocked = profile.episode >= 3,
        completed = profile.festivalCompleted,
        checklist = listOf(
            "تحویل سفارش چیدمان در بازار" to hasMarket,
            "تکمیل حداقل ۴ مأموریت محله (${profile.completedMissions.size.fa()} از ۴)" to (profile.completedMissions.size >= 4)
        )
    )

    if (profile.festivalCompleted) {
        Button(
            onClick = {
                viewModel.closeNotebook()
                viewModel.replaySeasonKeepProfile()
            },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .testTag("story_replay_season_button"),
            colors = ButtonDefaults.buttonColors(containerColor = PersianTileTeal, contentColor = CreamSoft)
        ) {
            Text("شروع دوبارهٔ فصل از اول", style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun EpisodeCard(
    title: String,
    unlocked: Boolean,
    completed: Boolean,
    checklist: List<Pair<String, Boolean>>
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (completed) PersianTileTeal.copy(alpha = 0.14f) else CreamSoft
        ),
        border = BorderStroke(1.dp, if (unlocked) WarmAmber else DeepForest.copy(alpha = 0.18f))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = DeepForest, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text(
                    text = when {
                        completed -> "تکمیل‌شده ✓"
                        unlocked -> "در جریان"
                        else -> "قفل"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = if (completed) PersianTileTeal else TerracottaClay
                )
            }
            checklist.forEach { (label, done) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (done) Icons.Default.CheckCircle else Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = if (done) PersianTileTeal else WarmAmber,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(label, style = MaterialTheme.typography.bodySmall, color = DeepForest)
                }
            }
        }
    }
}

@Composable
private fun AdultPersonalCareTab(uiState: GameUiState, viewModel: GameViewModel) {
    val profile = uiState.activeProfile ?: return
    if (profile.mode != ProfileMode.ADULT) return

    var morning by remember(profile.profileId) { mutableStateOf(profile.personalCareNote.morningGoal) }
    var evening by remember(profile.profileId) { mutableStateOf(profile.personalCareNote.eveningGoal) }
    var quizChoice by remember { mutableIntStateOf(-1) }
    var quizSubmitted by remember { mutableStateOf(profile.personalCareNote.quizCompleted) }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = PersianTileTeal.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, PersianTileTeal)
    ) {
        Text(
            text = "بخش اختیاری «مراقبت شخصی» (ویژهٔ حساب بزرگسال) مستقل از «روتین آواتار» درون بازی است و هیچ تشخیص پزشکی، اسکن عکس یا خرید اجباری ندارد.",
            style = MaterialTheme.typography.bodySmall,
            color = DeepForest,
            modifier = Modifier.padding(12.dp)
        )
    }

    Text("برنامهٔ شخصی صبح و شب", style = MaterialTheme.typography.titleMedium, color = DeepForest)
    OutlinedTextField(
        value = morning,
        onValueChange = { morning = it },
        label = { Text("روتین پیشنهادی صبح") },
        modifier = Modifier.fillMaxWidth()
    )
    OutlinedTextField(
        value = evening,
        onValueChange = { evening = it },
        label = { Text("روتین پیشنهادی شب") },
        modifier = Modifier.fillMaxWidth()
    )

    Spacer(Modifier.height(4.dp))
    Text("آزمون کوتاه خواندن برچسب محصول", style = MaterialTheme.typography.titleSmall, color = DeepForest)
    Text(
        "در جدول ترکیبات (INCI) روی یک محصول، مواد اصلی معمولاً به چه ترتیبی نوشته می‌شوند؟",
        style = MaterialTheme.typography.bodySmall,
        color = DeepForest.copy(alpha = 0.85f)
    )
    val options = listOf(
        "به ترتیب حروف الفبا",
        "از بیشترین درصد غلظت به کمترین (برای ترکیبات اصلی)",
        "بر اساس قیمت هر ماده"
    )
    options.forEachIndexed { idx, opt ->
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (quizChoice == idx) WarmAmber.copy(alpha = 0.25f) else CreamSoft,
            border = BorderStroke(1.dp, if (quizChoice == idx) WarmAmber else DeepForest.copy(alpha = 0.18f)),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable { quizChoice = idx }
        ) {
            Text(opt, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp), color = DeepForest)
        }
    }

    Button(
        onClick = {
            val score = if (quizChoice == 1) 1 else profile.personalCareNote.quizScore
            quizSubmitted = true
            viewModel.updateAdultPersonalCare(
                AdultPersonalCareNote(
                    morningGoal = morning,
                    eveningGoal = evening,
                    quizScore = score,
                    quizCompleted = true
                )
            )
        },
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
    ) {
        Text("ذخیرهٔ برنامه و ثبت پاسخ آزمون", style = MaterialTheme.typography.titleMedium)
    }

    if (quizSubmitted) {
        Text(
            text = if (quizChoice == 1 || profile.personalCareNote.quizScore >= 1) {
                "درست است! ترکیبات اصلی معمولاً از بیشترین غلظت به کمترین فهرست می‌شوند."
            } else {
                "نکتهٔ آموزشی: ترکیبات اصلی معمولاً از بیشترین مقدار به کمترین نوشته می‌شوند."
            },
            style = MaterialTheme.typography.bodySmall,
            color = PersianTileTeal
        )
    }
}

@Composable
private fun SettingsTabContent(uiState: GameUiState, viewModel: GameViewModel) {
    val profile = uiState.activeProfile
    val settings = uiState.saveEnvelope.settings
    val sync = uiState.configSync
    var urlInput by remember(settings.apiBaseUrl) { mutableStateOf(settings.apiBaseUrl) }

    Text("تنظیمات و دسترسی‌پذیری", style = MaterialTheme.typography.titleMedium, color = DeepForest)

    SettingSwitchRow("بی‌صدا کردن افکت‌های صوتی", settings.muted, "settings_mute_switch") {
        viewModel.updateSettings { s -> s.copy(muted = it) }
    }
    SettingSwitchRow("کاهش حرکت (برش مستقیم دوربین)", settings.reduceMotion, "settings_reduce_motion_switch") {
        viewModel.updateSettings { s -> s.copy(reduceMotion = it) }
    }
    SettingSwitchRow(
        "حالت گرافیک سبک (برای گوشی‌های ضعیف‌تر)",
        settings.graphicsQuality == GraphicsQuality.LIGHT,
        "settings_light_graphics_switch"
    ) { light ->
        viewModel.updateSettings { s ->
            s.copy(graphicsQuality = if (light) GraphicsQuality.LIGHT else GraphicsQuality.STANDARD)
        }
    }
    SettingSwitchRow("رویداد آب‌وهوای بارانی در محله", uiState.isRaining, "settings_rain_switch") {
        viewModel.toggleRainEvent()
    }

    HorizontalDivider()

    Text("تنظیمات پنل آنلاین محله (اختیاری)", style = MaterialTheme.typography.titleSmall, color = DeepForest)
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = CreamSoft,
        border = BorderStroke(1.dp, PersianTileTeal.copy(alpha = 0.4f))
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (sync.source == ConfigSource.ONLINE_PANEL) Icons.Default.Cloud else Icons.Default.CloudOff,
                    contentDescription = null,
                    tint = if (sync.source == ConfigSource.ONLINE_PANEL) PersianTileTeal else TerracottaClay,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "${sync.source.persianBadge} • نسخهٔ ${sync.activeConfig.revision.fa()}",
                    style = MaterialTheme.typography.labelMedium,
                    color = DeepForest
                )
            }
            Text(sync.revisionDiagnostic.fa(), style = MaterialTheme.typography.bodySmall, color = DeepForest.copy(alpha = 0.82f))
            if (sync.lastError != null) {
                Text(sync.lastError.fa(), style = MaterialTheme.typography.bodySmall, color = TerracottaClay)
            }
        }
    }

    OutlinedTextField(
        value = urlInput,
        onValueChange = { urlInput = it },
        label = { Text("نشانی HTTPS پنل (اختیاری)") },
        placeholder = { Text("خالی = اجرای کامل آفلاین") },
        singleLine = true,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_api_url_input")
    )

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Button(
            onClick = { viewModel.saveApiBaseUrlAndSync(urlInput) },
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag("settings_sync_panel_button")
        ) {
            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("همگام‌سازی", style = MaterialTheme.typography.labelMedium)
        }
        OutlinedButton(
            onClick = { viewModel.setProfileSwitcherOpen(true) },
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("settings_profiles_button")
        ) {
            Text("پروفایل‌ها", style = MaterialTheme.typography.labelMedium)
        }
    }

    // Adult-only informational status card (no dead/non-functional button!)
    if (profile?.mode == ProfileMode.ADULT) {
        HorizontalDivider()
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = CreamCard.copy(alpha = 0.6f),
            border = BorderStroke(1.dp, WarmAmber.copy(alpha = 0.5f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("adult_store_status_card")
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Info, contentDescription = null, tint = PersianTileTeal, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "بخش مدیریت بزرگسال و اتصال فروشگاه: در حال آماده‌سازی برای نسخهٔ بعدی (در این نسخه تمام بازی بدون خرید واقعی کامل است).",
                    style = MaterialTheme.typography.bodySmall,
                    color = DeepForest
                )
            }
        }
    }

    HorizontalDivider()
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = CreamSoft,
        border = BorderStroke(1.dp, DeepForest.copy(alpha = 0.16f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("privacy_transparency_card")
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("حریم خصوصی و دسترسی‌ها", style = MaterialTheme.typography.titleSmall, color = DeepForest)
            Text(
                text = "این برنامه بدون تبلیغات و بدون پرداخت پنهان است، هیچ دسترسی به دوربین، گالری، مخاطبین، پیامک یا موقعیت مکانی نمی‌خواهد و فقط در صورت ثبت نشانی HTTPS پنل از اینترنت برای دریافت تنظیمات عمومی استفاده می‌کند. داده‌های پروفایل‌ها صرفاً روی همین دستگاه ذخیره می‌شوند.",
                style = MaterialTheme.typography.bodySmall,
                color = DeepForest.copy(alpha = 0.85f)
            )
        }
    }
}

@Composable
private fun SettingSwitchRow(
    label: String,
    checked: Boolean,
    tag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = DeepForest, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag)
        )
    }
}
