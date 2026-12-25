package com.liquid.music

import android.app.Application
import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject

class App : Application() {
    lateinit var store: Store
        private set

    override fun onCreate() {
        super.onCreate()
        store = Store(this)
    }
}

data class Song(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val duration: Long,
    val folder: String,
    val dateAdded: Long,
) {
    val uri: Uri get() = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
    val art: Uri get() = ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"), albumId)
}

@Suppress("DEPRECATION")
fun scanSongs(context: Context, minSeconds: Int): List<Song> {
    val columns = arrayOf(
        MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST,
        MediaStore.Audio.Media.ALBUM, MediaStore.Audio.Media.ALBUM_ID, MediaStore.Audio.Media.DURATION,
        MediaStore.Audio.Media.DATA, MediaStore.Audio.Media.DATE_ADDED,
    )
    val songs = mutableListOf<Song>()
    context.contentResolver.query(
        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, columns,
        "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} >= ?",
        arrayOf((minSeconds * 1000L).toString()),
        "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE",
    )?.use { c ->
        while (c.moveToNext()) {
            val path = c.getString(6) ?: ""
            songs += Song(
                id = c.getLong(0),
                title = c.getString(1) ?: "بدون عنوان",
                artist = c.getString(2)?.takeIf { it != "<unknown>" } ?: "فنان غير معروف",
                album = c.getString(3) ?: "ألبوم غير معروف",
                albumId = c.getLong(4),
                duration = c.getLong(5),
                folder = path.substringBeforeLast('/').substringAfterLast('/'),
                dateAdded = c.getLong(7),
            )
        }
    }
    return songs
}

data class Settings(
    val accent: Long = 0xFF7C5CFF,
    val dynamicColor: Boolean = true,
    val dark: Boolean = true,
    val blur: Float = 30f,
    val glassAlpha: Float = 0.14f,
    val corner: Float = 26f,
    val animatedBackground: Boolean = true,
    val artStyle: Int = 0,
    val fontScale: Float = 1f,
    val albumColumns: Int = 2,
    val minSeconds: Int = 30,
    val skipSilence: Boolean = false,
    val gestures: Boolean = true,
    val eqEnabled: Boolean = false,
    val eqBands: List<Float> = emptyList(), // -1..1 لكل نطاق
    val bass: Float = 0f,
    val surround: Float = 0f,
)

data class Library(
    val favorites: Set<Long> = emptySet(),
    val playlists: Map<String, List<Long>> = emptyMap(),
    val plays: Map<Long, Int> = emptyMap(),
    val recent: List<Long> = emptyList(),
)

/** تخزين بسيط: كل شيء JSON داخل SharedPreferences. */
class Store(context: Context) {
    private val prefs = context.getSharedPreferences("liquid", Context.MODE_PRIVATE)
    val settings = MutableStateFlow(loadSettings())
    val library = MutableStateFlow(loadLibrary())

    fun update(change: (Settings) -> Settings) {
        val s = change(settings.value)
        settings.value = s
        val json = JSONObject()
            .put("accent", s.accent).put("dynamicColor", s.dynamicColor).put("dark", s.dark)
            .put("blur", s.blur.toDouble()).put("glassAlpha", s.glassAlpha.toDouble())
            .put("corner", s.corner.toDouble()).put("animatedBackground", s.animatedBackground)
            .put("artStyle", s.artStyle).put("fontScale", s.fontScale.toDouble())
            .put("albumColumns", s.albumColumns).put("minSeconds", s.minSeconds)
            .put("skipSilence", s.skipSilence).put("gestures", s.gestures)
            .put("eqEnabled", s.eqEnabled).put("eqBands", JSONArray(s.eqBands.map { it.toDouble() }))
            .put("bass", s.bass.toDouble()).put("surround", s.surround.toDouble())
        prefs.edit().putString("settings", json.toString()).apply()
    }

    private fun loadSettings(): Settings {
        val j = JSONObject(prefs.getString("settings", "{}") ?: "{}")
        val d = Settings()
        fun float(key: String, def: Float) = j.optDouble(key, def.toDouble()).toFloat()
        val bands = j.optJSONArray("eqBands")
        return Settings(
            accent = j.optLong("accent", d.accent),
            dynamicColor = j.optBoolean("dynamicColor", d.dynamicColor),
            dark = j.optBoolean("dark", d.dark),
            blur = float("blur", d.blur),
            glassAlpha = float("glassAlpha", d.glassAlpha),
            corner = float("corner", d.corner),
            animatedBackground = j.optBoolean("animatedBackground", d.animatedBackground),
            artStyle = j.optInt("artStyle", d.artStyle),
            fontScale = float("fontScale", d.fontScale),
            albumColumns = j.optInt("albumColumns", d.albumColumns),
            minSeconds = j.optInt("minSeconds", d.minSeconds),
            skipSilence = j.optBoolean("skipSilence", d.skipSilence),
            gestures = j.optBoolean("gestures", d.gestures),
            eqEnabled = j.optBoolean("eqEnabled", d.eqEnabled),
            eqBands = if (bands == null) emptyList() else List(bands.length()) { bands.getDouble(it).toFloat() },
            bass = float("bass", d.bass),
            surround = float("surround", d.surround),
        )
    }

    fun updateLibrary(change: (Library) -> Library) {
        val l = change(library.value)
        library.value = l
        val lists = JSONObject()
        l.playlists.forEach { (name, ids) -> lists.put(name, JSONArray(ids)) }
        val plays = JSONObject()
        l.plays.forEach { (id, n) -> plays.put(id.toString(), n) }
        val json = JSONObject()
            .put("favorites", JSONArray(l.favorites.toList()))
            .put("playlists", lists).put("plays", plays).put("recent", JSONArray(l.recent))
        prefs.edit().putString("library", json.toString()).apply()
    }

    private fun loadLibrary(): Library {
        val j = JSONObject(prefs.getString("library", "{}") ?: "{}")
        fun ids(a: JSONArray?) = if (a == null) emptyList() else List(a.length()) { a.getLong(it) }
        val lists = j.optJSONObject("playlists")
        val plays = j.optJSONObject("plays")
        return Library(
            favorites = ids(j.optJSONArray("favorites")).toSet(),
            playlists = lists?.keys()?.asSequence()?.associateWith { ids(lists.getJSONArray(it)) } ?: emptyMap(),
            plays = plays?.keys()?.asSequence()?.associate { it.toLong() to plays.getInt(it) } ?: emptyMap(),
            recent = ids(j.optJSONArray("recent")),
        )
    }

    fun saveSession(ids: List<Long>, index: Int, position: Long) {
        prefs.edit().putString("queue", ids.joinToString(",")).putInt("index", index)
            .putLong("position", position).apply()
    }

    fun session(): Triple<List<Long>, Int, Long> = Triple(
        (prefs.getString("queue", "") ?: "").split(",").mapNotNull { it.toLongOrNull() },
        prefs.getInt("index", 0),
        prefs.getLong("position", 0L),
    )
}
