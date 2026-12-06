package com.markreader.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

private val Context.readingPositionsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "markreader_reading_positions"
)

/** Less of a line than anyone could see, so a position this close to line 0 is the top. */
private const val TOP_LINE_TOLERANCE = 0.01f

/**
 * Where the reader was in a document.
 *
 * [line] is a source line of the file, counted from 0, with a fraction for how far through that
 * line's block the top of the reading area was. A line survives what a pixel offset does not: a
 * rotation, a font change, and a switch between the page and raw mode. [progress] is the share of
 * the document scrolled past, for a file that has become shorter than [line].
 */
data class ReadingPosition(val line: Float, val progress: Float) {

    /**
     * At the top, so there is nothing to restore. The page measures the line in floating point,
     * so the top can come back a hair above zero; that still counts.
     */
    val isStart: Boolean get() = line < TOP_LINE_TOLERANCE && progress <= 0f

    /** [line] if the document still has it, or null when only [progress] is left to go by. */
    fun lineWithin(lineCount: Int): Float? = line.takeIf { it < lineCount }
}

/**
 * The reading position of each file, by URI. Only the most recent [MAX_ENTRIES] are kept.
 *
 * Writes run in a scope of their own, so a position reported as the reader closes is still saved.
 */
class ReadingPositionRepository private constructor(private val context: Context) {

    private val key = stringPreferencesKey("positions")
    private val writes = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    suspend fun positionFor(uri: String): ReadingPosition? {
        val prefs = context.readingPositionsDataStore.data
            .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
            .first()
        return ReadingPositionCodec.parse(prefs[key]).firstOrNull { it.uri == uri }?.position
    }

    fun save(uri: String, position: ReadingPosition, timestamp: Long = System.currentTimeMillis()) {
        writes.launch {
            context.readingPositionsDataStore.edit { prefs ->
                val entries = ReadingPositionCodec.parse(prefs[key])
                prefs[key] = ReadingPositionCodec.serialize(
                    ReadingPositionCodec.record(entries, SavedPosition(uri, position, timestamp))
                )
            }
        }
    }

    companion object {
        @Volatile
        private var instance: ReadingPositionRepository? = null

        fun getInstance(context: Context): ReadingPositionRepository {
            return instance ?: synchronized(this) {
                instance ?: ReadingPositionRepository(context.applicationContext).also { instance = it }
            }
        }
    }
}

internal data class SavedPosition(val uri: String, val position: ReadingPosition, val savedAt: Long)

/** How many files keep a position. The oldest is dropped first. */
internal const val MAX_ENTRIES = 200

/** The stored form: a JSON array, newest first. Kept apart from DataStore so it can be tested. */
internal object ReadingPositionCodec {

    /** [entries] with [entry] in front, any older entry for its URI gone, capped at [MAX_ENTRIES]. */
    fun record(entries: List<SavedPosition>, entry: SavedPosition): List<SavedPosition> =
        (listOf(entry) + entries.filterNot { it.uri == entry.uri }).take(MAX_ENTRIES)

    fun parse(json: String?): List<SavedPosition> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(json)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val uri = obj.optString("uri")
                    val line = obj.optDouble("line", Double.NaN).toFloat()
                    val progress = obj.optDouble("progress", 0.0).toFloat()
                    if (uri.isNotBlank() && line.isFinite() && line >= 0f) {
                        add(
                            SavedPosition(
                                uri = uri,
                                position = ReadingPosition(line, progress.coerceIn(0f, 1f)),
                                savedAt = obj.optLong("at")
                            )
                        )
                    }
                }
            }.sortedByDescending { it.savedAt }
        }.getOrDefault(emptyList())
    }

    fun serialize(entries: List<SavedPosition>): String {
        val array = JSONArray()
        entries.forEach { entry ->
            array.put(
                JSONObject()
                    .put("uri", entry.uri)
                    .put("line", entry.position.line.toDouble())
                    .put("progress", entry.position.progress.toDouble())
                    .put("at", entry.savedAt)
            )
        }
        return array.toString()
    }
}
