package com.example.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import com.example.data.remote.BackendApiService
import com.example.i18n.AppLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "basar_malik_prefs")

class SessionPreferences(private val context: Context) {
    companion object {
        private val KEY_LOGGED_IN_USER_ID = longPreferencesKey("logged_in_user_id")
        private val KEY_LANGUAGE = stringPreferencesKey("app_language")
        private val KEY_BACKEND_URL = stringPreferencesKey("backend_url")
        private val KEY_ACCESS_TOKEN = stringPreferencesKey("access_token")
        private val KEY_LAST_INVOICE_MONTH = stringPreferencesKey("last_invoice_month")
        private val KEY_LAST_REMINDER_DATE = stringPreferencesKey("last_reminder_date")
    }

    val loggedInUserId: Flow<Long?> = context.dataStore.data.map { prefs ->
        val id = prefs[KEY_LOGGED_IN_USER_ID]
        if (id != null && id > 0L) id else null
    }

    val language: Flow<AppLanguage> = context.dataStore.data.map { prefs ->
        when (prefs[KEY_LANGUAGE]) {
            AppLanguage.BENGALI.name -> AppLanguage.BENGALI
            else -> AppLanguage.ENGLISH
        }
    }

    private val defaultBackendUrl: String = BackendApiService.normalizeUrl(BuildConfig.DEFAULT_BACKEND_URL)

    val backendUrl: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[KEY_BACKEND_URL]?.trim() ?: defaultBackendUrl
    }

    val accessToken: Flow<String?> = context.dataStore.data.map { prefs ->
        prefs[KEY_ACCESS_TOKEN]?.takeIf { it.isNotBlank() }
    }

    val lastInvoiceMonth: Flow<String?> = context.dataStore.data.map { prefs ->
        prefs[KEY_LAST_INVOICE_MONTH]
    }

    val lastReminderDate: Flow<String?> = context.dataStore.data.map { prefs ->
        prefs[KEY_LAST_REMINDER_DATE]
    }

    suspend fun setLoggedInUserId(userId: Long?) {
        context.dataStore.edit { prefs ->
            if (userId == null) {
                prefs.remove(KEY_LOGGED_IN_USER_ID)
                prefs.remove(KEY_ACCESS_TOKEN)
            } else {
                prefs[KEY_LOGGED_IN_USER_ID] = userId
            }
        }
    }

    suspend fun setSession(userId: Long, accessToken: String?) {
        context.dataStore.edit { prefs ->
            prefs[KEY_LOGGED_IN_USER_ID] = userId
            if (!accessToken.isNullOrBlank()) {
                prefs[KEY_ACCESS_TOKEN] = accessToken
            } else {
                prefs.remove(KEY_ACCESS_TOKEN)
            }
        }
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.dataStore.edit { prefs ->
            prefs[KEY_LANGUAGE] = language.name
        }
    }

    suspend fun setBackendUrl(url: String) {
        context.dataStore.edit { prefs ->
            prefs[KEY_BACKEND_URL] = url.trim()
        }
    }

    suspend fun setLastInvoiceMonth(month: String) {
        context.dataStore.edit { prefs ->
            prefs[KEY_LAST_INVOICE_MONTH] = month
        }
    }

    suspend fun setLastReminderDate(dateIso: String) {
        context.dataStore.edit { prefs ->
            prefs[KEY_LAST_REMINDER_DATE] = dateIso
        }
    }
}
