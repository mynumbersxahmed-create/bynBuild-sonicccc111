package com.liquid.music

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage

val listPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 200.dp)

fun formatTime(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}

@Composable
fun Art(song: Song?, modifier: Modifier, corner: Int = 14) {
    Box(
        modifier.clip(RoundedCornerShape(corner.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Glass(Modifier.matchParentSize(), corner = corner.toFloat()) {
            Icon(Icons.Rounded.MusicNote, null, Modifier.align(Alignment.Center))
        }
        if (song != null) {
            AsyncImage(song.art, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SongRow(song: Song, vm: PlayerViewModel, onClick: () -> Unit) {
    val library by vm.store.library.collectAsState()
    val state by vm.player.collectAsState()
    var menu by remember { mutableStateOf(false) }
    var newList by remember { mutableStateOf(false) }
    val active = state.current?.id == song.id

    Glass(Modifier.fillMaxWidth().padding(vertical = 4.dp), corner = 18f) {
        Row(
            Modifier.combinedClickable(onClick = onClick, onLongClick = { menu = true }).padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Art(song, Modifier.size(52.dp))
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(
                    song.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    fontWeight = FontWeight.SemiBold,
                    color = if (active) MaterialTheme.colorScheme.primary else Color.Unspecified,
                )
                Text(
                    "${song.artist} • ${formatTime(song.duration)}",
                    maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Box {
                IconButton({ menu = true }) { Icon(Icons.Rounded.MoreVert, "المزيد") }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem({ Text("تشغيل تالياً") }, { vm.playNext(song); menu = false })
                    DropdownMenuItem(
                        { Text(if (song.id in library.favorites) "إزالة من المفضلة" else "إضافة للمفضلة") },
                        { vm.favorite(song.id); menu = false },
                    )
                    library.playlists.keys.forEach { name ->
                        DropdownMenuItem({ Text("أضف إلى: $name") }, { vm.addToPlaylist(name, song.id); menu = false })
                    }
                    DropdownMenuItem({ Text("قائمة جديدة…") }, { menu = false; newList = true })
                }
            }
        }
    }

    if (newList) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { newList = false },
            title = { Text("اسم القائمة") },
            text = { OutlinedTextField(name, { name = it }, singleLine = true) },
            confirmButton = {
                TextButton({
                    if (name.isNotBlank()) vm.addToPlaylist(name.trim(), song.id)
                    newList = false
                }) { Text("حفظ") }
            },
        )
    }
}

@Composable
fun SongList(list: List<Song>, vm: PlayerViewModel, empty: String = "لا توجد أغاني") {
    if (list.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(empty) }
        return
    }
    LazyColumn(contentPadding = listPadding) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button({ vm.play(list) }) { Text("تشغيل الكل") }
                FilledTonalButton({ vm.play(list, shuffle = true) }) { Text("عشوائي") }
            }
        }
        itemsIndexed(list, key = { _, s -> s.id }) { i, song ->
            SongRow(song, vm) { vm.play(list, i) }
        }
    }
}

@Composable
fun SongsTab(songs: List<Song>, vm: PlayerViewModel) {
    var query by remember { mutableStateOf("") }
    var sort by remember { mutableIntStateOf(0) }
    val shown = remember(songs, query, sort) {
        songs.filter {
            query.isBlank() || it.title.contains(query, true) ||
                it.artist.contains(query, true) || it.album.contains(query, true)
        }.let { l ->
            when (sort) {
                1 -> l.sortedByDescending { it.dateAdded }
                2 -> l.sortedBy { it.artist.lowercase() }
                3 -> l.sortedByDescending { it.duration }
                else -> l
            }
        }
    }
    Column {
        OutlinedTextField(
            query, { query = it },
            Modifier.fillMaxWidth().padding(horizontal = 14.dp),
            placeholder = { Text("ابحث عن أغنية أو فنان أو ألبوم") },
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            singleLine = true,
            shape = RoundedCornerShape(30.dp),
        )
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf("الاسم", "الأحدث", "الفنان", "المدة").forEachIndexed { i, label ->
                FilterChip(sort == i, { sort = i }, { Text(label) })
            }
        }
        SongList(shown, vm)
    }
}

/** تجميع حسب الألبوم / الفنان / المجلد. */
@Composable
fun GroupsTab(songs: List<Song>, vm: PlayerViewModel) {
    var mode by remember { mutableIntStateOf(0) }
    var open by remember { mutableStateOf<String?>(null) }
    val columns = LocalSettings.current.albumColumns
    val groups = remember(songs, mode) {
        songs.groupBy { when (mode) { 1 -> it.artist; 2 -> it.folder; else -> it.album } }.toSortedMap()
    }
    val selected = open?.let { groups[it] }
    androidx.activity.compose.BackHandler(selected != null) { open = null }
    Column {
        if (selected != null) {
            TextButton({ open = null }) { Text("‹ رجوع • $open") }
            SongList(selected, vm)
        } else {
            Row(Modifier.padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("الألبومات", "الفنانين", "المجلدات").forEachIndexed { i, label ->
                    FilterChip(mode == i, { mode = i }, { Text(label) })
                }
            }
            LazyVerticalGrid(
                GridCells.Fixed(columns), contentPadding = listPadding,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(groups.entries.toList(), key = { it.key }) { (name, list) ->
                    Glass {
                        Column(Modifier.clickable { open = name }.padding(10.dp)) {
                            Art(list.first(), Modifier.fillMaxWidth().aspectRatio(1f), 18)
                            Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold)
                            Text("${list.size} أغنية", fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PlaylistsTab(songs: List<Song>, vm: PlayerViewModel) {
    val library by vm.store.library.collectAsState()
    var open by remember { mutableStateOf<String?>(null) }
    val byId = remember(songs) { songs.associateBy { it.id } }
    fun pick(ids: Collection<Long>) = ids.mapNotNull { byId[it] }

    // القوائم الذكية تتحدث تلقائياً حسب استخدامك
    val smart = linkedMapOf(
        "❤️ المفضلة" to pick(library.favorites),
        "🔥 الأكثر تشغيلاً" to pick(library.plays.entries.sortedByDescending { it.value }.take(50).map { it.key }),
        "🕘 سمعتها مؤخراً" to pick(library.recent),
        "✨ أضيفت حديثاً" to songs.sortedByDescending { it.dateAdded }.take(50),
        "💎 لم تسمعها بعد" to songs.filter { it.id !in library.plays },
    )
    val all = smart + library.playlists.mapValues { pick(it.value) }
    val selected = open?.let { all[it] }
    androidx.activity.compose.BackHandler(selected != null) { open = null }

    if (selected != null) {
        Column {
            Row {
                TextButton({ open = null }) { Text("‹ رجوع • $open") }
                Spacer(Modifier.weight(1f))
                if (open in library.playlists) {
                    TextButton({ vm.deletePlaylist(open!!); open = null }) { Text("حذف القائمة") }
                }
            }
            SongList(selected, vm)
        }
    } else {
        LazyColumn(contentPadding = listPadding) {
            items(all.size) { i ->
                val (name, list) = all.entries.elementAt(i)
                Glass(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                    Row(Modifier.clickable { open = name }.padding(18.dp)) {
                        Text(name, Modifier.weight(1f), fontWeight = FontWeight.Bold)
                        Text("${list.size}")
                    }
                }
            }
        }
    }
}
