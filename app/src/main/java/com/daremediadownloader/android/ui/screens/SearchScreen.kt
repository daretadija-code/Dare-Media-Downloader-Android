// Dare Media Downloader 4.2 for Android — Original software by Darko Tadić
// Copyright (C) 2026 Darko Tadić
// SPDX-License-Identifier: GPL-3.0-only

package com.daremediadownloader.android.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.daremediadownloader.android.model.MediaSearchResult
import com.daremediadownloader.android.model.SearchScope
import com.daremediadownloader.android.ui.MainViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    vm: MainViewModel,
    t: (String) -> String
) {
    val query by vm.searchQuery.collectAsState()
    val scope by vm.searchScope.collectAsState()
    val isSearching by vm.isSearching.collectAsState()
    val results by vm.searchResults.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = vm::updateSearchQuery,
                modifier = Modifier.weight(1f),
                singleLine = true,
                label = { Text(t("BtnSearch")) },
                placeholder = { Text("Pevač, pesma, plejlista ili URL...") }
            )
            Button(
                onClick = { vm.performSearch() },
                enabled = !isSearching && query.isNotBlank()
            ) {
                Icon(Icons.Default.Search, contentDescription = t("BtnSearch"))
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            SearchScope.entries.forEach { s ->
                FilterChip(
                    selected = scope == s,
                    onClick = { vm.updateSearchScope(s) },
                    label = { Text(s.displayLabelKey) }
                )
            }
        }

        if (isSearching) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else if (results.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = t("InfoSelectItemHint"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(results, key = { "${it.url}_${it.title}" }) { item ->
                    MediaResultCard(
                        item = item,
                        onPlay = { vm.playMediaItem(item.title, item.url) },
                        onOpenMenu = { vm.openActionSheet(item) }
                    )
                }
            }
        }
    }
}

@Composable
fun MediaResultCard(
    item: MediaSearchResult,
    onPlay: () -> Unit,
    onOpenMenu: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenMenu)
            .semantics {
                contentDescription = "${item.title}, ${item.author}, ${item.durationDisplay}, ${item.source}. Dodirnite za meni opcija preuzimanja i reprodukcije."
            }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (item.thumbnailUrl.isNotBlank()) {
                AsyncImage(
                    model = item.thumbnailUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(width = 88.dp, height = 56.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = listOfNotNull(
                        item.author.takeIf { it.isNotBlank() },
                        item.durationDisplay.takeIf { it != "-" },
                        item.source
                    ).joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onPlay) {
                Icon(Icons.Default.PlayArrow, contentDescription = "Pusti ${item.title}")
            }
            IconButton(onClick = onOpenMenu) {
                Icon(Icons.Default.MoreVert, contentDescription = "Opcije preuzimanja za ${item.title}")
            }
        }
    }
}
