package com.turbotv.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.turbotv.player.data.db.FavoriteItemEntity
import com.turbotv.player.data.db.ProfileEntity
import com.turbotv.player.data.db.SubscriptionEntity
import com.turbotv.player.data.db.WatchHistoryEntity
import com.turbotv.player.data.model.SyncProgress
import com.turbotv.player.ui.components.ChannelLogo
import com.turbotv.player.ui.components.EmptyStateBox
import com.turbotv.player.ui.components.SectionHeader
import com.turbotv.player.ui.components.TvFocusableCard
import com.turbotv.player.ui.theme.LocalTurboPalette
import com.turbotv.player.ui.theme.TurboColors

@Composable
fun HomeScreen(
    activeSub: SubscriptionEntity?,
    profiles: List<ProfileEntity>,
    activeProfileId: Long,
    continueWatching: List<WatchHistoryEntity>,
    recentLive: List<WatchHistoryEntity>,
    favorites: List<FavoriteItemEntity>,
    syncProgress: SyncProgress,
    onSwitchProfile: (Long) -> Unit,
    onOpenLive: () -> Unit,
    onOpenMovies: () -> Unit,
    onOpenSeries: () -> Unit,
    onOpenSavedSubs: () -> Unit,
    onOpenAddSub: () -> Unit,
    onRefreshActive: (Long) -> Unit,
    onPlayHistory: (WatchHistoryEntity) -> Unit,
    onPlayFavorite: (FavoriteItemEntity) -> Unit,
    onDismissSyncMessage: () -> Unit
) {
    val palette = LocalTurboPalette.current

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Header banner with active subscription + remaining days + profile chip
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        Brush.horizontalGradient(
                            listOf(palette.primary.copy(alpha = 0.28f), palette.surface)
                        )
                    )
                    .padding(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "TurboTV",
                                color = palette.accent,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = activeSub?.name ?: "مشغل IPTV عربي سريع بدون إعلانات",
                                color = TurboColors.TextPrimary,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (activeSub != null) {
                                val days = activeSub.remainingDays()
                                val subInfo = when {
                                    days == null -> activeSub.type
                                    days < 0 -> "منتهي منذ ${-days} يوم"
                                    days == 0 -> "ينتهي اليوم"
                                    else -> "متبقي $days يوم"
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "${activeSub.status.ifBlank { "نشط" }} • $subInfo",
                                    color = if (days != null && days <= 5) TurboColors.WarningAmber else TurboColors.SuccessGreen,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        if (activeSub != null) {
                            TvFocusableCard(
                                onClick = { onRefreshActive(activeSub.id) },
                                containerColor = Color.White.copy(alpha = 0.08f),
                                cornerRadius = 12.dp
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.Refresh, null, tint = TurboColors.TextPrimary, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("تحديث", color = TurboColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    // Profile Switcher Row
                    if (profiles.size > 1) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(profiles, key = { it.id }) { profile ->
                                val active = profile.id == activeProfileId
                                TvFocusableCard(
                                    onClick = { onSwitchProfile(profile.id) },
                                    selected = active,
                                    cornerRadius = 20.dp
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(20.dp)
                                                .clip(CircleShape)
                                                .background(Color(profile.avatarColorHex)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Rounded.Person, null, tint = Color.White, modifier = Modifier.size(13.dp))
                                        }
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = profile.name,
                                            color = TurboColors.TextPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Sync Progress / Completion Banner
        if (syncProgress.isRunning || syncProgress.completedMessage != null || syncProgress.errorMessage != null) {
            item {
                TvFocusableCard(
                    onClick = onDismissSyncMessage,
                    containerColor = when {
                        syncProgress.errorMessage != null -> TurboColors.DangerRed.copy(alpha = 0.16f)
                        syncProgress.completedMessage != null -> TurboColors.SuccessGreen.copy(alpha = 0.14f)
                        else -> palette.card
                    }
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = syncProgress.errorMessage ?: syncProgress.completedMessage ?: syncProgress.stepLabel,
                            color = TurboColors.TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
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
            }
        }

        // Empty state when no subscription is added yet
        if (activeSub == null) {
            item {
                EmptyStateBox(
                    title = "مرحباً بك في TurboTV",
                    subtitle = "البرنامج مشغل فقط ولا يحتوي على قنوات جاهزة. أضف اشتراك Xtream Codes أو رابط M3U خاص بك للبدء فوراً.",
                    buttonLabel = "إضافة اشتراك جديد",
                    onAction = onOpenAddSub
                )
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onOpenSavedSubs,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.card)
                    ) {
                        Icon(Icons.Rounded.Subscriptions, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("اشتراكاتي المحفوظة", color = TurboColors.TextPrimary)
                    }
                    Button(
                        onClick = onOpenAddSub,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = TurboColors.ActiveBlue)
                    ) {
                        Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("إضافة اشتراك", color = Color.White)
                    }
                }
            }
        } else {
            // Section cards with exact item counts
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SectionTile(
                        title = "بث مباشر",
                        count = "${activeSub.liveCount}",
                        icon = Icons.Rounded.LiveTv,
                        accent = palette.accent,
                        onClick = onOpenLive,
                        modifier = Modifier.weight(1f)
                    )
                    SectionTile(
                        title = "أفلام",
                        count = "${activeSub.movieCount}",
                        icon = Icons.Rounded.Movie,
                        accent = Color(0xFFF59E0B),
                        onClick = onOpenMovies,
                        modifier = Modifier.weight(1f)
                    )
                    SectionTile(
                        title = "مسلسلات",
                        count = "${activeSub.seriesCount}",
                        icon = Icons.Rounded.VideoLibrary,
                        accent = Color(0xFF10B981),
                        onClick = onOpenSeries,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Continue Watching with progress %
            if (continueWatching.isNotEmpty()) {
                item {
                    SectionHeader("أكمل المشاهدة", "${continueWatching.size}")
                    Spacer(Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(continueWatching, key = { it.id }) { entry ->
                            val pct = (entry.progressFraction() * 100).toInt()
                            TvFocusableCard(
                                onClick = { onPlayHistory(entry) },
                                modifier = Modifier.width(190.dp)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        ChannelLogo(entry.logoUrl, size = 40.dp)
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                entry.name,
                                                color = TurboColors.TextPrimary,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                "$pct% مكتمل",
                                                color = palette.accent,
                                                fontSize = 11.sp
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    LinearProgressIndicator(
                                        progress = { entry.progressFraction() },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(2.dp)),
                                        color = TurboColors.ActiveBlue,
                                        trackColor = Color.White.copy(alpha = 0.1f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Recent Live Channels
            if (recentLive.isNotEmpty()) {
                item {
                    SectionHeader("آخر قنوات شاهدتها", "${recentLive.size}")
                    Spacer(Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(recentLive, key = { it.id }) { ch ->
                            TvFocusableCard(
                                onClick = { onPlayHistory(ch) },
                                modifier = Modifier.width(170.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ChannelLogo(ch.logoUrl, size = 38.dp)
                                    Spacer(Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            ch.name,
                                            color = TurboColors.TextPrimary,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text("#${ch.streamNumber}", color = TurboColors.TextSecondary, fontSize = 11.sp)
                                    }
                                    Icon(Icons.Rounded.PlayArrow, null, tint = palette.accent, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }

            // Quick Favorites
            if (favorites.isNotEmpty()) {
                item {
                    SectionHeader("المفضلة السريعة", "${favorites.size}")
                    Spacer(Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(favorites.take(15), key = { it.id }) { fav ->
                            TvFocusableCard(
                                onClick = { onPlayFavorite(fav) },
                                modifier = Modifier.width(160.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ChannelLogo(fav.logoUrl, size = 36.dp)
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        fav.name,
                                        color = TurboColors.TextPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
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
private fun SectionTile(
    title: String,
    count: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    TvFocusableCard(onClick = onClick, modifier = modifier, cornerRadius = 16.dp) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accent.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, null, tint = accent, modifier = Modifier.size(22.dp))
            }
            Text(title, color = TurboColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(count, color = accent, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        }
    }
}
