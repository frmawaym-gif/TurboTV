package com.turbotv.player.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.turbotv.player.data.db.CategoryEntity
import com.turbotv.player.data.db.ProfileEntity
import com.turbotv.player.data.model.AppThemeId
import com.turbotv.player.data.model.ArabicDialect
import com.turbotv.player.data.model.BufferProfile
import com.turbotv.player.data.model.SortMode
import com.turbotv.player.data.model.SubtitleMode
import com.turbotv.player.data.model.VideoScaleMode
import com.turbotv.player.data.prefs.PlayerSettings
import com.turbotv.player.translation.ModelDownloadState
import com.turbotv.player.translation.SpeechModelRegistry
import com.turbotv.player.translation.SpeechModelSpec
import com.turbotv.player.ui.components.ActiveOptionChip
import com.turbotv.player.ui.components.OrangeDownloadButton
import com.turbotv.player.ui.components.PinDialog
import com.turbotv.player.ui.components.SectionHeader
import com.turbotv.player.ui.components.TvFocusableCard
import com.turbotv.player.ui.theme.LocalTurboPalette
import com.turbotv.player.ui.theme.TurboColors

/**
 * Single unified «إعدادات المشغل» screen holding EVERYTHING cleanly organized.
 * Active selections are BLUE with ✓ checkmark. All download buttons are distinctive ORANGE.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: PlayerSettings,
    profiles: List<ProfileEntity>,
    allCategories: List<CategoryEntity>,
    modelState: ModelDownloadState,
    onSetTheme: (AppThemeId) -> Unit,
    onSetSortMode: (SortMode) -> Unit,
    onSetAutoRefreshHours: (Int) -> Unit,
    onSetBufferProfile: (BufferProfile) -> Unit,
    onSetLowNetMode: (Boolean) -> Unit,
    onSetHwDecoder: (Boolean) -> Unit,
    onSetAutoReconnect: (Boolean) -> Unit,
    onSetAutoPlayNext: (Boolean) -> Unit,
    onSetScaleMode: (VideoScaleMode) -> Unit,
    onSetSleepTimer: (Int) -> Unit,
    onSetSubtitleMode: (SubtitleMode) -> Unit,
    onSetDialect: (ArabicDialect) -> Unit,
    onSetCaptionFontSize: (Float) -> Unit,
    onSetLiveTranslationEnabled: (Boolean) -> Unit,
    onSelectSpeechModel: (String) -> Unit,
    onDownloadSpeechModel: (SpeechModelSpec) -> Unit,
    onDeleteSpeechModel: (String) -> Unit,
    onDownloadMlKitArabic: () -> Unit,
    onSwitchProfile: (Long) -> Unit,
    onAddProfile: (String, Long) -> Unit,
    onDeleteProfile: (ProfileEntity) -> Unit,
    onSetParentalPin: (String) -> Unit,
    onSetCategoryHidden: (Long, Boolean) -> Unit,
    onSetCategoryLocked: (Long, Boolean) -> Unit,
    onExportBackup: (android.net.Uri) -> Unit,
    onImportBackup: (android.net.Uri) -> Unit,
    onOpenSavedSubs: () -> Unit,
    onOpenAddSub: () -> Unit
) {
    val palette = LocalTurboPalette.current
    var showPinSetup by remember { mutableStateOf(false) }
    var showAddProfile by remember { mutableStateOf(false) }
    var showCategoriesManager by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) onExportBackup(uri)
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onImportBackup(uri)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader("إعدادات المشغل")
            Spacer(Modifier.height(4.dp))
            Text(
                "كل الإعدادات في شاشة واحدة — الاختيار المفعّل باللون الأزرق مع ✓ وأزرار التنزيل باللون البرتقالي.",
                color = TurboColors.TextSecondary,
                fontSize = 12.sp
            )
        }

        // 1. Subscriptions & Auto Refresh
        item {
            SettingsCard("الاشتراكات والتحديث التلقائي") {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = onOpenSavedSubs,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.surface),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Subscriptions, null, tint = palette.accent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("اشتراكاتي", color = TurboColors.TextPrimary, fontSize = 12.sp)
                    }
                    Button(
                        onClick = onOpenAddSub,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = TurboColors.ActiveBlue),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("إضافة اشتراك", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text("فترة التحديث التلقائي للكتالوج", color = TurboColors.TextSecondary, fontSize = 12.sp)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0 to "يدوي", 6 to "كل 6 ساعات", 12 to "كل 12 ساعة", 24 to "يوميًا", 72 to "كل 3 أيام").forEach { (h, label) ->
                        ActiveOptionChip(
                            label = label,
                            selected = settings.autoRefreshHours == h,
                            onClick = { onSetAutoRefreshHours(h) }
                        )
                    }
                }
            }
        }

        // 2. Playback & Anti-buffering
        item {
            SettingsCard("التشغيل ومنع التقطيع") {
                SettingToggleRow(
                    title = "إعادة اتصال تلقائية فورية (دون توقف)",
                    subtitle = "يحاول إعادة القناة تلقائيًا عند قطع النت أو تعليق السيرفر أو تجمد الصورة",
                    checked = settings.autoReconnect,
                    onCheckedChange = onSetAutoReconnect
                )
                SettingToggleRow(
                    title = "وضع نت ضعيف",
                    subtitle = "بفر أطول وجودة ثابتة أهدى للعمل على أقل سرعة إنترنت ممكنة",
                    checked = settings.lowNetMode,
                    onCheckedChange = onSetLowNetMode
                )
                SettingToggleRow(
                    title = "فك التشفير بالعتاد (Hardware Decoder)",
                    subtitle = "أداء أسرع وسخونة أقل على معظم الشاشات والموبايلات",
                    checked = settings.hwDecoder,
                    onCheckedChange = onSetHwDecoder
                )
                SettingToggleRow(
                    title = "تشغيل الحلقة التالية تلقائيًا للمسلسلات",
                    subtitle = "الانتقال التلقائي بعد انتهاء الحلقة الحالية",
                    checked = settings.autoPlayNextEpisode,
                    onCheckedChange = onSetAutoPlayNext
                )

                Spacer(Modifier.height(8.dp))
                Text("حجم البفر (Buffer)", color = TurboColors.TextSecondary, fontSize = 12.sp)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    BufferProfile.entries.forEach { bp ->
                        ActiveOptionChip(
                            label = bp.labelAr,
                            selected = settings.bufferProfile == bp,
                            onClick = { onSetBufferProfile(bp) }
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                Text("أبعاد الصورة الافتراضية", color = TurboColors.TextSecondary, fontSize = 12.sp)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    VideoScaleMode.entries.forEach { mode ->
                        ActiveOptionChip(
                            label = mode.labelAr,
                            selected = settings.videoScaleMode == mode,
                            onClick = { onSetScaleMode(mode) }
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                Text("ترتيب القنوات الافتراضي", color = TurboColors.TextSecondary, fontSize = 12.sp)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SortMode.entries.forEach { mode ->
                        ActiveOptionChip(
                            label = mode.labelAr,
                            selected = settings.sortMode == mode,
                            onClick = { onSetSortMode(mode) }
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                Text("مؤقت النوم التلقائي", color = TurboColors.TextSecondary, fontSize = 12.sp)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0 to "إيقاف", 15 to "15 د", 30 to "30 د", 60 to "60 د", 90 to "90 د").forEach { (min, label) ->
                        ActiveOptionChip(
                            label = label,
                            selected = settings.sleepTimerMinutes == min,
                            onClick = { onSetSleepTimer(min) }
                        )
                    }
                }
            }
        }

        // 3. On-Device Live Audio Translation
        item {
            SettingsCard("الترجمة الفورية المحلية (بدون إنترنت أو سيرفر خارجي)") {
                Text(
                    "تُعالَج الترجمة الصوتية محليًا بالكامل على جهازك، دون إرسال صوت القناة لأي خدمة خارجية، وتعمل بصمت في الخلفية بعد تفعيلها.",
                    color = TurboColors.TextSecondary,
                    fontSize = 12.sp
                )
                Spacer(Modifier.height(8.dp))
                SettingToggleRow(
                    title = "تفعيل الترجمة الفورية بالخلفية",
                    subtitle = "تشتغل تلقائيًا بصمت مع كل قناة دون رسائل متكررة",
                    checked = settings.liveTranslationEnabled,
                    onCheckedChange = onSetLiveTranslationEnabled
                )

                Spacer(Modifier.height(8.dp))
                Text("وضع الترجمة", color = TurboColors.TextSecondary, fontSize = 12.sp)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SubtitleMode.entries.forEach { m ->
                        ActiveOptionChip(
                            label = m.labelAr,
                            selected = settings.subtitleMode == m,
                            onClick = { onSetSubtitleMode(m) }
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                Text("لهجة الترجمة", color = TurboColors.TextSecondary, fontSize = 12.sp)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ArabicDialect.entries.forEach { d ->
                        ActiveOptionChip(
                            label = d.labelAr,
                            selected = settings.arabicDialect == d,
                            onClick = { onSetDialect(d) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                Text(
                    "حجم خط شريط الترجمة: ${settings.captionFontSizeSp.toInt()}sp",
                    color = TurboColors.TextSecondary,
                    fontSize = 12.sp
                )
                Slider(
                    value = settings.captionFontSizeSp,
                    onValueChange = onSetCaptionFontSize,
                    valueRange = 11f..24f,
                    colors = SliderDefaults.colors(
                        thumbColor = TurboColors.ActiveBlue,
                        activeTrackColor = TurboColors.ActiveBlue
                    )
                )
                // Preview of compact transparent bottom caption bar
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black.copy(alpha = 0.42f))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (settings.arabicDialect == ArabicDialect.EGYPTIAN)
                            "إحنا مش هنستنى، يلا نبدأ دلوقتي!"
                        else
                            "نحن لن ننتظر، هيا نبدأ الآن!",
                        color = Color.White,
                        fontSize = settings.captionFontSizeSp.sp
                    )
                }

                Spacer(Modifier.height(14.dp))
                Text("نماذج التعرف الصوتي المحلية", color = TurboColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Spacer(Modifier.height(8.dp))

                SpeechModelRegistry.models.forEach { spec ->
                    val installed = modelState.installedIds.contains(spec.id)
                    val isSelected = settings.selectedSpeechModelId == spec.id
                    val isDownloading = modelState.downloadingId == spec.id

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = palette.surface,
                        border = BorderStroke(
                            if (isSelected && installed) 2.dp else 1.dp,
                            if (isSelected && installed) TurboColors.ActiveBlue else TurboColors.BorderSubtle
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 5.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(spec.titleAr, color = TurboColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    Text(spec.descAr, color = TurboColors.TextSecondary, fontSize = 11.sp)
                                }
                                if (installed) {
                                    IconButton(onClick = { onDeleteSpeechModel(spec.id) }) {
                                        Icon(Icons.Rounded.Delete, "حذف النموذج", tint = TurboColors.DangerRed)
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            if (installed) {
                                ActiveOptionChip(
                                    label = if (isSelected) "مُفعّل حاليًا" else "تفعيل هذا النموذج",
                                    selected = isSelected,
                                    onClick = { onSelectSpeechModel(spec.id) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            } else {
                                val pctLabel = if (isDownloading) {
                                    "جاري التنزيل ${"%.1f".format(modelState.downloadedMb)} / ${"%.1f".format(modelState.totalMb)} ميجا"
                                } else {
                                    "تنزيل النموذج"
                                }
                                OrangeDownloadButton(
                                    label = pctLabel,
                                    sizeLabel = spec.sizeLabelAr,
                                    isDownloading = isDownloading,
                                    progress = modelState.progress,
                                    onClick = { onDownloadSpeechModel(spec) }
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
                if (modelState.mlKitArabicInstalled) {
                    ActiveOptionChip(
                        label = "حزمة الترجمة العربية المحلية جاهزة",
                        selected = true,
                        onClick = {},
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    OrangeDownloadButton(
                        label = if (modelState.mlKitDownloading) "جاري تنزيل حزمة الترجمة..." else "تنزيل حزمة الترجمة العربية المحلية (EN→AR)",
                        sizeLabel = "~30 ميجابايت",
                        isDownloading = modelState.mlKitDownloading,
                        progress = 0.5f,
                        onClick = onDownloadMlKitArabic
                    )
                }

                modelState.errorText?.let { err ->
                    Spacer(Modifier.height(6.dp))
                    Text(err, color = TurboColors.DangerRed, fontSize = 12.sp)
                }
            }
        }

        // 4. 6 Color Themes
        item {
            SettingsCard("ثيمات ألوان الواجهة (6 ثيمات داكنة)") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppThemeId.entries.forEach { t ->
                        val active = settings.themeId == t
                        TvFocusableCard(
                            onClick = { onSetTheme(t) },
                            selected = active,
                            containerColor = Color(t.cardHex),
                            cornerRadius = 12.dp
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(Color(t.primaryHex))
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(t.labelAr, color = TurboColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                if (active) {
                                    Spacer(Modifier.width(6.dp))
                                    Icon(Icons.Rounded.Check, null, tint = TurboColors.ActiveBlueLight, modifier = Modifier.size(15.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        // 5. Profiles
        item {
            SettingsCard("الملفات الشخصية (مفضلة منفصلة لكل شخص)") {
                profiles.forEach { profile ->
                    val active = profile.id == settings.activeProfileId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(Color(profile.avatarColorHex)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Person, null, tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.width(10.dp))
                            Text(profile.name, color = TurboColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                        }
                        ActiveOptionChip(
                            label = if (active) "نشط" else "تبديل",
                            selected = active,
                            onClick = { onSwitchProfile(profile.id) }
                        )
                        if (!profile.isDefault) {
                            IconButton(onClick = { onDeleteProfile(profile) }) {
                                Icon(Icons.Rounded.Delete, null, tint = TurboColors.DangerRed)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { showAddProfile = true },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = TurboColors.ActiveBlue),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Add, null)
                    Spacer(Modifier.width(6.dp))
                    Text("إضافة ملف شخصي جديد", fontWeight = FontWeight.Bold)
                }
            }
        }

        // 6. Parental Lock & Hidden Categories
        item {
            SettingsCard("القفل الأبوي وإخفاء التصنيفات") {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { showPinSetup = true },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = TurboColors.ActiveBlue),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Lock, null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (settings.isParentalPinSet) "تغيير الرقم السري" else "تعيين رقم سري", fontSize = 12.sp)
                    }
                    Button(
                        onClick = { showCategoriesManager = true },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.surface),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.VisibilityOff, null, tint = palette.accent, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("إدارة التصنيفات (${allCategories.size})", color = TurboColors.TextPrimary, fontSize = 12.sp)
                    }
                }
            }
        }

        // 7. Backup Export & Import
        item {
            SettingsCard("النسخ الاحتياطي (تصدير واستيراد)") {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { exportLauncher.launch("turbotv_backup.json") },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = TurboColors.ActiveBlue),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.FileUpload, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("تصدير نسخة", fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.surface),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.FileDownload, null, tint = palette.accent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("استيراد نسخة", color = TurboColors.TextPrimary)
                    }
                }
            }
        }

        // 8. About / Player-Only Notice
        item {
            SettingsCard("عن TurboTV") {
                Text(
                    "مشغل IPTV عربي احترافي بدون إعلانات.\n" +
                        "ملحوظة مهمة: البرنامج مشغل فقط، ويحتاج اشتراك IPTV خاص بالمستخدم، ولا يحتوي على قنوات جاهزة.",
                    color = TurboColors.TextSecondary,
                    fontSize = 12.sp
                )
            }
        }
    }

    if (showPinSetup) {
        PinDialog(
            title = "إعداد الرقم السري الأبوي",
            subtitle = "أدخل 4 إلى 6 أرقام لحماية التصنيفات المختارة",
            onConfirm = { pin ->
                onSetParentalPin(pin)
                showPinSetup = false
            },
            onDismiss = { showPinSetup = false }
        )
    }

    if (showAddProfile) {
        var newName by remember { mutableStateOf("") }
        val colors = listOf(0xFF2563EB, 0xFF10B981, 0xFFD97706, 0xFFE11D48, 0xFF7C3AED)
        var pickedColor by remember { mutableStateOf(colors.first()) }
        Dialog(onDismissRequest = { showAddProfile = false }) {
            Surface(shape = RoundedCornerShape(16.dp), color = palette.surface, border = BorderStroke(1.dp, TurboColors.BorderSubtle)) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text("إضافة ملف شخصي", color = TurboColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("الاسم (مثال: الأطفال، أحمد)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        colors.forEach { c ->
                            TvFocusableCard(
                                onClick = { pickedColor = c },
                                selected = pickedColor == c,
                                containerColor = Color(c),
                                cornerRadius = 20.dp,
                                modifier = Modifier.size(34.dp)
                            ) {}
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { showAddProfile = false }) { Text("إلغاء", color = TurboColors.TextSecondary) }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = {
                                onAddProfile(newName, pickedColor)
                                showAddProfile = false
                            },
                            enabled = newName.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = TurboColors.ActiveBlue)
                        ) { Text("حفظ", color = Color.White, fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }
    }

    if (showCategoriesManager) {
        Dialog(onDismissRequest = { showCategoriesManager = false }) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = palette.surface,
                border = BorderStroke(1.dp, TurboColors.BorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("إخفاء أو قفل التصنيفات", color = TurboColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Spacer(Modifier.height(10.dp))
                    LazyColumn(modifier = Modifier.height(340.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(allCategories, key = { it.id }) { cat ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.card)
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(cat.name, color = TurboColors.TextPrimary, fontSize = 13.sp, maxLines = 1)
                                    Text(cat.kind, color = TurboColors.TextSecondary, fontSize = 10.sp)
                                }
                                IconButton(onClick = { onSetCategoryLocked(cat.id, !cat.isLocked) }) {
                                    Icon(
                                        Icons.Rounded.Lock,
                                        "قفل",
                                        tint = if (cat.isLocked) TurboColors.WarningAmber else TurboColors.TextSecondary
                                    )
                                }
                                IconButton(onClick = { onSetCategoryHidden(cat.id, !cat.isHidden) }) {
                                    Icon(
                                        if (cat.isHidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        "إخفاء",
                                        tint = if (cat.isHidden) TurboColors.DangerRed else TurboColors.TextSecondary
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = { showCategoriesManager = false }, modifier = Modifier.align(Alignment.End)) {
                        Text("تم", color = TurboColors.ActiveBlueLight, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = LocalTurboPalette.current.card,
        border = BorderStroke(1.dp, TurboColors.BorderSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(title, color = TurboColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = TurboColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = TurboColors.TextSecondary, fontSize = 11.sp)
        }
        Spacer(Modifier.width(10.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = TurboColors.ActiveBlue
            )
        )
    }
}
