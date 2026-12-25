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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.turbotv.player.data.db.ChannelEntity
import com.turbotv.player.data.db.SearchHistoryEntity
import com.turbotv.player.ui.components.ChannelLogo
import com.turbotv.player.ui.components.EmptyStateBox
import com.turbotv.player.ui.components.SectionHeader
import com.turbotv.player.ui.components.TvFocusableCard
import com.turbotv.player.ui.theme.LocalTurboPalette
import com.turbotv.player.ui.theme.TurboColors

@Composable
fun SearchScreen(
    results: List<ChannelEntity>,
    history: List<SearchHistoryEntity>,
    onSearch: (String, Boolean) -> Unit,
    onDeleteHistory: (Long) -> Unit,
    onClearHistory: () -> Unit,
    onSelectResult: (ChannelEntity) -> Unit
) {
    val palette = LocalTurboPalette.current
    var query by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .padding(14.dp)
    ) {
        SectionHeader("البحث الفوري", if (results.isNotEmpty()) "${results.size} نتيجة" else null)
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = query,
            onValueChange = {
                query = it
                onSearch(it, false)
            },
            placeholder = { Text("ابحث عن قناة، فيلم أو مسلسل...") },
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = {
                        query = ""
                        onSearch("", false)
                    }) {
                        Icon(Icons.Rounded.Close, null)
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(10.dp))

        if (history.isNotEmpty() && query.isBlank()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("سجل البحث", color = TurboColors.TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                TextButton(onClick = onClearHistory) {
                    Text("مسح الكل", color = TurboColors.DangerRed, fontSize = 12.sp)
                }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(history, key = { it.id }) { h ->
                    TvFocusableCard(
                        onClick = {
                            query = h.query
                            onSearch(h.query, false)
                        },
                        cornerRadius = 18.dp
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(h.query, color = TurboColors.TextPrimary, fontSize = 13.sp)
                            IconButton(onClick = { onDeleteHistory(h.id) }) {
                                Icon(Icons.Rounded.Delete, null, tint = TurboColors.TextSecondary)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        if (query.isBlank()) {
            EmptyStateBox(
                title = "ابدأ بالكتابة للبحث الفوري",
                subtitle = "يبحث التطبيق في جميع القنوات والأفلام والمسلسلات فوراً من الكاش المحلي."
            )
        } else if (results.isEmpty()) {
            EmptyStateBox(
                title = "لا توجد نتائج",
                subtitle = "جرّب كلمة بحث أخرى."
            )
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 16.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(results, key = { it.id }) { item ->
                    val kindLabel = when (item.kind) {
                        "LIVE" -> "مباشر"
                        "MOVIE" -> "فيلم"
                        else -> "مسلسل"
                    }
                    TvFocusableCard(
                        onClick = {
                            onSearch(query, true)
                            onSelectResult(item)
                        },
                        cornerRadius = 12.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ChannelLogo(item.logoUrl, size = 42.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    item.name,
                                    color = TurboColors.TextPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(kindLabel, color = palette.accent, fontSize = 11.sp)
                            }
                            Icon(Icons.Rounded.PlayArrow, null, tint = palette.accent)
                        }
                    }
                }
            }
        }
    }
}
