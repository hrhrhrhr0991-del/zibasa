package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.ShoppingBasket
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.model.MissionVariant
import com.example.model.ProfileMode
import com.example.ui.theme.CreamCard
import com.example.ui.theme.CreamSoft
import com.example.ui.theme.CreamSurface
import com.example.ui.theme.DeepForest
import com.example.ui.theme.LanternGlow
import com.example.ui.theme.PersianTileTeal
import com.example.ui.theme.TerracottaClay
import com.example.ui.theme.WarmAmber
import com.example.ui.theme.fa
import com.example.viewmodel.GameUiState
import com.example.viewmodel.MissionResultBanner

/** Direct in-world 2-route choice card when starting Garden work (Safe vs. Shortcut Bridge). */
@Composable
fun GardenRoutePickerOverlay(
    safeReward: Int,
    shortcutReward: Int,
    isRaining: Boolean,
    onPickVariant: (MissionVariant) -> Unit,
    onDismiss: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DeepForest.copy(alpha = 0.45f))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(16.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp),
            shape = RoundedCornerShape(26.dp),
            colors = CardDefaults.cardColors(containerColor = CreamSurface),
            border = BorderStroke(1.5.dp, WarmAmber)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("انتخاب مسیر شیفت باغچه", style = MaterialTheme.typography.titleLarge, color = DeepForest)
                    IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "بستن", tint = DeepForest)
                    }
                }
                Text(
                    "۳ سبد تازه از باغچه بردار و به مشتری برسان. مسیرت را قبل از شروع انتخاب کن:",
                    style = MaterialTheme.typography.bodySmall,
                    color = DeepForest.copy(alpha = 0.85f)
                )

                Button(
                    onClick = { onPickVariant(MissionVariant.GARDEN_SAFE) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .testTag("garden_pick_safe_button"),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = WarmAmber, contentColor = DeepForest)
                ) {
                    Text(
                        "مسیر امن سنگ‌فرش (بدون عجله • +${safeReward.fa()} سکه)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                }

                FilledTonalButton(
                    onClick = { onPickVariant(MissionVariant.GARDEN_SHORTCUT) },
                    enabled = !isRaining,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .testTag("garden_pick_shortcut_button"),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(
                        if (isRaining) {
                            "مسیر کوتاه پل چوبی (در باران بسته است)"
                        } else {
                            "مسیر کوتاه پل چوبی (باد تند • +${shortcutReward.fa()} سکه)"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
fun GardenRunOverlay(
    uiState: GameUiState,
    onSteerLane: (Int) -> Unit,
    onStepForward: () -> Unit,
    onSkipTimer: () -> Unit,
    onCancel: () -> Unit
) {
    val g = uiState.gardenRun
    val isFamily = uiState.activeProfile?.mode == ProfileMode.FAMILY

    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(14.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = CreamSoft.copy(alpha = 0.95f),
            border = BorderStroke(1.dp, WarmAmber),
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (g.isShortcut) "باغچه — پل چوبی کوتاه" else "باغچه — مسیر امن سنگ‌فرش",
                        style = MaterialTheme.typography.titleSmall,
                        color = DeepForest,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "سبدهای تحویلی: ${g.basketsDelivered.fa()} از ${g.totalBaskets.fa()}  •  ${if (g.carryingBasket) "قدم ${g.stepIndex.fa()} از ۴" else "آمادهٔ برداشتن سبد"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = PersianTileTeal
                    )
                }
                if (g.isShortcut && !g.timerSkipped) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${g.remainingSec.fa()} ث", style = MaterialTheme.typography.labelLarge, color = TerracottaClay)
                        if (isFamily) {
                            TextButton(onClick = onSkipTimer, modifier = Modifier.testTag("garden_skip_timer")) {
                                Text("رد تایمر")
                            }
                        }
                    }
                }
                IconButton(
                    onClick = onCancel,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("garden_cancel_button")
                ) {
                    Icon(Icons.Default.Close, contentDescription = "خروج از شیفت", tint = DeepForest)
                }
            }
        }

        Card(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .widthIn(max = 520.dp),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = CreamSurface.copy(alpha = 0.95f)),
            border = BorderStroke(1.dp, WarmAmber.copy(alpha = 0.7f))
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(g.feedbackText.fa(), style = MaterialTheme.typography.bodyMedium, color = DeepForest)

                if (g.carryingBasket) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val laneLabels = listOf("چپ", "وسط", "راست")
                        laneLabels.forEachIndexed { idx, label ->
                            val isWindy = g.isShortcut && g.windLaneBlocked == idx
                            val selected = g.lane == idx
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = when {
                                    isWindy -> TerracottaClay.copy(alpha = 0.22f)
                                    selected -> PersianTileTeal
                                    else -> CreamSoft
                                },
                                border = BorderStroke(
                                    1.5.dp,
                                    when {
                                        isWindy -> TerracottaClay
                                        selected -> WarmAmber
                                        else -> DeepForest.copy(alpha = 0.2f)
                                    }
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clickable { onSteerLane(idx) }
                                    .testTag("garden_lane_$idx")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (isWindy) {
                                        Icon(Icons.Default.Air, contentDescription = "باد تند", tint = TerracottaClay, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                    }
                                    Text(
                                        text = if (isWindy) "باد تند" else label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected && !isWindy) CreamSoft else DeepForest
                                    )
                                }
                            }
                        }
                    }
                }

                Button(
                    onClick = onStepForward,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 54.dp)
                        .testTag("garden_advance_button"),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = WarmAmber, contentColor = DeepForest)
                ) {
                    Icon(
                        imageVector = if (g.carryingBasket) Icons.Default.Eco else Icons.Default.ShoppingBasket,
                        contentDescription = null
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (g.carryingBasket) {
                            if (g.stepIndex == 3) "تحویل سبد به مشتری" else "حرکت سبد به جلو"
                        } else {
                            "برداشتن سبد ${(g.basketsDelivered + 1).fa()} از باغچه"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
fun WorkshopMiniGameOverlay(
    uiState: GameUiState,
    onPickPiece: (Int) -> Unit,
    onCancel: () -> Unit
) {
    val w = uiState.workshopGame
    val pieceMeta = listOf(
        Triple(0, "فیروزه‌ای", PersianTileTeal),
        Triple(1, "کهربایی", WarmAmber),
        Triple(2, "سفالی", TerracottaClay),
        Triple(3, "گل‌دار", DeepForest)
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(14.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp),
            shape = RoundedCornerShape(26.dp),
            colors = CardDefaults.cardColors(containerColor = CreamSurface),
            border = BorderStroke(1.5.dp, WarmAmber)
        ) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (w.isFloralOrder) "کارگاه — سفارش گلدان‌های گل‌دار" else "کارگاه — سفارش کاشی فیروزه‌ای",
                        style = MaterialTheme.typography.titleLarge,
                        color = DeepForest,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onCancel,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("workshop_cancel_button")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "بستن", tint = DeepForest)
                    }
                }

                Text(
                    text = "بدون فشار زمانی — قطعات را روی میز کارگاه بچین تا شکل تمام‌شده روی میز سه‌بعدی بالا آماده شود:",
                    style = MaterialTheme.typography.bodySmall,
                    color = DeepForest.copy(alpha = 0.85f)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    w.targetPattern.forEachIndexed { idx, code ->
                        val meta = pieceMeta[code]
                        val done = idx < w.selectedSlots.size
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = meta.third.copy(alpha = if (done) 1f else 0.25f),
                            border = BorderStroke(
                                2.dp,
                                if (idx == w.selectedSlots.size) WarmAmber else meta.third
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 58.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(4.dp)) {
                                if (done) {
                                    Icon(Icons.Default.Check, contentDescription = "چیده شد", tint = CreamSoft)
                                } else {
                                    Text(
                                        text = meta.second,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = DeepForest,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                }

                Text(w.feedbackText.fa(), style = MaterialTheme.typography.bodyMedium, color = PersianTileTeal)

                // 2x2 grid so large Persian fonts NEVER clip on narrow screens!
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (rowStart in 0..2 step 2) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            for (i in rowStart..(rowStart + 1)) {
                                val (code, label, col) = pieceMeta[i]
                                Button(
                                    onClick = { onPickPiece(code) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 52.dp)
                                        .testTag("workshop_piece_$code"),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = col, contentColor = CreamSoft)
                                ) {
                                    Text(label, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MarketMiniGameOverlay(
    uiState: GameUiState,
    onToggleOption: (String) -> Unit,
    onSubmit: () -> Unit,
    onCancel: () -> Unit
) {
    val m = uiState.marketGame
    val overBudget = m.selectedTotalCost > m.budgetCap

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DeepForest.copy(alpha = 0.45f))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(14.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp),
            shape = RoundedCornerShape(26.dp),
            colors = CardDefaults.cardColors(containerColor = CreamSurface),
            border = BorderStroke(1.5.dp, WarmAmber)
        ) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "بازار — سفارش ${m.customerName}",
                        style = MaterialTheme.typography.titleLarge,
                        color = DeepForest,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onCancel,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("market_cancel_button")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "بستن", tint = DeepForest)
                    }
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = CreamCard,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "«${m.customerRequest.fa()}»",
                        style = MaterialTheme.typography.bodyMedium,
                        color = DeepForest,
                        modifier = Modifier.padding(12.dp)
                    )
                }

                // Live customer budget counter
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (overBudget) TerracottaClay.copy(alpha = 0.18f) else PersianTileTeal.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, if (overBudget) TerracottaClay else PersianTileTeal),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "جمع سبد: ${m.selectedTotalCost.fa()} از ${m.budgetCap.fa()} سکه",
                            style = MaterialTheme.typography.titleSmall,
                            color = if (overBudget) TerracottaClay else DeepForest
                        )
                        Text(
                            text = "${m.pickedOptionIds.size.fa()} از ۳ کالا",
                            style = MaterialTheme.typography.labelMedium,
                            color = PersianTileTeal
                        )
                    }
                }

                Text(m.feedbackText.fa(), style = MaterialTheme.typography.bodySmall, color = PersianTileTeal)

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    m.goods.forEach { good ->
                        val picked = good.id in m.pickedOptionIds
                        val catBadge = when (good.category) {
                            "ceramic" -> "سفال لعاب‌دار"
                            "glow" -> "نور و فانوس"
                            "botanical" -> "گیاهی باغچه"
                            else -> "صنایع دستی"
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (picked) PersianTileTeal else CreamSoft,
                            border = BorderStroke(1.dp, if (picked) WarmAmber else DeepForest.copy(alpha = 0.2f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable { onToggleOption(good.id) }
                                .testTag("market_option_${good.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = good.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (picked) CreamSoft else DeepForest
                                    )
                                    Text(
                                        text = catBadge,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (picked) CreamSoft.copy(alpha = 0.85f) else PersianTileTeal
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "${good.price.fa()} سکه",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (picked) WarmAmber else TerracottaClay
                                )
                                if (picked) {
                                    Spacer(Modifier.width(6.dp))
                                    Icon(Icons.Default.Check, contentDescription = "انتخاب شد", tint = WarmAmber)
                                }
                            }
                        }
                    }
                }

                Button(
                    onClick = onSubmit,
                    enabled = m.pickedOptionIds.size == 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 54.dp)
                        .testTag("market_submit_button"),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = WarmAmber, contentColor = DeepForest)
                ) {
                    Text(
                        "تحویل ترکیب به همسایه (${m.pickedOptionIds.size.fa()} از ۳)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
fun CareTableOverlay(
    uiState: GameUiState,
    onRotateJarStep: () -> Unit,
    onToggleLid: () -> Unit,
    onSwipeCareStep: () -> Unit,
    onClose: () -> Unit
) {
    val c = uiState.careTable

    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(14.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = CreamSoft.copy(alpha = 0.94f),
            border = BorderStroke(1.dp, WarmAmber),
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "میز مراقبت سه‌بعدی — روتین آواتار",
                        style = MaterialTheme.typography.titleSmall,
                        color = DeepForest,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = when {
                            c.completedRun -> "چراغ میز روشن شد! روتین آواتار با شادی کامل شد."
                            !c.jarLidOpen -> "انگشت را روی ظرف بکش تا بچرخد؛ سپس درِ شش‌ضلعی را باز کن."
                            else -> "حالا انگشت را روی آواتار بکش یا دکمهٔ پایین را بزن تا چراغ میز روشن شود."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = PersianTileTeal
                    )
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("care_table_close_button")
                ) {
                    Icon(Icons.Default.Close, contentDescription = "خروج از میز مراقبت", tint = DeepForest)
                }
            }
        }

        Card(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .widthIn(max = 520.dp),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = CreamSurface.copy(alpha = 0.95f)),
            border = BorderStroke(1.dp, WarmAmber.copy(alpha = 0.7f))
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LinearProgressIndicator(
                    progress = { c.careProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp),
                    color = WarmAmber,
                    trackColor = CreamCard
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onRotateJarStep,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("care_rotate_jar_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Default.RotateRight, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("چرخش ظرف", style = MaterialTheme.typography.labelMedium)
                    }

                    FilledTonalButton(
                        onClick = onToggleLid,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("care_toggle_lid_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Default.OpenInFull, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (c.jarLidOpen) "بستن در" else "باز کردن در", style = MaterialTheme.typography.labelMedium)
                    }
                }

                Button(
                    onClick = onSwipeCareStep,
                    enabled = c.jarLidOpen && !c.completedRun,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 54.dp)
                        .testTag("care_apply_step_button"),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = WarmAmber, contentColor = DeepForest)
                ) {
                    Icon(if (c.lampOn) Icons.Default.Lightbulb else Icons.Default.TouchApp, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (c.completedRun) "چراغ میز روشن شد ✓" else "اجرای مرحلهٔ روتین آواتار",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
fun MissionResultDialog(
    banner: MissionResultBanner,
    onDismiss: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DeepForest.copy(alpha = 0.55f))
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 440.dp),
            shape = RoundedCornerShape(26.dp),
            colors = CardDefaults.cardColors(containerColor = CreamSurface),
            border = BorderStroke(2.dp, WarmAmber)
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (banner.isFestivalUnlocked) Icons.Default.Celebration else Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = WarmAmber,
                    modifier = Modifier.size(44.dp)
                )
                Text(banner.title.fa(), style = MaterialTheme.typography.headlineSmall, color = DeepForest, textAlign = TextAlign.Center)
                Text(banner.subtitle.fa(), style = MaterialTheme.typography.bodyMedium, color = DeepForest.copy(alpha = 0.88f), textAlign = TextAlign.Center)

                if (banner.coinsAwarded > 0) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = DeepForest
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.MonetizationOn, contentDescription = null, tint = WarmAmber)
                            Spacer(Modifier.width(6.dp))
                            Text("+${banner.coinsAwarded.fa()} سکه", style = MaterialTheme.typography.titleMedium, color = CreamSoft)
                        }
                    }
                }

                if (banner.episodeUnlocked != null) {
                    Text(
                        text = "فصلک ${banner.episodeUnlocked.fa()} داستانی باز شد!",
                        style = MaterialTheme.typography.titleSmall,
                        color = PersianTileTeal,
                        fontWeight = FontWeight.Bold
                    )
                }

                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("result_banner_continue_button"),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = WarmAmber, contentColor = DeepForest)
                ) {
                    Text(
                        if (banner.isFestivalUnlocked) "دیدن جشن محله" else "ادامه",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
fun FestivalEndingOverlay(
    uiState: GameUiState,
    onContinuePlaying: () -> Unit,
    onReplaySeason: () -> Unit
) {
    val profile = uiState.activeProfile ?: return
    val chosenItemTitle = uiState.configSync.activeConfig.items
        .firstOrNull { it.id == profile.festivalChoiceItemId }?.title ?: "چیدمان دست‌ساز محله"

    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(16.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = CreamSoft.copy(alpha = 0.94f),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .heightIn(min = 48.dp)
                .clickable(onClick = onContinuePlaying)
                .testTag("festival_skip_button")
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                Text("رد کردن جشن", style = MaterialTheme.typography.labelLarge, color = DeepForest)
            }
        }

        Card(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .widthIn(max = 520.dp),
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = CreamSurface.copy(alpha = 0.96f)),
            border = BorderStroke(2.dp, LanternGlow)
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Default.Celebration, contentDescription = null, tint = WarmAmber, modifier = Modifier.size(46.dp))
                Text(
                    text = "جشنوارهٔ شهر کندو روشن شد!",
                    style = MaterialTheme.typography.headlineMedium,
                    color = DeepForest,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("festival_ending_title")
                )
                Text(
                    text = "آفرین ${profile.nickname}! فانوس‌های بازار و حیاط با تلاش تو روشن شدند. خلاصهٔ انتخاب‌های این فصل:",
                    style = MaterialTheme.typography.bodyMedium,
                    color = DeepForest.copy(alpha = 0.88f),
                    textAlign = TextAlign.Center
                )

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = CreamSoft,
                    border = BorderStroke(1.dp, PersianTileTeal.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("• آیتم برگزیدهٔ غرفهٔ جشنواره: $chosenItemTitle", style = MaterialTheme.typography.bodySmall, color = DeepForest)
                        Text("• تعداد کارهای تکمیل‌شده: ${profile.completedMissions.size.fa()} مأموریت", style = MaterialTheme.typography.bodySmall, color = DeepForest)
                        Text("• آیتم‌های چیده‌شده روی میز و محله: ${profile.inventory.size.fa()} مورد", style = MaterialTheme.typography.bodySmall, color = DeepForest)
                        Text("• موجودی پس‌انداز شده: ${profile.coins.fa()} سکه", style = MaterialTheme.typography.bodySmall, color = PersianTileTeal, fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(Modifier.height(4.dp))

                Button(
                    onClick = onContinuePlaying,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 54.dp)
                        .testTag("festival_continue_button"),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = WarmAmber, contentColor = DeepForest)
                ) {
                    Text("ادامهٔ بازی در محلهٔ روشن", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = onReplaySeason,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("festival_replay_button"),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(Icons.Default.Replay, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("شروع دوبارهٔ فصل", style = MaterialTheme.typography.titleSmall)
                }
            }
        }
    }
}
