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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.turbotv.player.data.db.CategoryEntity
import com.turbotv.player.data.db.ChannelEntity
import com.turbotv.player.data.db.EpgProgramEntity
import com.turbotv.player.data.db.FavoriteItemEntity
import com.turbotv.player.data.model.SortMode
import com.turbotv.player.ui.components.ActiveOptionChip
import com.turbotv.player.ui.components.ChannelLogo
import com.turbotv.player.ui.components.EmptyStateBox
import com.turbotv.player.ui.components.PinDialog
import com.turbotv.player.ui.components.SectionHeader
import com.turbotv.player.ui.components.TvFocusableCard
import com.turbotv.player.ui.theme.LocalTurboPalette
import com.turbotv.player.ui.theme.TurboColors
import kotlinx.coroutines.launch

@Composable
fun LiveTvScreen(
    categories: List<CategoryEntity>,
    channels: List<ChannelEntity>,
    selectedCategoryId: String,
    unlockedKeys: Set<String>,
    sortMode: SortMode,
    favorites: List<FavoriteItemEntity>,
    epgMap: Map<String, List<EpgProgramEntity>>,
    onSelectCategory: (String) -> Unit,
    onUnlockCategory: (String) -> Unit,
    onVerifyPin: suspend (String) -> Boolean,
    onChangeSort: (SortMode) -> Unit,
    onPlayChannel: (ChannelEntity, List<ChannelEntity>) -> Unit,
    onToggleFavorite: (ChannelEntity) -> Unit,
    onLoadEpg: (List<ChannelEntity>) -> Unit,
    onOpenAddSub: () -> Unit
) {
    val palette = LocalTurboPalette.current
    val scope = rememberCoroutineScope()
    var pendingLockedCategory by remember { mutableStateOf<CategoryEntity?>(null) }
    var pinError by remember { mutableStateOf<String?>(null) }

    val favoriteIds = remember(favorites) {
        favorites.filter { it.kind == "LIVE" }.map { it.streamId }.toHashSet()
    }

    LaunchedEffect(channels.size) {
        if (channels.isNotEmpty()) onLoadEpg(channels.take(100))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        SectionHeader(
            title = "البث المباشر",
            countBadge = "${channels.size} قناة"
        )
        Spacer(Modifier.height(10.dp))

        // Sort chips
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(SortMode.entries) { mode ->
                ActiveOptionChip(
                    label = "ترتيب: ${mode.labelAr}",
                    selected = sortMode == mode,
                    onClick = { onChangeSort(mode) }
                )
            }
        }
        Spacer(Modifier.height(10.dp))

        // Categories strip
        if (categories.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    ActiveOptionChip(
                        label = "الكل",
                        selected = selectedCategoryId.isEmpty(),
                        onClick = { onSelectCategory("") }
                    )
                }
                items(categories, key = { it.id }) { cat ->
                    val isLocked = cat.isLocked && !unlockedKeys.contains("LIVE|${cat.categoryId}")
                    ActiveOptionChip(
                        label = if (isLocked) "🔒 ${cat.name}" else cat.name,
                        selected = selectedCategoryId == cat.categoryId,
                        onClick = {
                            if (isLocked) {
                                pinError = null
                                pendingLockedCategory = cat
                            } else {
                                onSelectCategory(cat.categoryId)
                            }
                        }
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        if (channels.isEmpty()) {
            EmptyStateBox(
                title = "لا توجد قنوات حالياً",
                subtitle = "أضف اشتراك IPTV أو اختر تصنيفاً آخر.",
                buttonLabel = "إضافة اشتراك",
                onAction = onOpenAddSub
            )
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(channels, key = { it.id }) { ch ->
                    val isFav = favoriteIds.contains(ch.streamId)
                    val epgKey = ch.epgChannelId.ifBlank { ch.streamId }
                    val epgList = epgMap[epgKey].orEmpty()
                    val nowTitle = epgList.firstOrNull()?.title
                    val nextTitle = epgList.getOrNull(1)?.title

                    TvFocusableCard(
                        onClick = { onPlayChannel(ch, channels) },
                        cornerRadius = 12.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier.width(36.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${ch.streamNumber}",
                                    color = palette.accent,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                            }
                            Spacer(Modifier.width(6.dp))
                            ChannelLogo(ch.logoUrl, size = 44.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = ch.name,
                                    color = TurboColors.TextPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (!nowTitle.isNullOrBlank()) {
                                    Text(
                                        text = "الآن: $nowTitle" + if (!nextTitle.isNullOrBlank()) "  |  القادم: $nextTitle" else "",
                                        color = TurboColors.TextSecondary,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            IconButton(onClick = { onToggleFavorite(ch) }) {
                                Icon(
                                    imageVector = if (isFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                    contentDescription = "مفضلة",
                                    tint = if (isFav) TurboColors.DangerRed else TurboColors.TextSecondary
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    pendingLockedCategory?.let { lockedCat ->
        PinDialog(
            title = "تصنيف محمي: ${lockedCat.name}",
            errorMessage = pinError,
            onConfirm = { entered ->
                scope.launch {
                    if (onVerifyPin(entered)) {
                        onUnlockCategory(lockedCat.categoryId)
                        onSelectCategory(lockedCat.categoryId)
                        pendingLockedCategory = null
                    } else {
                        pinError = "الرقم السري غير صحيح"
                    }
                }
            },
            onDismiss = { pendingLockedCategory = null }
        )
    }
}
