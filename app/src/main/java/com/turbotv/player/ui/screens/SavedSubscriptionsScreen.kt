package com.turbotv.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.turbotv.player.data.db.SubscriptionEntity
import com.turbotv.player.data.model.SyncProgress
import com.turbotv.player.ui.components.EmptyStateBox
import com.turbotv.player.ui.components.SectionHeader
import com.turbotv.player.ui.components.TvFocusableCard
import com.turbotv.player.ui.theme.LocalTurboPalette
import com.turbotv.player.ui.theme.TurboColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Completely separated screen for «اشتراكاتي المحفوظة» — kept separate from Add Subscription screen.
 */
@Composable
fun SavedSubscriptionsScreen(
    subscriptions: List<SubscriptionEntity>,
    syncProgress: SyncProgress,
    onActivate: (Long) -> Unit,
    onRefresh: (Long) -> Unit,
    onDelete: (Long) -> Unit,
    onOpenAddNew: () -> Unit,
    onDismissSyncMessage: () -> Unit
) {
    val palette = LocalTurboPalette.current
    val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .padding(16.dp)
    ) {
        SectionHeader(
            title = "اشتراكاتي المحفوظة",
            countBadge = "${subscriptions.size}",
            trailing = {
                Button(
                    onClick = onOpenAddNew,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = TurboColors.ActiveBlue)
                ) {
                    Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("إضافة اشتراك", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        )
        Spacer(Modifier.height(12.dp))

        if (syncProgress.isRunning || syncProgress.completedMessage != null || syncProgress.errorMessage != null) {
            TvFocusableCard(
                onClick = onDismissSyncMessage,
                containerColor = when {
                    syncProgress.errorMessage != null -> TurboColors.DangerRed.copy(alpha = 0.16f)
                    syncProgress.completedMessage != null -> TurboColors.SuccessGreen.copy(alpha = 0.14f)
                    else -> palette.card
                }
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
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
                                .height(5.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = TurboColors.ActiveBlue
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        if (subscriptions.isEmpty()) {
            EmptyStateBox(
                title = "لا توجد اشتراكات محفوظة بعد",
                subtitle = "انتقل إلى شاشة إضافة اشتراك جديد لإدخال بيانات Xtream Codes أو رابط M3U.",
                buttonLabel = "إضافة اشتراك جديد",
                onAction = onOpenAddNew
            )
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 20.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(subscriptions, key = { it.id }) { sub ->
                    val days = sub.remainingDays()
                    val daysText = when {
                        days == null -> "تاريخ الانتهاء غير محدد"
                        days < 0 -> "منتهي منذ ${-days} يوم"
                        days == 0 -> "ينتهي اليوم"
                        else -> "متبقي $days يوم"
                    }
                    TvFocusableCard(
                        onClick = { onActivate(sub.id) },
                        selected = sub.isActive,
                        cornerRadius = 16.dp
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (sub.isActive) {
                                            Row(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(TurboColors.ActiveBlue)
                                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(13.dp))
                                                Spacer(Modifier.width(3.dp))
                                                Text("مفعّل", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            }
                                            Spacer(Modifier.width(8.dp))
                                        }
                                        Text(sub.name, color = TurboColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        "${sub.type} • $daysText",
                                        color = if (days != null && days <= 5) TurboColors.WarningAmber else TurboColors.SuccessGreen,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Row {
                                    IconButton(onClick = { onRefresh(sub.id) }) {
                                        Icon(Icons.Rounded.Refresh, "تحديث", tint = palette.accent)
                                    }
                                    IconButton(onClick = { onDelete(sub.id) }) {
                                        Icon(Icons.Rounded.Delete, "حذف", tint = TurboColors.DangerRed)
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "مباشر: ${sub.liveCount}   •   أفلام: ${sub.movieCount}   •   مسلسلات: ${sub.seriesCount}   •   تصنيفات: ${sub.categoryCount}",
                                color = TurboColors.TextSecondary,
                                fontSize = 12.sp
                            )
                            if (sub.lastSyncMillis > 0L) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "آخر تحديث: ${dateFmt.format(Date(sub.lastSyncMillis))}",
                                    color = TurboColors.TextSecondary,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
