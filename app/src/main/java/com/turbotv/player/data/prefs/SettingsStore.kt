package com.turbotv.player.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.gson.Gson
import com.turbotv.player.data.model.AppThemeId
import com.turbotv.player.data.model.ArabicDialect
import com.turbotv.player.data.model.BufferProfile
import com.turbotv.player.data.model.LastChannelSnapshot
import com.turbotv.player.data.model.SortMode
import com.turbotv.player.data.model.SubtitleMode
import com.turbotv.player.data.model.VideoScaleMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.MessageDigest

private val Context.turboDataStore: DataStore<Preferences> by preferencesDataStore(name = "turbotv_prefs")

data class PlayerSettings(
    val themeId: AppThemeId = AppThemeId.ELECTRIC_BLUE,
    val activeProfileId: Long = 1L,
    val sortMode: SortMode = SortMode.NUMBER,
    val autoRefreshHours: Int = 24,
    val parentalPinHash: String = "",
    val videoScaleMode: VideoScaleMode = VideoScaleMode.FILL_LANDSCAPE,
    val bufferProfile: BufferProfile = BufferProfile.BALANCED,
    val lowNetMode: Boolean = false,
    val hwDecoder: Boolean = true,
    val autoReconnect: Boolean = true,
    val sleepTimerMinutes: Int = 0,
    val autoPlayNextEpisode: Boolean = true,
    val subtitleMode: SubtitleMode = SubtitleMode.AUTO,
    val arabicDialect: ArabicDialect = ArabicDialect.EGYPTIAN,
    val captionFontSizeSp: Float = 15f,
    val liveTranslationEnabled: Boolean = false,
    val selectedSpeechModelId: String = "en_small",
    val lastChannel: LastChannelSnapshot? = null
) {
    val isParentalPinSet: Boolean get() = parentalPinHash.isNotBlank()
}

class SettingsStore(private val context: Context) {

    private val gson = Gson()

    private object Keys {
        val THEME_ID = stringPreferencesKey("theme_id")
        val ACTIVE_PROFILE_ID = longPreferencesKey("active_profile_id")
        val SORT_MODE = stringPreferencesKey("sort_mode")
        val AUTO_REFRESH_HOURS = intPreferencesKey("auto_refresh_hours")
        val PARENTAL_PIN_HASH = stringPreferencesKey("parental_pin_hash")
        val VIDEO_SCALE_MODE = stringPreferencesKey("video_scale_mode")
        val BUFFER_PROFILE = stringPreferencesKey("buffer_profile")
        val LOW_NET_MODE = booleanPreferencesKey("low_net_mode")
        val HW_DECODER = booleanPreferencesKey("hw_decoder")
        val AUTO_RECONNECT = booleanPreferencesKey("auto_reconnect")
        val SLEEP_TIMER_MINUTES = intPreferencesKey("sleep_timer_minutes")
        val AUTO_PLAY_NEXT_EPISODE = booleanPreferencesKey("auto_play_next_episode")
        val SUBTITLE_MODE = stringPreferencesKey("subtitle_mode")
        val ARABIC_DIALECT = stringPreferencesKey("arabic_dialect")
        val CAPTION_FONT_SIZE = floatPreferencesKey("caption_font_size")
        val LIVE_TRANSLATION_ENABLED = booleanPreferencesKey("live_translation_enabled")
        val SELECTED_SPEECH_MODEL = stringPreferencesKey("selected_speech_model")
        val LAST_CHANNEL_JSON = stringPreferencesKey("last_channel_json")
    }

    val settingsFlow: Flow<PlayerSettings> = context.turboDataStore.data.map { prefs ->
        PlayerSettings(
            themeId = enumOrDefault(prefs[Keys.THEME_ID], AppThemeId.ELECTRIC_BLUE),
            activeProfileId = prefs[Keys.ACTIVE_PROFILE_ID] ?: 1L,
            sortMode = enumOrDefault(prefs[Keys.SORT_MODE], SortMode.NUMBER),
            autoRefreshHours = prefs[Keys.AUTO_REFRESH_HOURS] ?: 24,
            parentalPinHash = prefs[Keys.PARENTAL_PIN_HASH] ?: "",
            videoScaleMode = enumOrDefault(prefs[Keys.VIDEO_SCALE_MODE], VideoScaleMode.FILL_LANDSCAPE),
            bufferProfile = enumOrDefault(prefs[Keys.BUFFER_PROFILE], BufferProfile.BALANCED),
            lowNetMode = prefs[Keys.LOW_NET_MODE] ?: false,
            hwDecoder = prefs[Keys.HW_DECODER] ?: true,
            autoReconnect = prefs[Keys.AUTO_RECONNECT] ?: true,
            sleepTimerMinutes = prefs[Keys.SLEEP_TIMER_MINUTES] ?: 0,
            autoPlayNextEpisode = prefs[Keys.AUTO_PLAY_NEXT_EPISODE] ?: true,
            subtitleMode = enumOrDefault(prefs[Keys.SUBTITLE_MODE], SubtitleMode.AUTO),
            arabicDialect = enumOrDefault(prefs[Keys.ARABIC_DIALECT], ArabicDialect.EGYPTIAN),
            captionFontSizeSp = prefs[Keys.CAPTION_FONT_SIZE] ?: 15f,
            liveTranslationEnabled = prefs[Keys.LIVE_TRANSLATION_ENABLED] ?: false,
            selectedSpeechModelId = prefs[Keys.SELECTED_SPEECH_MODEL] ?: "en_small",
            lastChannel = prefs[Keys.LAST_CHANNEL_JSON]?.let {
                runCatching { gson.fromJson(it, LastChannelSnapshot::class.java) }.getOrNull()
            }
        )
    }

