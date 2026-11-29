package com.example.ottnavigator

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage

// Set to true to show the playlist's groups ("folders") as chips again
private const val SHOW_GROUPS = false

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(vm: MainViewModel, onPlay: (List<Channel>, Int) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    var showAdd by remember { mutableStateOf(false) }
    val shown = remember(vm.channels, vm.query, vm.group, vm.favorites) { vm.filtered() }
    val groups = remember(vm.channels) { vm.channels.map { it.group }.distinct().sorted() }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.weight(1f)) {
                TextButton(onClick = { menu = true }) {
                    Text(vm.active?.name ?: "No playlist", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(" ▾")
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    vm.playlists.forEach { pl ->
                        DropdownMenuItem(
                            text = { Text(pl.name) },
                            onClick = { menu = false; vm.select(pl) },
                            trailingIcon = {
                                Text("✕", Modifier.clickable { vm.deletePlaylist(pl) }.padding(8.dp))
                            }
                        )
                    }
                }
            }
            TextButton(onClick = { vm.refresh() }) { Text("Refresh") }
            TextButton(onClick = { showAdd = true }) { Text("+ Add") }
        }

        OutlinedTextField(
            value = vm.query,
            onValueChange = { vm.query = it },
            singleLine = true,
            placeholder = { Text("Search channels") },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)
        )

        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item { FilterChip(selected = vm.group == null, onClick = { vm.group = null }, label = { Text("All") }) }
            item { FilterChip(selected = vm.group == FAVORITES, onClick = { vm.group = FAVORITES }, label = { Text(FAVORITES) }) }
            if (SHOW_GROUPS) {
                items(groups) { g ->
                    FilterChip(selected = vm.group == g, onClick = { vm.group = g }, label = { Text(g) })
                }
            }
        }

        Box(Modifier.fillMaxSize()) {
            when {
                vm.loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                vm.error != null -> Text(
                    vm.error ?: "",
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.align(Alignment.Center).padding(24.dp)
                )
                vm.playlists.isEmpty() -> Text(
                    "Tap “+ Add” and enter an M3U playlist URL to get started.",
                    modifier = Modifier.align(Alignment.Center).padding(24.dp)
                )
                shown.isEmpty() -> Text("No channels", Modifier.align(Alignment.Center))
                else -> LazyColumn(Modifier.fillMaxSize()) {
                    itemsIndexed(shown) { index, ch ->
                        ChannelRow(
                            ch = ch,
                            fav = ch.id in vm.favorites,
                            onClick = { onPlay(shown, index) },
                            onFav = { vm.toggleFavorite(ch.id) }
                        )
                    }
                }
            }
        }
    }

    if (showAdd) {
        AddDialog(onDismiss = { showAdd = false }, onAdd = { n, u -> vm.addPlaylist(n, u); showAdd = false })
    }
}

@Composable
private fun ChannelRow(ch: Channel, fav: Boolean, onClick: () -> Unit, onFav: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AsyncImage(
            model = ch.logo,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(48.dp)
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(ch.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                ch.group, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(if (fav) "★" else "☆", fontSize = 24.sp, modifier = Modifier.clickable(onClick = onFav).padding(8.dp))
    }
}

@Composable
private fun AddDialog(onDismiss: () -> Unit, onAdd: (String, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add playlist") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true)
                OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("M3U URL") }, singleLine = true)
            }
        },
        confirmButton = { TextButton(onClick = { onAdd(name, url) }) { Text("Add") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}