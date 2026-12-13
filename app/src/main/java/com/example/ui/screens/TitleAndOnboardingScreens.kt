package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.model.AvatarStyle
import com.example.model.ProfileMode
import com.example.ui.theme.CreamSoft
import com.example.ui.theme.CreamSurface
import com.example.ui.theme.DeepForest
import com.example.ui.theme.PersianTileTeal
import com.example.ui.theme.TerracottaClay
import com.example.ui.theme.WarmAmber
import com.example.ui.theme.fa
import com.example.viewmodel.GameUiState

@Composable
fun TitleOverlayScreen(
    uiState: GameUiState,
    onStartOrContinue: () -> Unit,
    onNewProfile: () -> Unit,
    onOpenGuide: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenProfileSwitcher: () -> Unit
) {
    val activeProfile = uiState.activeProfile
    val world = uiState.configSync.activeConfig.world

    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        // Subtle non-intrusive top status chip & quick icons — leaves center 3D courtyard completely clear!
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = CreamSoft.copy(alpha = 0.92f),
                border = BorderStroke(1.dp, PersianTileTeal.copy(alpha = 0.45f)),
                shadowElevation = 3.dp
            ) {
                Text(
                    text = uiState.configSync.source.persianBadge,
                    style = MaterialTheme.typography.labelMedium,
                    color = DeepForest,
                    modifier = Modifier
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("config_source_badge")
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    shape = CircleShape,
                    color = CreamSoft.copy(alpha = 0.92f),
                    shadowElevation = 3.dp
                ) {
                    IconButton(
                        onClick = onOpenGuide,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("title_guide_button")
                    ) {
                        Icon(Icons.Default.HelpOutline, contentDescription = "راهنمای کوتاه", tint = DeepForest)
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = CreamSoft.copy(alpha = 0.92f),
                    shadowElevation = 3.dp
                ) {
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("title_settings_button")
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = "تنظیمات", tint = DeepForest)
                    }
                }
            }
        }

        // Compact bottom start sheet: keeps 3D avatar, fountain, trees & cutaway home fully visible above
        Card(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .widthIn(max = 500.dp)
                .testTag("compact_start_sheet"),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = CreamSurface.copy(alpha = 0.96f)),
            border = BorderStroke(1.5.dp, WarmAmber.copy(alpha = 0.8f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = world.title,
                            style = MaterialTheme.typography.headlineMedium,
                            color = DeepForest,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = world.notice.ifEmpty { "حیاط غروب، کارهای محله و جشن فانوس‌ها" },
                            style = MaterialTheme.typography.bodySmall,
                            color = DeepForest.copy(alpha = 0.82f)
                        )
                    }
                }

                if (activeProfile != null) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = CreamSoft,
                        border = BorderStroke(1.dp, PersianTileTeal.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable(onClick = onOpenProfileSwitcher)
                            .testTag("title_profile_chip")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(Color(activeProfile.avatarStyle.tunicHex)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.Face, contentDescription = null, tint = CreamSoft, modifier = Modifier.size(18.dp))
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "${activeProfile.nickname} • فصلک ${activeProfile.episode.fa()} • ${activeProfile.coins.fa()} سکه",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = DeepForest,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            Text(
                                text = "تغییر",
                                style = MaterialTheme.typography.labelMedium,
                                color = TerracottaClay
                            )
                        }
                    }
                }

                // Primary CTA + compact secondary profile action
                Button(
                    onClick = onStartOrContinue,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("start_game_button"),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = WarmAmber,
                        contentColor = DeepForest
                    )
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (activeProfile != null) "ادامهٔ بازی در حیاط" else "ورود به حیاط شهر کندو",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onNewProfile,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("new_profile_button"),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, PersianTileTeal)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, tint = PersianTileTeal, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("پروفایل جدید", color = DeepForest)
                    }
                    if (uiState.saveEnvelope.profiles.size > 1) {
                        OutlinedButton(
                            onClick = onOpenProfileSwitcher,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("switch_profile_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("پروفایل‌ها (${uiState.saveEnvelope.profiles.size.fa()})")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CreateProfileScreen(
    startingCoins: Int,
    onCreate: (String, ProfileMode, AvatarStyle) -> Unit,
    onBack: () -> Unit
) {
    var nickname by remember { mutableStateOf("") }
    var selectedMode by remember { mutableStateOf(ProfileMode.FAMILY) }
    var selectedStyle by remember { mutableStateOf(AvatarStyle.POTTER_TEAL) }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = CreamSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(20.dp)
                .widthIn(max = 560.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("create_profile_back")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "بازگشت", tint = DeepForest)
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "ساخت پروفایل محلی (بدون ثبت‌نام)",
                    style = MaterialTheme.typography.headlineSmall,
                    color = DeepForest
                )
            }

            Spacer(Modifier.height(8.dp))
            Text(
                text = "فقط یک نام مستعار و سبک آواتار خیالی انتخاب کن؛ نیازی به نام واقعی، شماره یا عکس نیست. هر پروفایل سکه و داستان مستقل دارد.",
                style = MaterialTheme.typography.bodyMedium,
                color = DeepForest.copy(alpha = 0.8f)
            )

            Spacer(Modifier.height(18.dp))

            OutlinedTextField(
                value = nickname,
                onValueChange = { if (it.length <= 20) nickname = it },
                label = { Text("نام مستعار بازیکن") },
                placeholder = { Text("مثلاً: نیما، گل‌نار یا سفالگر") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("nickname_input"),
                shape = RoundedCornerShape(16.dp)
            )

            Spacer(Modifier.height(20.dp))
            Text("حالت بازی را انتخاب کن:", style = MaterialTheme.typography.titleMedium, color = DeepForest)
            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ModeChoiceCard(
                    title = "خانواده و کودک",
                    subtitle = "راهنمای مرحله‌ای، امکان رد تایمر، بدون لینک تجاری",
                    selected = selectedMode == ProfileMode.FAMILY,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("mode_family_card"),
                    onClick = { selectedMode = ProfileMode.FAMILY }
                )
                ModeChoiceCard(
                    title = "بزرگسال",
                    subtitle = "مدیریت غرفه، سفارش‌های ترکیبی و بخش اختیاری مراقبت شخصی",
                    selected = selectedMode == ProfileMode.ADULT,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("mode_adult_card"),
                    onClick = { selectedMode = ProfileMode.ADULT }
                )
            }

            Spacer(Modifier.height(20.dp))
            Text("لباس و کلاه آواتار سه‌بعدی:", style = MaterialTheme.typography.titleMedium, color = DeepForest)
            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AvatarStyle.entries.forEach { style ->
                    val isSel = style == selectedStyle
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (isSel) WarmAmber.copy(alpha = 0.25f) else CreamSoft)
                            .border(
                                width = if (isSel) 2.dp else 1.dp,
                                color = if (isSel) WarmAmber else DeepForest.copy(alpha = 0.15f),
                                shape = RoundedCornerShape(16.dp)
                            )
                            .clickable { selectedStyle = style }
                            .padding(vertical = 12.dp, horizontal = 6.dp)
                            .testTag("avatar_style_${style.key}")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(Color(style.tunicHex))
                                .border(3.dp, Color(style.scarfHex), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSel) {
                                Icon(Icons.Default.Check, contentDescription = null, tint = CreamSoft, modifier = Modifier.size(20.dp))
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = style.persianTitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = DeepForest,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            Spacer(Modifier.height(28.dp))

            Button(
                onClick = { onCreate(nickname, selectedMode, selectedStyle) },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .testTag("confirm_create_profile_button"),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(containerColor = WarmAmber, contentColor = DeepForest)
            ) {
                Text(
                    text = "ورود به شهر کندو با ${startingCoins.fa()} سکه",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun ModeChoiceCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) PersianTileTeal.copy(alpha = 0.16f) else CreamSoft
        ),
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) PersianTileTeal else DeepForest.copy(alpha = 0.16f)
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = DeepForest, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = DeepForest.copy(alpha = 0.78f))
        }
    }
}

