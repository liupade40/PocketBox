package com.example.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.ThemeMode
import com.example.data.model.ToolSortOption
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.appPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "pocketbox_prefs"
)

data class AppPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val sortOption: ToolSortOption = ToolSortOption.RECENT,
    val defaultImmersive: Boolean = true
)

class AppPreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val SORT_OPTION = stringPreferencesKey("sort_option")
        val DEFAULT_IMMERSIVE = booleanPreferencesKey("default_immersive")
        val BUILT_IN_SEEDED = booleanPreferencesKey("built_in_seeded")
    }

    val preferencesFlow: Flow<AppPreferences> = context.appPrefsDataStore.data.map { prefs ->
        val theme = prefs[Keys.THEME_MODE]?.let {
            runCatching { ThemeMode.valueOf(it) }.getOrDefault(ThemeMode.SYSTEM)
        } ?: ThemeMode.SYSTEM
        val sort = prefs[Keys.SORT_OPTION]?.let {
            runCatching { ToolSortOption.valueOf(it) }.getOrDefault(ToolSortOption.RECENT)
        } ?: ToolSortOption.RECENT
        val immersive = prefs[Keys.DEFAULT_IMMERSIVE] ?: true
        AppPreferences(
            themeMode = theme,
            sortOption = sort,
            defaultImmersive = immersive
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.appPrefsDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setSortOption(option: ToolSortOption) {
        context.appPrefsDataStore.edit { it[Keys.SORT_OPTION] = option.name }
    }

    suspend fun setDefaultImmersive(immersive: Boolean) {
        context.appPrefsDataStore.edit { it[Keys.DEFAULT_IMMERSIVE] = immersive }
    }

    suspend fun isBuiltInSeeded(): Boolean {
        return context.appPrefsDataStore.data.map { it[Keys.BUILT_IN_SEEDED] ?: false }.first()
    }

    suspend fun markBuiltInSeeded() {
        context.appPrefsDataStore.edit { it[Keys.BUILT_IN_SEEDED] = true }
    }
}
