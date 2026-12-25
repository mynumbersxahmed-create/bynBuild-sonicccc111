package com.liquid.music

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.palette.graphics.Palette
import coil.imageLoader
import coil.request.ImageRequest
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { Root() }
    }

    @Composable
    private fun Root(vm: PlayerViewModel = viewModel()) {
        val settings by vm.store.settings.collectAsState()
        val state by vm.player.collectAsState()
        val context = LocalContext.current
        var artColor by remember { mutableStateOf<Color?>(null) }

        // استخراج اللون من غلاف الأغنية الحالية
        LaunchedEffect(state.current?.albumId) {
            artColor = null
            val song = state.current ?: return@LaunchedEffect
            val request = ImageRequest.Builder(context).data(song.art).size(128).allowHardware(false).build()
            val bitmap = (context.imageLoader.execute(request).drawable as? BitmapDrawable)?.bitmap ?: return@LaunchedEffect
            val palette = Palette.from(bitmap).generate()
            (palette.vibrantSwatch ?: palette.dominantSwatch)?.let { artColor = Color(it.rgb) }
        }
        val accent by animateColorAsState(
            artColor.takeIf { settings.dynamicColor } ?: Color(settings.accent), label = "accent"
        )

        LaunchedEffect(settings.dark) {
            val clear = Color.Transparent.toArgb()
            val style = if (settings.dark) SystemBarStyle.dark(clear) else SystemBarStyle.light(clear, clear)
            enableEdgeToEdge(style, style)
        }

        val scheme = if (settings.dark) {
            darkColorScheme(primary = accent, secondaryContainer = accent.copy(alpha = 0.35f))
        } else {
            lightColorScheme(primary = accent, secondaryContainer = accent.copy(alpha = 0.3f))
        }
        val density = LocalDensity.current
        MaterialTheme(colorScheme = scheme) {
            CompositionLocalProvider(
                LocalSettings provides settings,
                LocalLayoutDirection provides LayoutDirection.Rtl,
                LocalDensity provides Density(density.density, density.fontScale * settings.fontScale),
                LocalContentColor provides scheme.onBackground,
            ) {
                Home(vm, accent)
            }
        }
    }

    @Composable
    private fun Home(vm: PlayerViewModel, accent: Color) {
        val audio = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
        else Manifest.permission.READ_EXTERNAL_STORAGE
        var granted by remember {
            mutableStateOf(ContextCompat.checkSelfPermission(this, audio) == PackageManager.PERMISSION_GRANTED)
        }
        val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            granted = ContextCompat.checkSelfPermission(this, audio) == PackageManager.PERMISSION_GRANTED
        }
        val permissions = if (Build.VERSION.SDK_INT >= 33) arrayOf(audio, Manifest.permission.POST_NOTIFICATIONS)
        else arrayOf(audio)
        LaunchedEffect(Unit) { if (!granted) ask.launch(permissions) }
        LaunchedEffect(granted) { if (granted) vm.load() }

        val songs by vm.songs.collectAsState()
        val state by vm.player.collectAsState()
        var tab by remember { mutableIntStateOf(0) }
        var full by remember { mutableStateOf(false) }
        val haze = remember { HazeState() }
        val tabs = listOf(
            "الأغاني" to Icons.Rounded.MusicNote,
            "المكتبة" to Icons.Rounded.Album,
            "القوائم" to Icons.Rounded.QueueMusic,
            "الإعدادات" to Icons.Rounded.Tune,
        )
        BackHandler(full) { full = false }

        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().hazeSource(haze)) {
                LiquidBackground(accent, Modifier.fillMaxSize())
                Column(Modifier.fillMaxSize().statusBarsPadding()) {
                    Text(tabs[tab].first, Modifier.padding(20.dp, 12.dp), fontSize = 30.sp, fontWeight = FontWeight.Black)
                    when {
                        tab == 3 -> SettingsTab(vm)
                        !granted -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Button({ ask.launch(permissions) }) { Text("اسمح بالوصول إلى الموسيقى") }
                        }
                        tab == 0 -> SongsTab(songs, vm)
                        tab == 1 -> GroupsTab(songs, vm)
                        else -> PlaylistsTab(songs, vm)
                    }
                }
            }

            Column(
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                state.current?.let { song ->
                    Glass(Modifier.fillMaxWidth(), haze) {
                        Row(Modifier.clickable { full = true }.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Art(song, Modifier.size(46.dp))
                            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                                Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold)
                                Text(song.artist, maxLines = 1, fontSize = 12.sp)
                            }
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Row {
                                    IconButton(vm::toggle) { Icon(if (state.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "تشغيل") }
                                    IconButton(vm::next) { Icon(Icons.Rounded.SkipNext, "التالي") }
                                }
                            }
                        }
                    }
                }
                Glass(Modifier.fillMaxWidth(), haze) {
                    Row(Modifier.fillMaxWidth().padding(6.dp), horizontalArrangement = Arrangement.SpaceAround) {
                        tabs.forEachIndexed { i, (label, icon) ->
                            val color = if (tab == i) accent else MaterialTheme.colorScheme.onSurfaceVariant
                            Column(
                                Modifier.clickable { tab = i }.padding(horizontal = 14.dp, vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Icon(icon, label, tint = color)
                                Text(label, fontSize = 11.sp, color = color)
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(
                full && state.current != null,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
            ) {
                NowPlaying(vm, accent) { full = false }
            }
        }
    }
}