@Composable
fun QuickGuideDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("راهنمای کوتاه شهر کندو", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("۱) روی هر مکان سه‌بعدی در حیاط محله (خانه، باغ، کارگاه، بازار) بزن تا آواتار به آنجا برود و مسیر روشن شود.")
                Text("۲) با شیفت باغ، سفارش دقیق کارگاه و چیدمان بازار سکهٔ درون‌بازی بگیر. در هوای بارانی مسیر کوتاه باغ بسته است اما سفارش گل و بازار پاداش بیشتری دارند.")
                Text("۳) با سکه‌ها ظرف مراقبت، گلدان لعاب‌دار و فانوس بخر؛ در نمای نزدیک میز مراقبت ظرف سه‌بعدی را با کشیدن انگشت بچرخان، درِ شش‌ضلعی را باز کن و چراغ میز را روشن کن.")
                Text("۴) پس از عبور از سه فصلک داستانی، چراغ‌های شب جشنواره روشن می‌شوند و خلاصهٔ انتخاب‌هایت نمایش داده می‌شود.")
            }
        },
        confirmButton = {
            Button(onClick = onDismiss, modifier = Modifier.testTag("guide_close_button")) {
                Text("متوجه شدم")
            }
        }
    )
}

@Composable
fun ProfileSwitcherDialog(
    uiState: GameUiState,
    onSelect: (String) -> Unit,
    onCreateNew: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("پروفایل‌های محلی روی این گوشی") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                uiState.saveEnvelope.profiles.forEach { p ->
                    val isActive = p.profileId == uiState.activeProfile?.profileId
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isActive) WarmAmber.copy(alpha = 0.25f) else CreamSoft,
                        border = BorderStroke(1.dp, if (isActive) WarmAmber else DeepForest.copy(alpha = 0.15f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(p.profileId) }
                            .testTag("profile_row_${p.nickname}")
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(p.nickname, style = MaterialTheme.typography.titleSmall, color = DeepForest)
                                Text(
                                    "${p.mode.persianLabel} • ${p.coins.fa()} سکه • فصلک ${p.episode.fa()}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PersianTileTeal
                                )
                            }
                            if (isActive) {
                                Icon(Icons.Default.Check, contentDescription = "فعال", tint = DeepForest)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            FilledTonalButton(onClick = onCreateNew, modifier = Modifier.testTag("switcher_new_profile")) {
                Text("پروفایل جدید")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("بستن") }
        }
    )
}

