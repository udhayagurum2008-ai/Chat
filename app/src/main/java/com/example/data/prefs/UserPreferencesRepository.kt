package com.example.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.mesh.RelayPolicy
import com.example.ui.theme.ChatTextSize
import com.example.ui.theme.ChatWallpaper
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.campusMeshDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "campus_mesh_prefs",
)

data class UserProfilePrefs(
    val onboardingCompleted: Boolean = false,
    val safetyAccepted: Boolean = false,
    val displayName: String = "",
    val aboutText: String = "On Campus Mesh",
    val avatarColorIndex: Int = 0,
    val photoPath: String? = null,
    val friendCode: String = "",
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val chatTextSize: ChatTextSize = ChatTextSize.DEFAULT,
    val chatWallpaper: ChatWallpaper = ChatWallpaper.MIDNIGHT_GRID,
    val reduceMotion: Boolean = false,
    val demoModeEnabled: Boolean = true,
    val liveMeshEnabled: Boolean = true,
    val relayPolicy: RelayPolicy = RelayPolicy.ONLY_WHILE_CHARGING,
    val relayStorageCapMb: Int = 200,
    val maxActiveLinks: Int = 4,
    val resumeOnBoot: Boolean = true,
    val sendReadReceipts: Boolean = true,
)

class UserPreferencesRepository(private val context: Context) {

    private val dataStore = context.campusMeshDataStore

    val userPrefsFlow: Flow<UserProfilePrefs> = dataStore.data.map { prefs ->
        UserProfilePrefs(
            onboardingCompleted = prefs[KEY_ONBOARDING_DONE] ?: false,
            safetyAccepted = prefs[KEY_SAFETY_ACCEPTED] ?: false,
            displayName = prefs[KEY_DISPLAY_NAME] ?: "",
            aboutText = prefs[KEY_ABOUT_TEXT] ?: "On Campus Mesh",
            avatarColorIndex = prefs[KEY_AVATAR_COLOR] ?: 0,
            photoPath = prefs[KEY_PHOTO_PATH],
            friendCode = prefs[KEY_FRIEND_CODE] ?: "",
            themeMode = prefs[KEY_THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.SYSTEM,
            chatTextSize = prefs[KEY_TEXT_SIZE]?.let { runCatching { ChatTextSize.valueOf(it) }.getOrNull() }
                ?: ChatTextSize.DEFAULT,
            chatWallpaper = prefs[KEY_WALLPAPER]?.let { runCatching { ChatWallpaper.valueOf(it) }.getOrNull() }
                ?: ChatWallpaper.MIDNIGHT_GRID,
            reduceMotion = prefs[KEY_REDUCE_MOTION] ?: false,
            demoModeEnabled = prefs[KEY_DEMO_MODE] ?: true,
            liveMeshEnabled = prefs[KEY_LIVE_MESH_ENABLED] ?: true,
            relayPolicy = prefs[KEY_RELAY_POLICY]?.let { runCatching { RelayPolicy.valueOf(it) }.getOrNull() }
                ?: RelayPolicy.ONLY_WHILE_CHARGING,
            relayStorageCapMb = (prefs[KEY_RELAY_CAP_MB] ?: 200).coerceIn(50, 500),
            maxActiveLinks = (prefs[KEY_MAX_LINKS] ?: 4).coerceIn(3, 5),
            resumeOnBoot = prefs[KEY_RESUME_ON_BOOT] ?: true,
            sendReadReceipts = prefs[KEY_READ_RECEIPTS] ?: true,
        )
    }

    suspend fun saveProfile(
        displayName: String,
        aboutText: String,
        avatarColorIndex: Int,
        photoPath: String?,
        friendCode: String,
    ) {
        dataStore.edit { prefs ->
            prefs[KEY_DISPLAY_NAME] = displayName.trim()
            prefs[KEY_ABOUT_TEXT] = aboutText.trim().ifEmpty { "On Campus Mesh" }
            prefs[KEY_AVATAR_COLOR] = avatarColorIndex
            if (photoPath != null) {
                prefs[KEY_PHOTO_PATH] = photoPath
            } else {
                prefs.remove(KEY_PHOTO_PATH)
            }
            prefs[KEY_FRIEND_CODE] = friendCode
        }
    }

    suspend fun markSafetyAccepted() {
        dataStore.edit { it[KEY_SAFETY_ACCEPTED] = true }
    }

    suspend fun markOnboardingCompleted() {
        dataStore.edit { it[KEY_ONBOARDING_DONE] = true }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[KEY_THEME_MODE] = mode.name }
    }

    suspend fun setChatTextSize(size: ChatTextSize) {
        dataStore.edit { it[KEY_TEXT_SIZE] = size.name }
    }

    suspend fun setChatWallpaper(wallpaper: ChatWallpaper) {
        dataStore.edit { it[KEY_WALLPAPER] = wallpaper.name }
    }

    suspend fun setReduceMotion(enabled: Boolean) {
        dataStore.edit { it[KEY_REDUCE_MOTION] = enabled }
    }

    suspend fun setDemoModeEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_DEMO_MODE] = enabled }
    }

    suspend fun setLiveMeshEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_LIVE_MESH_ENABLED] = enabled }
    }

    suspend fun setRelayPolicy(policy: RelayPolicy) {
        dataStore.edit { it[KEY_RELAY_POLICY] = policy.name }
    }

    suspend fun setRelayStorageCapMb(capMb: Int) {
        dataStore.edit { it[KEY_RELAY_CAP_MB] = capMb.coerceIn(50, 500) }
    }

    suspend fun setMaxActiveLinks(links: Int) {
        dataStore.edit { it[KEY_MAX_LINKS] = links.coerceIn(3, 5) }
    }

    suspend fun setResumeOnBoot(enabled: Boolean) {
        dataStore.edit { it[KEY_RESUME_ON_BOOT] = enabled }
    }

    suspend fun setSendReadReceipts(enabled: Boolean) {
        dataStore.edit { it[KEY_READ_RECEIPTS] = enabled }
    }

    suspend fun clearAll() {
        dataStore.edit { it.clear() }
    }

    companion object {
        private val KEY_ONBOARDING_DONE = booleanPreferencesKey("onboarding_completed")
        private val KEY_SAFETY_ACCEPTED = booleanPreferencesKey("safety_accepted")
        private val KEY_DISPLAY_NAME = stringPreferencesKey("display_name")
        private val KEY_ABOUT_TEXT = stringPreferencesKey("about_text")
        private val KEY_AVATAR_COLOR = intPreferencesKey("avatar_color_index")
        private val KEY_PHOTO_PATH = stringPreferencesKey("photo_path")
        private val KEY_FRIEND_CODE = stringPreferencesKey("friend_code")
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_TEXT_SIZE = stringPreferencesKey("chat_text_size")
        private val KEY_WALLPAPER = stringPreferencesKey("chat_wallpaper")
        private val KEY_REDUCE_MOTION = booleanPreferencesKey("reduce_motion")
        private val KEY_DEMO_MODE = booleanPreferencesKey("demo_mode_enabled")
        private val KEY_LIVE_MESH_ENABLED = booleanPreferencesKey("live_mesh_enabled")
        private val KEY_RELAY_POLICY = stringPreferencesKey("relay_policy")
        private val KEY_RELAY_CAP_MB = intPreferencesKey("relay_storage_cap_mb")
        private val KEY_MAX_LINKS = intPreferencesKey("max_active_links")
        private val KEY_RESUME_ON_BOOT = booleanPreferencesKey("resume_on_boot")
        private val KEY_READ_RECEIPTS = booleanPreferencesKey("send_read_receipts")
    }
}
