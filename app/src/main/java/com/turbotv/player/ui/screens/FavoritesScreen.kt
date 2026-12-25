package com.turbotv.player.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.turbotv.player.data.db.FavoriteFolderEntity
import com.turbotv.player.data.db.FavoriteItemEntity
import com.turbotv.player.ui.components.ActiveOptionChip
import com.turbotv.player.ui.components.ChannelLogo
import com.turbotv.player.ui.components.EmptyStateBox
import com.turbotv.player.ui.components.SectionHeader
import com.turbotv.player.ui.components.TvFocusableCard
import com.turbotv.player.ui.theme.LocalTurboPalette
import com.turbotv.player.ui.theme.TurboColors

@Composable
fun FavoritesScreen(
    folders: List<FavoriteFolderEntity>,
    items: List<FavoriteItemEntity>,
    onCreateFolder: (String) -> Unit,
    onDeleteFolder: (Long) -> Unit,
    onPlayItem: (FavoriteItemEntity) -> Unit,
    onRemoveItem: (FavoriteItemEntity) -> Unit
) {
    val palette = LocalTurboPalette.current
    var selectedFolderId by remember { mutableLongStateOf(0L) }
    var showCreateDialog by remember { mutableStateOf(false) }

    val visibleItems = remember(items, selectedFolderId) {
        if (selectedFolderId == 0L) items else items.filter { it.folderId == selectedFolderId }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .padding(14.dp)
    ) {
        SectionHeader(
            title = "المفضلة والفولدرات",
            countBadge = "${visibleItems.size}",
            trailing = {
                Button(
                    onClick = { showCreateDialog = true },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = TurboColors.ActiveBlue)
                ) {
                    Icon(Icons.Rounded.CreateNewFolder, null)
                    Spacer(Modifier.width(6.dp))
                    Text("فولدر جديد", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        )
        Spacer(Modifier.height(10.dp))

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                ActiveOptionChip(
                    label = "كل المفضلة",
                    selected = selectedFolderId == 0L,
                    onClick = { selectedFolderId = 0L }
                )
            }
            items(folders, key = { it.id }) { folder ->
                ActiveOptionChip(
                    label = folder.name,
                    selected = selectedFolderId == folder.id,
                    onClick = { selectedFolderId = folder.id }
                )
            }
        }

        if (selectedFolderId != 0L) {
            Spacer(Modifier.height(6.dp))
            TextButton(onClick = {
                onDeleteFolder(selectedFolderId)
                selectedFolderId = 0L
            }) {
                Icon(Icons.Rounded.Delete, null, tint = TurboColors.DangerRed)
                Spacer(Modifier.width(4.dp))
                Text("حذف هذا الفولدر", color = TurboColors.DangerRed, fontSize = 12.sp)
            }
        }

        Spacer(Modifier.height(10.dp))

        if (visibleItems.isEmpty()) {
            EmptyStateBox(
                title = "لا توجد عناصر مفضلة بعد",
                subtitle = "اضغط على أيقونة القلب بجوار أي قناة أو فيلم أو مسلسل لإضافته إلى مفضلتك."
            )
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 16.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(visibleItems, key = { it.id }) { fav ->
                    TvFocusableCard(onClick = { onPlayItem(fav) }, cornerRadius = 12.dp) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ChannelLogo(fav.logoUrl, size = 42.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    fav.name,
                                    color = TurboColors.TextPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    when (fav.kind) {
                                        "LIVE" -> "قناة مباشرة"
                                        "MOVIE" -> "فيلم"
                                        else -> "مسلسل"
                                    },
                                    color = TurboColors.TextSecondary,
                                    fontSize = 11.sp
                                )
                            }
                            IconButton(onClick = { onRemoveItem(fav) }) {
                                Icon(Icons.Rounded.Delete, null, tint = TurboColors.DangerRed)
                            }
                            Icon(Icons.Rounded.PlayArrow, null, tint = palette.accent)
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        var name by remember { mutableStateOf("") }
        Dialog(onDismissRequest = { showCreateDialog = false }) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = palette.surface,
                border = BorderStroke(1.dp, TurboColors.BorderSubtle)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text("إنشاء فولدر مفضلة", color = TurboColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        singleLine = true,
                        label = { Text("مثال: رياضة، أطفال، أفلام عربية") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { showCreateDialog = false }) {
                            Text("إلغاء", color = TurboColors.TextSecondary)
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = {
                                onCreateFolder(name)
                                showCreateDialog = false
                            },
                            enabled = name.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = TurboColors.ActiveBlue)
                        ) {
                            Text("إنشاء", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
