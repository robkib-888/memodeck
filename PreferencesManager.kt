package com.memodeck.flashcards.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.memodeck.flashcards.model.Mode
import com.memodeck.flashcards.model.Prefs
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "memodeck_settings")

class PreferencesManager(private val context: Context) {
    private object K {
        val THEME = stringPreferencesKey("theme")
        val SR = booleanPreferencesKey("sr_enabled")
        val MODE = stringPreferencesKey("default_mode")
        val NEW = intPreferencesKey("new_per_day")
        val REV = intPreferencesKey("review_per_day")
        val SCALE = floatPreferencesKey("text_scale")
        val ANIM = booleanPreferencesKey("animations")
        val REMIND = booleanPreferencesKey("reminder")
    }

    val flow: Flow<Prefs> = context.dataStore.data.map { p ->
        Prefs(
            theme = p[K.THEME] ?: "SYSTEM",
            srEnabled = p[K.SR] ?: true,
            defaultMode = p[K.MODE] ?: Mode.SR,
            newPerDay = p[K.NEW] ?: 20,
            reviewPerDay = p[K.REV] ?: 200,
            textScale = p[K.SCALE] ?: 1f,
            animations = p[K.ANIM] ?: true,
            reminder = p[K.REMIND] ?: false
        )
    }

    suspend fun setTheme(v: String) { context.dataStore.edit { it[K.THEME] = v } }
    suspend fun setSrEnabled(v: Boolean) { context.dataStore.edit { it[K.SR] = v } }
    suspend fun setDefaultMode(v: String) { context.dataStore.edit { it[K.MODE] = v } }
    suspend fun setNewPerDay(v: Int) { context.dataStore.edit { it[K.NEW] = v } }
    suspend fun setReviewPerDay(v: Int) { context.dataStore.edit { it[K.REV] = v } }
    suspend fun setTextScale(v: Float) { context.dataStore.edit { it[K.SCALE] = v } }
    suspend fun setAnimations(v: Boolean) { context.dataStore.edit { it[K.ANIM] = v } }
    suspend fun setReminder(v: Boolean) { context.dataStore.edit { it[K.REMIND] = v } }
}
