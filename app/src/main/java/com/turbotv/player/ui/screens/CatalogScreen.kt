package com.turbotv.player.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.turbotv.player.data.db.CategoryEntity
import com.turbotv.player.data.db.ChannelEntity
import com.turbotv.player.data.db.FavoriteItemEntity
import com.turbotv.player.data.db.SeriesEpisodeEntity
import com.turbotv.player.data.model.MediaKind
import com.turbotv.player.ui.components.ActiveOptionChip
import com.turbotv.player.ui.components.EmptyStateBox
import com.turbotv.player.ui.components.PinDialog
import com.turbotv.player.ui.components.SectionHeader
import com.turbotv.player.ui.components.TvFocusableCard
import com.turbotv.player.ui.theme.LocalTurboPalette
import com.turbotv.player.ui.theme.TurboColors
import kotlinx.coroutines.launch

@Composable
fun CatalogScreen(
    kind: MediaKind,
    categories: List<CategoryEntity>,
    items: List<ChannelEntity>,
    selectedCategoryId: String,
    unlockedKeys: Set<String>,
    favorites: List<FavoriteItemEntity>,
    episodes: List<SeriesEpisodeEntity>,
    onSelectCategory: (String) -> Unit,
    onUnlockCategory: (String) -> Unit,
    onVerifyPin: suspend (String) -> Boolean,
    onPlayMovie: (ChannelEntity) -> Unit,
    onLoadEpisodes: (ChannelEntity) -> Unit,
    onPlayEpisode: (ChannelEntity, SeriesEpisodeEntity, List<SeriesEpisodeEntity>) -> Unit,
    onToggleFavorite: (ChannelEntity) -> Unit,
    onOpenAddSub: () -> Unit
) {
    val palette = LocalTurboPalette.current
    val scope = rememberCoroutineScope()
    var pendingLockedCategory by remember { mutableStateOf<CategoryEntity?>(null) }
    var pinError by remember { mutableStateOf<String?>(null) }
    var selectedItem by remember { mutableStateOf<ChannelEntity?>(null) }

    val favSet = remember(favorites, kind) {
        favorites.filter { it.kind == kind.name }.map { it.streamId }.toHashSet()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        SectionHeader(
            title = kind.labelAr,
            countBadge = "${items.size} عنصر"
        )
        Spacer(Modifier.height(10.dp))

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
                    val isLocked = cat.isLocked && !unlockedKeys.contains("${kind.name}|${cat.categoryId}")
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
            Spacer(Modifier.height(12.dp))
        }

        if (items.isEmpty()) {
            EmptyStateBox(
                title = "لا يوجد محتوى في هذا القسم",
                subtitle = "أضف اشتراك IPTV يدعم ${kind.labelAr} أو اختر تصنيفاً آخر.",
                buttonLabel = "إضافة اشتراك",
                onAction = onOpenAddSub
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 128.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 18.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(items, key = { it.id }) { item ->
                    TvFocusableCard(
                        onClick = {
                            selectedItem = item
                            if (kind == MediaKind.SERIES) onLoadEpisodes(item)
                        },
                        cornerRadius = 12.dp
                    ) {
                        Column {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(0.7f)
                                    .background(Color.White.copy(alpha = 0.05f)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (item.logoUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = item.logoUrl,
                                        contentDescription = item.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(Icons.Rounded.Movie, null, tint = TurboColors.TextSecondary, modifier = Modifier.size(34.dp))
                                }
                                if (item.rating.isNotBlank() && item.rating != "0") {
                                    Row(
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(6.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(Color.Black.copy(alpha = 0.7f))
                                            .padding(horizontal = 5.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Rounded.Star, null, tint = Color(0xFFFBBF24), modifier = Modifier.size(11.dp))
                                        Spacer(Modifier.width(2.dp))
                                        Text(item.rating, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                            Column(modifier = Modifier.padding(8.dp)) {
                                Text(
                                    text = item.name,
                                    color = TurboColors.TextPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (item.year.isNotBlank()) {
                                    Text(item.year, color = TurboColors.TextSecondary, fontSize = 10.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Movie / Series Details Dialog
    selectedItem?.let { item ->
        val isFav = favSet.contains(item.streamId)
        Dialog(onDismissRequest = { selectedItem = null }) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = palette.surface,
                border = BorderStroke(1.dp, TurboColors.BorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (item.logoUrl.isNotBlank()) {
                            AsyncImage(
                                model = item.logoUrl,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(72.dp, 100.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            )
                            Spacer(Modifier.width(12.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.name, color = TurboColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                            if (item.year.isNotBlank() || item.rating.isNotBlank()) {
                                Text(
                                    listOfNotNull(item.year.takeIf { it.isNotBlank() }, item.rating.takeIf { it.isNotBlank() && it != "0" }?.let { "★ $it" }).joinToString(" • "),
                                    color = palette.accent,
                                    fontSize = 12.sp
                                )
                            }
                            if (item.plot.isNotBlank()) {
                                Spacer(Modifier.height(6.dp))
                                Text(item.plot, color = TurboColors.TextSecondary, fontSize = 12.sp, maxLines = 4, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        IconButton(onClick = { onToggleFavorite(item) }) {
                            Icon(
                                if (isFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                null,
                                tint = if (isFav) TurboColors.DangerRed else TurboColors.TextSecondary
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    if (kind == MediaKind.MOVIE) {
                        Button(
                            onClick = {
                                selectedItem = null
                                onPlayMovie(item)
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = TurboColors.ActiveBlue)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, null)
                            Spacer(Modifier.width(6.dp))
                            Text("تشغيل الفيلم الآن", fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Text("الحلقات", color = TurboColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Spacer(Modifier.height(8.dp))
                        val matching = episodes.filter { it.seriesId == item.streamId }
                        if (matching.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(100.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = TurboColors.ActiveBlue, modifier = Modifier.size(28.dp))
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(240.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                items(matching, key = { it.id }) { ep ->
                                    TvFocusableCard(
                                        onClick = {
                                            selectedItem = null
                                            onPlayEpisode(item, ep, matching)
                                        },
                                        cornerRadius = 10.dp
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                "م${ep.seasonNumber} ح${ep.episodeNumber}",
                                                color = palette.accent,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp
                                            )
                                            Spacer(Modifier.width(10.dp))
                                            Text(
                                                ep.title,
                                                color = TurboColors.TextPrimary,
                                                fontSize = 13.sp,
                                                modifier = Modifier.weight(1f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Icon(Icons.Rounded.PlayArrow, null, tint = TurboColors.ActiveBlueLight)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = { selectedItem = null }, modifier = Modifier.align(Alignment.End)) {
                        Text("إغلاق", color = TurboColors.TextSecondary)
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
