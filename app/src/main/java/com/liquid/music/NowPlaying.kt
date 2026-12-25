package com.liquid.music

import android.os.SystemClock
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlin.math.abs
import kotlin.math.sin

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlaying(vm: PlayerViewModel, accent: Color, close: () -> Unit) {
    val state by vm.player.collectAsState()
    val library by vm.store.library.collectAsState()
    val settings = LocalSettings.current
    val song = state.current ?: return
    var sheet by remember { mutableIntStateOf(0) } // 1 الطابور، 2 السرعة، 3 المؤقت
    var drag by remember { mutableFloatStateOf(0f) }

    // الضغط الفارغ يمنع وصول اللمس للشاشة التي خلفنا
    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { } }) {
        LiquidBackground(accent, Modifier.fillMaxSize())
        AsyncImage(
            song.art, null, Modifier.fillMaxSize().blur(80.dp),
            contentScale = ContentScale.Crop, alpha = 0.35f,
        )
        Column(
            Modifier.fillMaxSize().systemBarsPadding().padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(close) { Icon(Icons.Rounded.KeyboardArrowDown, "إغلاق") }
                Text("يعمل الآن", Modifier.weight(1f), textAlign = TextAlign.Center)
                IconButton({ sheet = 1 }) { Icon(Icons.Rounded.QueueMusic, "الطابور") }
            }

            // الغلاف: اسحب للتنقل، ضغطتين للمفضلة
            Box(
                Modifier.weight(1f).fillMaxWidth().pointerInput(settings.gestures) {
                    if (settings.gestures) detectTapGestures(onDoubleTap = { vm.favorite(vm.player.value.current?.id ?: return@detectTapGestures) })
                }.pointerInput(settings.gestures) {
                    if (settings.gestures) detectHorizontalDragGestures(
                        onDragStart = { drag = 0f },
                        onDragEnd = { if (drag > 120) vm.previous() else if (drag < -120) vm.next() },
                    ) { _, amount -> drag += amount }
                },
                contentAlignment = Alignment.Center,
            ) {
                Artwork(song, state.playing, settings.artStyle)
            }

            Bars(state.playing, accent)

            Glass(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                            Text(song.artist, maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton({ vm.favorite(song.id) }) {
                            val fav = song.id in library.favorites
                            Icon(if (fav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, "مفضلة", tint = if (fav) Color(0xFFFF4D8D) else LocalContentColor.current)
                        }
                    }
                    // أزرار التشغيل دائماً من اليسار لليمين
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        var seeking by remember(song.id) { mutableStateOf<Float?>(null) }
                        val length = song.duration.coerceAtLeast(1).toFloat()
                        Slider(
                            value = seeking ?: state.position.toFloat().coerceIn(0f, length),
                            onValueChange = { seeking = it },
                            onValueChangeFinished = { seeking?.let { vm.seek(it.toLong()) }; seeking = null },
                            valueRange = 0f..length,
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(formatTime(seeking?.toLong() ?: state.position), fontSize = 12.sp)
                            Text(formatTime(song.duration), fontSize = 12.sp)
                        }
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val on = MaterialTheme.colorScheme.primary
                            val off = LocalContentColor.current
                            IconButton(vm::shuffle) { Icon(Icons.Rounded.Shuffle, "عشوائي", tint = if (state.shuffle) on else off) }
                            IconButton(vm::previous) { Icon(Icons.Rounded.SkipPrevious, "السابق", Modifier.size(38.dp)) }
                            FilledIconButton(vm::toggle, Modifier.size(70.dp)) {
                                Icon(if (state.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "تشغيل", Modifier.size(40.dp))
                            }
                            IconButton(vm::next) { Icon(Icons.Rounded.SkipNext, "التالي", Modifier.size(38.dp)) }
                            IconButton(vm::repeat) {
                                Icon(
                                    if (state.repeat == 1) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                    "تكرار", tint = if (state.repeat != 0) on else off,
                                )
                            }
                        }
                    }
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AssistChip({ sheet = 2 }, { Text("السرعة ${"%.2f".format(state.speed)}×") })
                        AssistChip({ sheet = 3 }, { Text("مؤقت النوم") })
                        AssistChip(vm::loopAB, {
                            Text(when {
                                state.loopB != null -> "إلغاء A-B"
                                state.loopA != null -> "حدد B"
                                else -> "تكرار A-B"
                            })
                        })
                    }
                }
            }
        }
    }

    if (sheet != 0) {
        ModalBottomSheet({ sheet = 0 }) {
            when (sheet) {
                1 -> LazyColumn(Modifier.heightIn(max = 480.dp)) {
                    itemsIndexed(state.queue) { i, item ->
                        ListItem(
                            headlineContent = { Text(item.title, maxLines = 1, color = if (i == state.index) accent else Color.Unspecified) },
                            supportingContent = { Text(item.artist, maxLines = 1) },
                            trailingContent = { IconButton({ vm.remove(i) }) { Icon(Icons.Rounded.Close, "حذف") } },
                            modifier = Modifier.clickable { vm.skip(i) },
                        )
                    }
                }
                2 -> Column(Modifier.padding(24.dp)) {
                    Text("السرعة: ${"%.2f".format(state.speed)}×")
                    Slider(state.speed, { vm.tune(it, state.pitch) }, valueRange = 0.5f..2f)
                    Text("طبقة الصوت: ${"%.2f".format(state.pitch)}")
                    Slider(state.pitch, { vm.tune(state.speed, it) }, valueRange = 0.5f..1.5f)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AssistChip({ vm.tune(1f, 1f) }, { Text("عادي") })
                        AssistChip({ vm.tune(0.85f, 0.85f) }, { Text("Slowed") })
                        AssistChip({ vm.tune(1.2f, 1.2f) }, { Text("Nightcore") })
                    }
                }
                3 -> Column(Modifier.padding(24.dp)) {
                    listOf(5, 15, 30, 45, 60).forEach { minutes ->
                        TextButton({
                            SleepTimer.state.value = Sleep(SystemClock.elapsedRealtime() + minutes * 60_000L)
                            sheet = 0
                        }) { Text("بعد $minutes دقيقة") }
                    }
                    TextButton({ SleepTimer.state.value = Sleep(endOfTrack = true); sheet = 0 }) { Text("بعد نهاية الأغنية") }
                    TextButton({ SleepTimer.state.value = Sleep(); sheet = 0 }) { Text("إلغاء المؤقت") }
                }
            }
        }
    }
}

