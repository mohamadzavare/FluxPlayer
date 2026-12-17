package com.cdm.player.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

data class AppSettings(
    val accent: String = "silver",
    val resumeEnabled: Boolean = true,
    val gesturesEnabled: Boolean = true,
    val subtitleSizeSp: Int = 18,
    val subtitleColor: String = "#FFFFFF",
    val subtitleBackground: Boolean = true,
    val subtitleBottomPaddingDp: Int = 24,
    val autoUpdateCheck: Boolean = true,
    val updateRepo: String = "mohamadzavare/FluxPlayer",
    val backgroundPlay: Boolean = false,
    val volumeBoostPercent: Int = 100,
    val audioDelayMs: Int = 0,
    val equalizerEnabled: Boolean = false,
    val equalizerPreset: String = "flat",
    val gridView: Boolean = false,
    val nightMode: Boolean = false,
)

private val Context.dataStore by preferencesDataStore(name = "cdm_player")

class Prefs(private val context: Context) {

    private object Keys {
        val accent = stringPreferencesKey("accent")
        val resume = booleanPreferencesKey("resume")
        val gestures = booleanPreferencesKey("gestures")
        val subSize = intPreferencesKey("sub_size")
        val subColor = stringPreferencesKey("sub_color")
        val subBg = booleanPreferencesKey("sub_bg")
        val subBottom = intPreferencesKey("sub_bottom")
        val autoUpdate = booleanPreferencesKey("auto_update")
        val updateRepo = stringPreferencesKey("update_repo")
        val backgroundPlay = booleanPreferencesKey("background_play")
        val recents = stringPreferencesKey("recents_json")
        val favorites = stringSetPreferencesKey("favorites")
        val recentUrls = stringPreferencesKey("recent_urls_json")
        val bookmarks = stringPreferencesKey("bookmarks_json")
        val servers = stringPreferencesKey("servers_json")
        val privateUris = stringSetPreferencesKey("private_uris")
        val pinHash = stringPreferencesKey("private_pin_hash")
        val boost = intPreferencesKey("volume_boost")
        val audioDelay = intPreferencesKey("audio_delay_ms")
        val eqEnabled = booleanPreferencesKey("eq_enabled")
        val eqPreset = stringPreferencesKey("eq_preset")
        val eqBands = stringPreferencesKey("eq_bands_json")
        val gridView = booleanPreferencesKey("grid_view")
        val nightMode = booleanPreferencesKey("night_mode")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { p ->
        AppSettings(
            accent = p[Keys.accent] ?: "silver",
            resumeEnabled = p[Keys.resume] ?: true,
            gesturesEnabled = p[Keys.gestures] ?: true,
            subtitleSizeSp = p[Keys.subSize] ?: 18,
            subtitleColor = p[Keys.subColor] ?: "#FFFFFF",
            subtitleBackground = p[Keys.subBg] ?: true,
            subtitleBottomPaddingDp = p[Keys.subBottom] ?: 24,
            autoUpdateCheck = p[Keys.autoUpdate] ?: true,
            // v1.2 rename: installs that still hold the old default repo
            // (CDM Player era) are migrated to the new Flux Player repo.
            updateRepo = when (val saved = p[Keys.updateRepo]) {
                null, "mohamadzavare/cdm-player", "mohamadzavare/flux-player" -> "mohamadzavare/FluxPlayer"
                else -> saved
            },
            backgroundPlay = p[Keys.backgroundPlay] ?: false,
            volumeBoostPercent = p[Keys.boost] ?: 100,
            audioDelayMs = p[Keys.audioDelay] ?: 0,
            equalizerEnabled = p[Keys.eqEnabled] ?: false,
            equalizerPreset = p[Keys.eqPreset] ?: "flat",
            gridView = p[Keys.gridView] ?: false,
            nightMode = p[Keys.nightMode] ?: false,
        )
    }

