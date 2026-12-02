package com.muji.mp3player.data

import android.content.Context
import com.muji.mp3player.audio.AmbientType
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

data class TrackFootprintStat(
    val id: String,
    val title: String,
    val artist: String,
    val playMs: Long,
    val playCount: Int
)

data class WeeklyFootprintSummary(
    val weekLabel: String,
    val totalListeningMs: Long,
    val totalAmbientMs: Long,
    val topTracks: List<TrackFootprintStat>,
    val favoriteAmbient: AmbientType?,
    val favoriteAmbientMs: Long
)

class ListeningStatsRepository(context: Context) {

    private val prefs = context.getSharedPreferences("hiroi_listening_stats", Context.MODE_PRIVATE)

    private fun currentWeekKey(): String {
        val cal = Calendar.getInstance()
        cal.firstDayOfWeek = Calendar.MONDAY
        val year = cal.get(Calendar.YEAR)
        val week = cal.get(Calendar.WEEK_OF_YEAR)
        return "%04d-W%02d".format(year, week)
    }

    private fun currentWeekDisplayLabel(): String {
        val cal = Calendar.getInstance()
        cal.firstDayOfWeek = Calendar.MONDAY
        val year = cal.get(Calendar.YEAR)
        val week = cal.get(Calendar.WEEK_OF_YEAR)
        return "$year · 第 $week 週"
    }

    @Synchronized
    private fun loadWeekJson(): JSONObject {
        val key = currentWeekKey()
        val storedKey = prefs.getString("week_key", "")
        if (storedKey != key) {
            val fresh = JSONObject().apply {
                put("totalListeningMs", 0L)
                put("totalAmbientMs", 0L)
                put("tracks", JSONObject())
                put("ambient", JSONObject())
            }
            prefs.edit()
                .putString("week_key", key)
                .putString("week_data", fresh.toString())
                .apply()
            return fresh
        }
        val raw = prefs.getString("week_data", null) ?: "{}"
        return runCatching { JSONObject(raw) }.getOrElse { JSONObject() }
    }

    @Synchronized
    private fun saveWeekJson(obj: JSONObject) {
        prefs.edit()
            .putString("week_key", currentWeekKey())
            .putString("week_data", obj.toString())
            .apply()
    }

    @Synchronized
    fun recordTrackPlayStart(trackId: String, title: String, artist: String) {
        val root = loadWeekJson()
        val tracks = root.optJSONObject("tracks") ?: JSONObject().also { root.put("tracks", it) }
        val item = tracks.optJSONObject(trackId) ?: JSONObject()
        item.put("title", title)
        item.put("artist", artist)
        item.put("playMs", item.optLong("playMs", 0L))
        item.put("playCount", item.optInt("playCount", 0) + 1)
        tracks.put(trackId, item)
        saveWeekJson(root)
    }

    @Synchronized
    fun recordPlaybackDelta(
        trackId: String?,
        trackTitle: String?,
        trackArtist: String?,
        trackDeltaMs: Long,
        ambientType: AmbientType,
        ambientDeltaMs: Long
    ) {
        if (trackDeltaMs <= 0L && ambientDeltaMs <= 0L) return
        val root = loadWeekJson()

        if (trackId != null && trackDeltaMs > 0L) {
            root.put("totalListeningMs", root.optLong("totalListeningMs", 0L) + trackDeltaMs)
            val tracks = root.optJSONObject("tracks") ?: JSONObject().also { root.put("tracks", it) }
            val item = tracks.optJSONObject(trackId) ?: JSONObject()
            if (!trackTitle.isNullOrBlank()) item.put("title", trackTitle)
            if (!trackArtist.isNullOrBlank()) item.put("artist", trackArtist)
            item.put("playMs", item.optLong("playMs", 0L) + trackDeltaMs)
            tracks.put(trackId, item)
        }

        if (ambientType != AmbientType.NONE && ambientDeltaMs > 0L) {
            root.put("totalAmbientMs", root.optLong("totalAmbientMs", 0L) + ambientDeltaMs)
            val amb = root.optJSONObject("ambient") ?: JSONObject().also { root.put("ambient", it) }
            amb.put(ambientType.name, amb.optLong(ambientType.name, 0L) + ambientDeltaMs)
        }

        saveWeekJson(root)
    }

    @Synchronized
    fun getWeeklySummary(): WeeklyFootprintSummary {
        val root = loadWeekJson()
        val totalListeningMs = root.optLong("totalListeningMs", 0L)
        val totalAmbientMs = root.optLong("totalAmbientMs", 0L)

        val tracksObj = root.optJSONObject("tracks") ?: JSONObject()
        val trackList = mutableListOf<TrackFootprintStat>()
        val keys = tracksObj.keys()
        while (keys.hasNext()) {
            val id = keys.next()
            val item = tracksObj.optJSONObject(id) ?: continue
            val playMs = item.optLong("playMs", 0L)
            val count = item.optInt("playCount", 0)
            if (playMs > 0L || count > 0) {
                trackList.add(
                    TrackFootprintStat(
                        id = id,
                        title = item.optString("title", "未知歌曲"),
                        artist = item.optString("artist", ""),
                        playMs = playMs,
                        playCount = count
                    )
                )
            }
        }
        val topTracks = trackList
            .sortedWith(compareByDescending<TrackFootprintStat> { it.playMs }.thenByDescending { it.playCount })
            .take(3)

        val ambObj = root.optJSONObject("ambient") ?: JSONObject()
        var bestAmbient: AmbientType? = null
        var bestAmbientMs = 0L
        AmbientType.entries.filter { it != AmbientType.NONE }.forEach { type ->
            val ms = ambObj.optLong(type.name, 0L)
            if (ms > bestAmbientMs) {
                bestAmbientMs = ms
                bestAmbient = type
            }
        }

        return WeeklyFootprintSummary(
            weekLabel = currentWeekDisplayLabel(),
            totalListeningMs = totalListeningMs,
            totalAmbientMs = totalAmbientMs,
            topTracks = topTracks,
            favoriteAmbient = bestAmbient,
            favoriteAmbientMs = bestAmbientMs
        )
    }
}