@Composable
private fun Artwork(song: Song, playing: Boolean, style: Int) {
    val angle = remember { Animatable(0f) }
    LaunchedEffect(playing, style) {
        if (style == 2 && playing) {
            while (true) {
                angle.animateTo(angle.value + 360f, tween(12000, easing = LinearEasing))
            }
        }
    }
    val scale by animateFloatAsState(if (playing) 1f else 0.86f, spring(dampingRatio = 0.55f), label = "art")
    val size = Modifier.fillMaxHeight(0.92f * scale).aspectRatio(1f, matchHeightConstraintsFirst = true)
    when (style) {
        0 -> Art(song, size, 36)
        1 -> Art(song, size, 400)
        else -> Box(
            size.rotate(angle.value).clip(CircleShape).background(Color(0xFF101014)),
            contentAlignment = Alignment.Center,
        ) {
            Art(song, Modifier.fillMaxSize(0.62f), 400)
            Box(Modifier.size(18.dp).clip(CircleShape).background(Color.Black))
        }
    }
}

/** أعمدة متحركة زخرفية (ليست تحليلاً للصوت، فلا تحتاج إذن الميكروفون). */
@Composable
private fun Bars(playing: Boolean, color: Color) {
    val transition = rememberInfiniteTransition(label = "bars")
    val phase by transition.animateFloat(0f, 6.283f, infiniteRepeatable(tween(1100, easing = LinearEasing)), label = "p")
    Canvas(Modifier.fillMaxWidth().height(34.dp).padding(vertical = 4.dp)) {
        val count = 32
        val w = size.width / (count * 1.7f)
        for (i in 0 until count) {
            val h = if (playing) size.height * (0.2f + 0.8f * abs(sin(phase + i * 0.7f) * sin(phase + i * 0.23f))) else size.height * 0.15f
            drawRoundRect(color, Offset(i * size.width / count, size.height - h), Size(w, h), CornerRadius(w))
        }
    }
}
