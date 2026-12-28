package com.voicall.voicecall.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "voicall_prefs")
private val TOKEN = stringPreferencesKey("jwt")
private val USER_ID = stringPreferencesKey("userId")
private val FCM_TOKEN = stringPreferencesKey("fcmToken")

class TokenStore(private val context: Context) {
    suspend fun save(token: String) {
        context.dataStore.edit { it[TOKEN] = token }
    }

    suspend fun read(): String? =
        context.dataStore.data.map { it[TOKEN] }.first()

    suspend fun saveUserId(id: String) {
        context.dataStore.edit { it[USER_ID] = id }
    }

    suspend fun readUserId(): String? =
        context.dataStore.data.map { it[USER_ID] }.first()

    suspend fun saveFcmToken(token: String) {
        context.dataStore.edit { it[FCM_TOKEN] = token }
    }

    suspend fun readFcmToken(): String? =
        context.dataStore.data.map { it[FCM_TOKEN] }.first()

    suspend fun clear() {
        context.dataStore.edit { it.clear() }
    }
}