@Composable
fun AdultGateDialog(
    onPassed: () -> Unit,
    onDismiss: () -> Unit
) {
    // Real adult gate challenge (arithmetic check, not a trivial "I am 18+" checkbox)
    val a = remember { 7 }
    val b = remember { 8 }
    val expected = a * b
    var answer by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Lock, contentDescription = null, tint = PersianTileTeal) },
        title = { Text("تأیید ورود بزرگسال") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("برای خروج از بخش کودک و ورود به مدیریت بزرگسال، حاصل ضرب زیر را وارد کن:")
                Text(
                    text = "$a × $b = ؟",
                    style = MaterialTheme.typography.headlineSmall,
                    color = DeepForest,
                    fontWeight = FontWeight.Bold
                )
                OutlinedTextField(
                    value = answer,
                    onValueChange = { answer = it.filter { ch -> ch.isDigit() } },
                    singleLine = true,
                    label = { Text("پاسخ عددی") },
                    modifier = Modifier.testTag("adult_gate_input")
                )
                if (errorMsg != null) {
                    Text(errorMsg!!, color = TerracottaClay, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (answer.toIntOrNull() == expected) {
                        onPassed()
                    } else {
                        errorMsg = "پاسخ درست نیست؛ دوباره حساب کن."
                    }
                },
                modifier = Modifier.testTag("adult_gate_confirm")
            ) {
                Text("تأیید")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("انصراف") }
        }
    )
}

@Composable
fun SaveCorruptionRecoveryDialog(
    reason: String,
    hasBackup: Boolean,
    onRecoverBackup: () -> Unit,
    onResetClean: () -> Unit
) {
    AlertDialog(
        onDismissRequest = {},
        icon = { Icon(Icons.Default.Warning, contentDescription = null, tint = TerracottaClay) },
        title = { Text("بازیابی فایل ذخیرهٔ محلی") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(reason)
                Text(
                    if (hasBackup) {
                        "یک نسخهٔ پشتیبان سالم روی گوشی موجود است. می‌توانی آن را بازیابی کنی یا ذخیرهٔ تازه بسازی."
                    } else {
                        "نسخهٔ پشتیبانی یافت نشد؛ می‌توانی بدون ارسال هیچ داده‌ای، ذخیرهٔ تازه بسازی."
                    }
                )
            }
        },
        confirmButton = {
            if (hasBackup) {
                Button(
                    onClick = onRecoverBackup,
                    modifier = Modifier.testTag("recover_backup_button")
                ) {
                    Icon(Icons.Default.Restore, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("بازیابی از پشتیبان")
                }
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onResetClean,
                modifier = Modifier.testTag("reset_save_button")
            ) {
                Text("شروع ذخیرهٔ تازه")
            }
        }
    )
}
