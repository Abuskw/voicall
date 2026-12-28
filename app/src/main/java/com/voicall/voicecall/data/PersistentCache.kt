package com.voicall.voicecall.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.first

private val Context.cacheDataStore by preferencesDataStore(name = "voicall_cache")

object PersistentCache {
    private val gson = Gson()
    private val matchedJson = stringPreferencesKey("matched_users")
    private val unmatchedJson = stringPreferencesKey("unmatched_contacts")
    private val callsJson = stringPreferencesKey("calls")
    private val profileJson = stringPreferencesKey("profile")
    private val blockedJson = stringPreferencesKey("blocked_users")
    private val matchedAt = longPreferencesKey("matched_at")
    private val callsAt = longPreferencesKey("calls_at")
    private val profileAt = longPreferencesKey("profile_at")
    private val blockedAt = longPreferencesKey("blocked_at")
    private val favoriteIdsKey = stringSetPreferencesKey("favorite_ids")
    private val recentIdsKey = stringPreferencesKey("recent_recipient_ids")
    private val viewedMissedIdsKey = stringSetPreferencesKey("viewed_missed_call_ids")

    suspend fun load(context: Context) {
        val preferences = context.cacheDataStore.data.first()
        preferences[matchedJson]?.takeIf { it.isNotBlank() }?.let {
            AppCache.matchedUsers = gson.fromJson(it, object : TypeToken<List<UserSummary>>() {}.type)
            AppCache.matchedLoaded = AppCache.matchedUsers.isNotEmpty()
        }
        preferences[unmatchedJson]?.takeIf { it.isNotBlank() }?.let {
            AppCache.unmatchedContacts = gson.fromJson(it, object : TypeToken<List<LocalContact>>() {}.type)
        }
        preferences[callsJson]?.takeIf { it.isNotBlank() }?.let {
            AppCache.calls = gson.fromJson(it, object : TypeToken<List<HistoryItem>>() {}.type)
            AppCache.callsLoaded = true
        }
        preferences[profileJson]?.takeIf { it.isNotBlank() }?.let {
            val profile = gson.fromJson(it, AppCacheProfilePayload::class.java)
            AppCache.profileName = profile.name
            AppCache.profilePhone = profile.phone
            AppCache.profilePhotoUrl = profile.photoUrl
            AppCache.profileLoaded = true
        }
        preferences[blockedJson]?.takeIf { it.isNotBlank() }?.let {
            AppCache.blockedUsers = gson.fromJson(it, object : TypeToken<List<BlockedUser>>() {}.type)
            AppCache.blockedLoaded = true
        }
        AppCache.matchedLoadedAt = preferences[matchedAt] ?: 0L
        AppCache.callsLoadedAt = preferences[callsAt] ?: 0L
        AppCache.profileLoadedAt = preferences[profileAt] ?: 0L
        AppCache.blockedLoadedAt = preferences[blockedAt] ?: 0L
        AppCache.favoriteIds = preferences[favoriteIdsKey] ?: emptySet()
        AppCache.viewedMissedCallIds = preferences[viewedMissedIdsKey] ?: emptySet()
        preferences[recentIdsKey]?.takeIf { it.isNotBlank() }?.let {
            AppCache.recentRecipientIds = gson.fromJson(
                it,
                object : TypeToken<List<String>>() {}.type,
            )
        }
    }

    suspend fun save(context: Context) {
        context.cacheDataStore.edit { preferences ->
            preferences[matchedJson] = gson.toJson(AppCache.matchedUsers)
            preferences[unmatchedJson] = gson.toJson(AppCache.unmatchedContacts)
            preferences[callsJson] = gson.toJson(AppCache.calls)
            preferences[profileJson] = gson.toJson(
                AppCacheProfilePayload(
                    AppCache.profileName,
                    AppCache.profilePhone,
                    AppCache.profilePhotoUrl,
                ),
            )
            preferences[blockedJson] = gson.toJson(AppCache.blockedUsers)
            preferences[matchedAt] = AppCache.matchedLoadedAt
            preferences[callsAt] = AppCache.callsLoadedAt
            preferences[profileAt] = AppCache.profileLoadedAt
            preferences[blockedAt] = AppCache.blockedLoadedAt
            preferences[favoriteIdsKey] = AppCache.favoriteIds
            preferences[viewedMissedIdsKey] = AppCache.viewedMissedCallIds
            preferences[recentIdsKey] = gson.toJson(AppCache.recentRecipientIds)
        }
    }

    suspend fun clear(context: Context) {
        context.cacheDataStore.edit { it.clear() }
    }

    private data class AppCacheProfilePayload(
        val name: String?,
        val phone: String?,
        val photoUrl: String?,
    )
}
