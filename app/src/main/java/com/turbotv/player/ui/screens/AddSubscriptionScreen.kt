package com.turbotv.player.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.turbotv.player.data.model.SubscriptionType
import com.turbotv.player.data.model.SyncProgress
import com.turbotv.player.ui.components.ActiveOptionChip
import com.turbotv.player.ui.components.SectionHeader
import com.turbotv.player.ui.components.TvFocusableCard
import com.turbotv.player.ui.theme.LocalTurboPalette
import com.turbotv.player.ui.theme.TurboColors

/**
 * Completely separated screen for «إضافة اشتراك جديد» (Xtream Codes or M3U).
 */
@Composable
fun AddSubscriptionScreen(
    syncProgress: SyncProgress,
    onAddXtream: (name: String, server: String, user: String, pass: String, epg: String, onDone: (Boolean) -> Unit) -> Unit,
    onAddM3u: (name: String, m3uUrl: String, epg: String, onDone: (Boolean) -> Unit) -> Unit,
    onOpenSavedSubs: () -> Unit,
    onDoneNavigateHome: () -> Unit
) {
    val palette = LocalTurboPalette.current
    var type by remember { mutableStateOf(SubscriptionType.XTREAM) }

    var name by remember { mutableStateOf("") }
    var serverUrl by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var m3uUrl by remember { mutableStateOf("") }
    var epgUrl by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            m3uUrl = uri.toString()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SectionHeader(
            title = "إضافة اشتراك جديد",
            trailing = {
                TextButton(onClick = onOpenSavedSubs) {
                    Icon(Icons.Rounded.Subscriptions, null, tint = palette.accent)
                    Spacer(Modifier.width(4.dp))
                    Text("اشتراكاتي المحفوظة", color = palette.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        )

        Text(
            text = "ملحوظة: التطبيق مشغل فقط ولا يحتوي على قنوات جاهزة؛ أضف بيانات اشتراكك الخاص.",
            color = TurboColors.TextSecondary,
            fontSize = 12.sp
        )

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SubscriptionType.entries.forEach { option ->
                ActiveOptionChip(
                    label = option.labelAr,
                    selected = type == option,
                    onClick = {
                        type = option
                        validationError = null
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("اسم الاشتراك (اختياري)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        if (type == SubscriptionType.XTREAM) {
            OutlinedTextField(
                value = serverUrl,
                onValueChange = { serverUrl = it },
                label = { Text("رابط السيرفر (مثال: http://server.com:8080)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text("اسم المستخدم (Username)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("كلمة المرور (Password)") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            OutlinedTextField(
                value = m3uUrl,
                onValueChange = { m3uUrl = it },
                label = { Text("رابط قائمة M3U / M3U8") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            // Smart auto-detection: if user pastes an Xtream get.php M3U link, offer 1-tap upgrade to Xtream API
            val detectedXtream = remember(m3uUrl) { parseXtreamFromM3uUrl(m3uUrl) }
            if (detectedXtream != null) {
                TvFocusableCard(
                    onClick = {
                        serverUrl = detectedXtream.first
                        username = detectedXtream.second
                        password = detectedXtream.third
                        type = SubscriptionType.XTREAM
                        validationError = null
                    },
                    selected = true,
                    cornerRadius = 12.dp
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            "تم اكتشاف سيرفر Xtream Codes داخل الرابط!",
                            color = TurboColors.ActiveBlueLight,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "اضغط هنا للتحويل التلقائي إلى Xtream Codes عشان تحصل على التصنيفات والشعارات والأفلام والمسلسلات وتاريخ الانتهاء بشكل منظم.",
                            color = TurboColors.TextPrimary,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            Button(
                onClick = { filePicker.launch(arrayOf("*/*")) },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = palette.card),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.FolderOpen, null, tint = palette.accent)
                Spacer(Modifier.width(8.dp))
                Text("أو اختر ملف M3U من الجهاز", color = TurboColors.TextPrimary)
            }
        }

        OutlinedTextField(
            value = epgUrl,
            onValueChange = { epgUrl = it },
            label = { Text("رابط دليل البرامج EPG (اختياري)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        validationError?.let {
            Text(it, color = TurboColors.DangerRed, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }

        if (syncProgress.isRunning || syncProgress.completedMessage != null || syncProgress.errorMessage != null) {
            TvFocusableCard(
                onClick = {},
                containerColor = when {
                    syncProgress.errorMessage != null -> TurboColors.DangerRed.copy(alpha = 0.16f)
                    syncProgress.completedMessage != null -> TurboColors.SuccessGreen.copy(alpha = 0.15f)
                    else -> palette.card
                }
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        syncProgress.errorMessage ?: syncProgress.completedMessage ?: syncProgress.stepLabel,
                        color = TurboColors.TextPrimary,
                        fontSize = 13.sp
                    )
                    if (syncProgress.isRunning) {
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { syncProgress.fraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = TurboColors.ActiveBlue
                        )
                    }
                    if (syncProgress.completedMessage != null && !syncProgress.isRunning) {
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = onDoneNavigateHome,
                            colors = ButtonDefaults.buttonColors(containerColor = TurboColors.SuccessGreen),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("تصفح القنوات الآن", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        Button(
            onClick = {
                validationError = null
                if (type == SubscriptionType.XTREAM) {
                    if (serverUrl.isBlank() || username.isBlank() || password.isBlank()) {
                        validationError = "من فضلك أدخل السيرفر واسم المستخدم وكلمة المرور"
                        return@Button
                    }
                    onAddXtream(name, serverUrl, username, password, epgUrl) { }
                } else {
                    if (m3uUrl.isBlank()) {
                        validationError = "من فضلك أدخل رابط M3U أو اختر ملفاً من الجهاز"
                        return@Button
                    }
                    onAddM3u(name, m3uUrl, epgUrl) { }
                }
            },
            enabled = !syncProgress.isRunning,
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = TurboColors.ActiveBlue),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
        ) {
            Text(
                text = if (syncProgress.isRunning) "جاري التحميل..." else "حفظ وتحميل الاشتراك بالكامل",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            )
        }
    }
}

private fun parseXtreamFromM3uUrl(rawUrl: String): Triple<String, String, String>? {
    val trimmed = rawUrl.trim()
    if (!trimmed.contains("get.php", ignoreCase = true) || !trimmed.contains("username=", ignoreCase = true)) {
        return null
    }
    return runCatching {
        val uri = android.net.Uri.parse(trimmed)
        val scheme = uri.scheme ?: return null
        val host = uri.host ?: return null
        val port = if (uri.port > 0) ":${uri.port}" else ""
        val user = uri.getQueryParameter("username")?.takeIf { it.isNotBlank() } ?: return null
        val pass = uri.getQueryParameter("password")?.takeIf { it.isNotBlank() } ?: return null
        Triple("$scheme://$host$port", user, pass)
    }.getOrNull()
}

