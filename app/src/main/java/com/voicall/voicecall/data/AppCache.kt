package com.voicall.voicecall.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

object AppCache {
    private const val CACHE_TTL_MS = 5 * 60 * 1000L

    var matchedUsers by mutableStateOf<List<UserSummary>>(emptyList())
    var matchedLoaded by mutableStateOf(false)
    var matchedLoadedAt = 0L

    var unmatchedContacts by mutableStateOf<List<LocalContact>>(emptyList())

    var calls by mutableStateOf<List<HistoryItem>>(emptyList())
    var callsLoaded by mutableStateOf(false)
    var callsLoadedAt = 0L

    var profileName by mutableStateOf<String?>(null)
    var profilePhone by mutableStateOf<String?>(null)
    var profilePhotoUrl by mutableStateOf<String?>(null)
    var profileLoaded by mutableStateOf(false)
    var profileLoadedAt = 0L

    var blockedUsers by mutableStateOf<List<BlockedUser>>(emptyList())
    var blockedLoaded by mutableStateOf(false)
    var blockedLoadedAt = 0L

    var favoriteIds by mutableStateOf<Set<String>>(emptySet())
    var recentRecipientIds by mutableStateOf<List<String>>(emptyList())
    var viewedMissedCallIds by mutableStateOf<Set<String>>(emptySet())

    fun markMatchedLoaded() {
        matchedLoaded = true
        matchedLoadedAt = System.currentTimeMillis()
    }

    fun matchedIsFresh(): Boolean =
        matchedLoaded && System.currentTimeMillis() - matchedLoadedAt < CACHE_TTL_MS

    fun markCallsLoaded() {
        callsLoaded = true
        callsLoadedAt = System.currentTimeMillis()
    }

    fun callsIsFresh(): Boolean =
        callsLoaded && System.currentTimeMillis() - callsLoadedAt < CACHE_TTL_MS

    fun markProfileLoaded() {
        profileLoaded = true
        profileLoadedAt = System.currentTimeMillis()
    }

    fun profileIsFresh(): Boolean =
        profileLoaded && System.currentTimeMillis() - profileLoadedAt < CACHE_TTL_MS

    fun markBlockedLoaded() {
        blockedLoaded = true
        blockedLoadedAt = System.currentTimeMillis()
    }

    fun blockedIsFresh(): Boolean =
        blockedLoaded && System.currentTimeMillis() - blockedLoadedAt < CACHE_TTL_MS

    fun invalidateCalls() {
        callsLoaded = false
        callsLoadedAt = 0L
    }

    fun invalidatePeople() {
        matchedLoaded = false
        matchedLoadedAt = 0L
    }

    fun invalidateProfile() {
        profileLoaded = false
        profileLoadedAt = 0L
    }

    fun invalidateBlocked() {
        blockedLoaded = false
        blockedLoadedAt = 0L
    }

    fun clear() {
        matchedUsers = emptyList(); matchedLoaded = false
        matchedLoadedAt = 0L
        unmatchedContacts = emptyList()
        calls = emptyList(); callsLoaded = false
        callsLoadedAt = 0L
        profileName = null; profilePhone = null; profilePhotoUrl = null; profileLoaded = false
        profileLoadedAt = 0L
        blockedUsers = emptyList(); blockedLoaded = false
        blockedLoadedAt = 0L
        favoriteIds = emptySet()
        recentRecipientIds = emptyList()
        viewedMissedCallIds = emptySet()
    }
}