    suspend fun setAccent(v: String) = edit { it[Keys.accent] = v }
    suspend fun setResume(v: Boolean) = edit { it[Keys.resume] = v }
    suspend fun setGestures(v: Boolean) = edit { it[Keys.gestures] = v }
    suspend fun setSubtitleSize(v: Int) = edit { it[Keys.subSize] = v }
    suspend fun setSubtitleColor(v: String) = edit { it[Keys.subColor] = v }
    suspend fun setSubtitleBackground(v: Boolean) = edit { it[Keys.subBg] = v }
    suspend fun setSubtitleBottom(v: Int) = edit { it[Keys.subBottom] = v }
    suspend fun setAutoUpdate(v: Boolean) = edit { it[Keys.autoUpdate] = v }
    suspend fun setUpdateRepo(v: String) = edit { it[Keys.updateRepo] = v }
    suspend fun setBackgroundPlay(v: Boolean) = edit { it[Keys.backgroundPlay] = v }
    suspend fun setVolumeBoost(v: Int) = edit { it[Keys.boost] = v.coerceIn(100, 200) }
    suspend fun setAudioDelay(v: Int) = edit { it[Keys.audioDelay] = v.coerceIn(-2000, 2000) }
    suspend fun setEqualizerEnabled(v: Boolean) = edit { it[Keys.eqEnabled] = v }
    suspend fun setEqualizerPreset(v: String) = edit { it[Keys.eqPreset] = v }
    suspend fun setGridView(v: Boolean) = edit { it[Keys.gridView] = v }
    suspend fun setNightMode(v: Boolean) = edit { it[Keys.nightMode] = v }
    suspend fun setEqualizerBands(levels: List<Int>) =
        edit { it[Keys.eqBands] = JSONArray(levels).toString() }
    suspend fun equalizerBands(): List<Int> {
        val raw = context.dataStore.data.first()[Keys.eqBands] ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw); List(arr.length()) { arr.optInt(it) }
        }.getOrDefault(emptyList())
    }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.dataStore.edit(block)
    }

    val recents: Flow<List<RecentItem>> = context.dataStore.data.map { p ->
        parseRecents(p[Keys.recents])
    }

    suspend fun addRecent(uri: String, title: String, positionMs: Long, durationMs: Long) {
        val current = recents.first().filterNot { it.uri == uri }.toMutableList()
        current.add(0, RecentItem(uri, title, positionMs, durationMs, System.currentTimeMillis()))
        val capped = current.take(100)
        edit { it[Keys.recents] = recentsToJson(capped) }
    }

    suspend fun savePosition(uri: String, title: String, positionMs: Long, durationMs: Long) =
        addRecent(uri, title, positionMs, durationMs)

    suspend fun positionFor(uri: String): Long =
        recents.first().firstOrNull { it.uri == uri }?.positionMs ?: 0L

    val favorites: Flow<Set<String>> = context.dataStore.data.map { p ->
        p[Keys.favorites] ?: emptySet()
    }

    suspend fun toggleFavorite(uri: String) {
        edit { p ->
            val cur = (p[Keys.favorites] ?: emptySet()).toMutableSet()
            if (!cur.add(uri)) cur.remove(uri)
            p[Keys.favorites] = cur
        }
    }

    val recentUrls: Flow<List<String>> = context.dataStore.data.map { p ->
        parseStringList(p[Keys.recentUrls])
    }

    suspend fun addRecentUrl(url: String) {
        val current = recentUrls.first().filterNot { it == url }.toMutableList()
        current.add(0, url)
        edit { it[Keys.recentUrls] = JSONArray(current.take(30)).toString() }
    }


    val bookmarks: Flow<List<Bookmark>> = context.dataStore.data.map { p ->
        val raw = p[Keys.bookmarks]
        if (raw.isNullOrBlank()) emptyList() else runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                Bookmark(o.optString("uri"), o.optString("title"), o.optLong("pos"),
                    o.optString("label"), o.optLong("created"))
            }.filter { it.uri.isNotBlank() }
        }.getOrDefault(emptyList())
    }

    suspend fun addBookmark(b: Bookmark) {
        val cur = (bookmarks.first() + b).sortedBy { it.positionMs }
        edit { it[Keys.bookmarks] = JSONArray(cur.map { x ->
            JSONObject().put("uri", x.uri).put("title", x.title).put("pos", x.positionMs)
                .put("label", x.label).put("created", x.createdMs)
        }).toString() }
    }

    suspend fun removeBookmark(b: Bookmark) {
        val cur = bookmarks.first().filterNot {
            it.uri == b.uri && it.positionMs == b.positionMs && it.createdMs == b.createdMs
        }
        edit { it[Keys.bookmarks] = JSONArray(cur.map { x ->
            JSONObject().put("uri", x.uri).put("title", x.title).put("pos", x.positionMs)
                .put("label", x.label).put("created", x.createdMs)
        }).toString() }
    }

    val servers: Flow<List<SavedServer>> = context.dataStore.data.map { p ->
        val raw = p[Keys.servers]
        if (raw.isNullOrBlank()) emptyList() else runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                SavedServer(o.optString("id"), o.optString("name"), o.optString("protocol"),
                    o.optString("host"), o.optInt("port"), o.optString("user"),
                    o.optString("pass"), o.optString("path"))
            }.filter { it.host.isNotBlank() }
        }.getOrDefault(emptyList())
    }

    private fun serversJson(list: List<SavedServer>): String =
        JSONArray(list.map { x ->
            JSONObject().put("id", x.id).put("name", x.name).put("protocol", x.protocol)
                .put("host", x.host).put("port", x.port).put("user", x.username)
                .put("pass", x.password).put("path", x.path)
        }).toString()

    suspend fun saveServer(server: SavedServer) {
        val cur = servers.first().filterNot { it.id == server.id } + server
        edit { it[Keys.servers] = serversJson(cur) }
    }

    suspend fun removeServer(id: String) {
        val cur = servers.first().filterNot { it.id == id }
        edit { it[Keys.servers] = serversJson(cur) }
    }

    val privateUris: Flow<Set<String>> = context.dataStore.data.map { p ->
        p[Keys.privateUris] ?: emptySet()
    }

    suspend fun setPrivate(uri: String, private: Boolean) {
        edit { p ->
            val cur = (p[Keys.privateUris] ?: emptySet()).toMutableSet()
            if (private) cur.add(uri) else cur.remove(uri)
            p[Keys.privateUris] = cur
        }
    }

    suspend fun pinHash(): String? = context.dataStore.data.first()[Keys.pinHash]
    suspend fun setPinHash(hash: String) = edit { it[Keys.pinHash] = hash }

    private fun parseRecents(json: String?): List<RecentItem> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                RecentItem(
                    uri = o.optString("uri"),
                    title = o.optString("title"),
                    positionMs = o.optLong("pos"),
                    durationMs = o.optLong("dur"),
                    lastPlayedMs = o.optLong("last"),
                )
            }.filter { it.uri.isNotBlank() }
        }.getOrDefault(emptyList())
    }

    private fun recentsToJson(items: List<RecentItem>): String {
        val arr = JSONArray()
        items.forEach {
            arr.put(
                JSONObject()
                    .put("uri", it.uri)
                    .put("title", it.title)
                    .put("pos", it.positionMs)
                    .put("dur", it.durationMs)
                    .put("last", it.lastPlayedMs),
            )
        }
        return arr.toString()
    }

    private fun parseStringList(json: String?): List<String> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            List(arr.length()) { arr.optString(it) }.filter { it.isNotBlank() }
        }.getOrDefault(emptyList())
    }
}