    suspend fun getCurrent(): PlayerSettings = settingsFlow.first()

    suspend fun setTheme(themeId: AppThemeId) = edit { it[Keys.THEME_ID] = themeId.name }
    suspend fun setActiveProfile(id: Long) = edit { it[Keys.ACTIVE_PROFILE_ID] = id }
    suspend fun setSortMode(mode: SortMode) = edit { it[Keys.SORT_MODE] = mode.name }
    suspend fun setAutoRefreshHours(hours: Int) = edit { it[Keys.AUTO_REFRESH_HOURS] = hours }
    suspend fun setParentalPin(rawPin: String) = edit {
        it[Keys.PARENTAL_PIN_HASH] = if (rawPin.isBlank()) "" else sha256(rawPin)
    }
    suspend fun setParentalPinHash(hash: String) = edit { it[Keys.PARENTAL_PIN_HASH] = hash }
    suspend fun verifyPin(rawPin: String): Boolean {
        val current = getCurrent().parentalPinHash
        return current.isBlank() || current == sha256(rawPin)
    }
    suspend fun setVideoScaleMode(mode: VideoScaleMode) = edit { it[Keys.VIDEO_SCALE_MODE] = mode.name }
    suspend fun setBufferProfile(profile: BufferProfile) = edit { it[Keys.BUFFER_PROFILE] = profile.name }
    suspend fun setLowNetMode(enabled: Boolean) = edit {
        it[Keys.LOW_NET_MODE] = enabled
        if (enabled) it[Keys.BUFFER_PROFILE] = BufferProfile.LOW_NET.name
    }
    suspend fun setHwDecoder(enabled: Boolean) = edit { it[Keys.HW_DECODER] = enabled }
    suspend fun setAutoReconnect(enabled: Boolean) = edit { it[Keys.AUTO_RECONNECT] = enabled }
    suspend fun setSleepTimerMinutes(minutes: Int) = edit { it[Keys.SLEEP_TIMER_MINUTES] = minutes }
    suspend fun setAutoPlayNextEpisode(enabled: Boolean) = edit { it[Keys.AUTO_PLAY_NEXT_EPISODE] = enabled }
    suspend fun setSubtitleMode(mode: SubtitleMode) = edit { it[Keys.SUBTITLE_MODE] = mode.name }
    suspend fun setArabicDialect(dialect: ArabicDialect) = edit { it[Keys.ARABIC_DIALECT] = dialect.name }
    suspend fun setCaptionFontSize(sp: Float) = edit { it[Keys.CAPTION_FONT_SIZE] = sp.coerceIn(11f, 26f) }
    suspend fun setLiveTranslationEnabled(enabled: Boolean) = edit { it[Keys.LIVE_TRANSLATION_ENABLED] = enabled }
    suspend fun setSelectedSpeechModel(modelId: String) = edit { it[Keys.SELECTED_SPEECH_MODEL] = modelId }
    suspend fun setLastChannel(snapshot: LastChannelSnapshot?) = edit {
        if (snapshot == null) it.remove(Keys.LAST_CHANNEL_JSON)
        else it[Keys.LAST_CHANNEL_JSON] = gson.toJson(snapshot)
    }

    suspend fun restoreAll(settings: PlayerSettings) = edit { prefs ->
        prefs[Keys.THEME_ID] = settings.themeId.name
        prefs[Keys.ACTIVE_PROFILE_ID] = settings.activeProfileId
        prefs[Keys.SORT_MODE] = settings.sortMode.name
        prefs[Keys.AUTO_REFRESH_HOURS] = settings.autoRefreshHours
        prefs[Keys.PARENTAL_PIN_HASH] = settings.parentalPinHash
        prefs[Keys.VIDEO_SCALE_MODE] = settings.videoScaleMode.name
        prefs[Keys.BUFFER_PROFILE] = settings.bufferProfile.name
        prefs[Keys.LOW_NET_MODE] = settings.lowNetMode
        prefs[Keys.HW_DECODER] = settings.hwDecoder
        prefs[Keys.AUTO_RECONNECT] = settings.autoReconnect
        prefs[Keys.AUTO_PLAY_NEXT_EPISODE] = settings.autoPlayNextEpisode
        prefs[Keys.SUBTITLE_MODE] = settings.subtitleMode.name
        prefs[Keys.ARABIC_DIALECT] = settings.arabicDialect.name
        prefs[Keys.CAPTION_FONT_SIZE] = settings.captionFontSizeSp
        prefs[Keys.LIVE_TRANSLATION_ENABLED] = settings.liveTranslationEnabled
        prefs[Keys.SELECTED_SPEECH_MODEL] = settings.selectedSpeechModelId
        if (settings.lastChannel != null) {
            prefs[Keys.LAST_CHANNEL_JSON] = gson.toJson(settings.lastChannel)
        }
    }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.turboDataStore.edit(block)
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(raw: String?, default: T): T {
        if (raw.isNullOrBlank()) return default
        return runCatching { enumValueOf<T>(raw) }.getOrDefault(default)
    }

    private fun sha256(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
