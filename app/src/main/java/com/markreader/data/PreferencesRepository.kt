package com.markreader.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private const val DATASTORE_NAME = "markreader_preferences"

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(
    name = DATASTORE_NAME
)

class PreferencesRepository private constructor(private val context: Context) {
    private object Keys {
        val LEGACY_THEME = stringPreferencesKey("theme")
        val APP_THEME_MODE = stringPreferencesKey("app_theme_mode")
        val USE_DYNAMIC_COLORS = booleanPreferencesKey("use_dynamic_colors")
        val READER_LIGHT_THEME = stringPreferencesKey("reader_light_theme")
        val READER_DARK_THEME = stringPreferencesKey("reader_dark_theme")
        val READING_FONT = stringPreferencesKey("reading_font")
        val CODE_FONT = stringPreferencesKey("code_font")
        val FONT_SIZE = floatPreferencesKey("font_size")
        val LINE_HEIGHT = floatPreferencesKey("line_height")
        val TEXT_ALIGNMENT = stringPreferencesKey("text_alignment")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val VOLUME_KEYS_SCROLL = booleanPreferencesKey("volume_keys_scroll")
    }

    val preferences: Flow<UserPreferences> = context.dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(androidx.datastore.preferences.core.emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            val legacyTheme = prefs[Keys.LEGACY_THEME]?.let {
                runCatching { ReaderThemePreference.valueOf(it) }.getOrNull()
            }
            val appThemeMode = prefs[Keys.APP_THEME_MODE]?.let {
                runCatching { AppThemeModePreference.valueOf(it) }.getOrNull()
            }
                ?: when (legacyTheme) {
                    ReaderThemePreference.Amoled,
                    ReaderThemePreference.Dark -> AppThemeModePreference.Dark
                    ReaderThemePreference.Sepia,
                    ReaderThemePreference.Light -> AppThemeModePreference.Light
                    null -> AppThemeModePreference.System
                }
            val readerLightTheme = prefs[Keys.READER_LIGHT_THEME]?.let {
                runCatching { ReaderThemePreference.valueOf(it) }.getOrNull()
            }?.takeIf { it == ReaderThemePreference.Light || it == ReaderThemePreference.Sepia }
                ?: when (legacyTheme) {
                    ReaderThemePreference.Sepia -> ReaderThemePreference.Sepia
                    else -> ReaderThemePreference.Light
                }
            val readerDarkTheme = prefs[Keys.READER_DARK_THEME]?.let {
                runCatching { ReaderThemePreference.valueOf(it) }.getOrNull()
            }?.takeIf { it == ReaderThemePreference.Dark || it == ReaderThemePreference.Amoled }
                ?: when (legacyTheme) {
                    ReaderThemePreference.Amoled -> ReaderThemePreference.Amoled
                    else -> ReaderThemePreference.Dark
                }
            val readingFont = prefs[Keys.READING_FONT]?.let {
                when (it) {
                    "SystemSans" -> ReadingFontPreference.MerriweatherSans
                    else -> runCatching { ReadingFontPreference.valueOf(it) }.getOrNull()
                }
            }
                ?: ReadingFontPreference.Merriweather
            val codeFont = prefs[Keys.CODE_FONT]?.let {
                runCatching { CodeFontPreference.valueOf(it) }.getOrNull()
            }
                ?: CodeFontPreference.JetBrainsMono
            val fontSize = prefs[Keys.FONT_SIZE] ?: DEFAULT_FONT_SIZE_SP
            val lineHeight = prefs[Keys.LINE_HEIGHT] ?: DEFAULT_LINE_HEIGHT
            val alignment = prefs[Keys.TEXT_ALIGNMENT]?.let {
                runCatching { TextAlignmentPreference.valueOf(it) }.getOrNull()
            }
                ?: TextAlignmentPreference.Left

            UserPreferences(
                appThemeMode = appThemeMode,
                useDynamicColors = prefs[Keys.USE_DYNAMIC_COLORS] ?: true,
                readerLightTheme = readerLightTheme,
                readerDarkTheme = readerDarkTheme,
                readingFont = readingFont,
                codeFont = codeFont,
                fontSizeSp = fontSize,
                lineHeight = lineHeight,
                textAlignment = alignment,
                keepScreenOn = prefs[Keys.KEEP_SCREEN_ON] ?: false,
                volumeKeysScroll = prefs[Keys.VOLUME_KEYS_SCROLL] ?: false
            )
        }

    suspend fun setAppThemeMode(themeMode: AppThemeModePreference) {
        context.dataStore.edit { it[Keys.APP_THEME_MODE] = themeMode.name }
    }

    suspend fun setUseDynamicColors(enabled: Boolean) {
        context.dataStore.edit { it[Keys.USE_DYNAMIC_COLORS] = enabled }
    }

    suspend fun setReaderLightTheme(theme: ReaderThemePreference) {
        val safeTheme =
            if (theme == ReaderThemePreference.Sepia) ReaderThemePreference.Sepia else ReaderThemePreference.Light
        context.dataStore.edit { it[Keys.READER_LIGHT_THEME] = safeTheme.name }
    }

    suspend fun setReaderDarkTheme(theme: ReaderThemePreference) {
        val safeTheme =
            if (theme == ReaderThemePreference.Amoled) ReaderThemePreference.Amoled else ReaderThemePreference.Dark
        context.dataStore.edit { it[Keys.READER_DARK_THEME] = safeTheme.name }
    }

    suspend fun setReadingFont(font: ReadingFontPreference) {
        context.dataStore.edit { it[Keys.READING_FONT] = font.name }
    }

    suspend fun setCodeFont(font: CodeFontPreference) {
        context.dataStore.edit { it[Keys.CODE_FONT] = font.name }
    }

    suspend fun setFontSize(sizeSp: Float) {
        context.dataStore.edit { it[Keys.FONT_SIZE] = sizeSp }
    }

    suspend fun setLineHeight(height: Float) {
        context.dataStore.edit { it[Keys.LINE_HEIGHT] = height }
    }

    suspend fun setTextAlignment(alignment: TextAlignmentPreference) {
        context.dataStore.edit { it[Keys.TEXT_ALIGNMENT] = alignment.name }
    }

    suspend fun setKeepScreenOn(enabled: Boolean) {
        context.dataStore.edit { it[Keys.KEEP_SCREEN_ON] = enabled }
    }

    suspend fun setVolumeKeysScroll(enabled: Boolean) {
        context.dataStore.edit { it[Keys.VOLUME_KEYS_SCROLL] = enabled }
    }

    companion object {
        @Volatile
        private var instance: PreferencesRepository? = null

        fun getInstance(context: Context): PreferencesRepository {
            return instance ?: synchronized(this) {
                instance ?: PreferencesRepository(context.applicationContext).also { instance = it }
            }
        }
    }
}
