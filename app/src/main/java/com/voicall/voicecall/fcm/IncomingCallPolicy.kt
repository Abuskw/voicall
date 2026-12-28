package com.voicall.voicecall.fcm

internal fun isLiveIncomingCall(
    state: String?,
    calleeId: String?,
    signedInUserId: String?,
    expiresAt: Long,
    now: Long,
): Boolean =
    state == "ringing" &&
        !signedInUserId.isNullOrBlank() &&
        calleeId == signedInUserId &&
        expiresAt > now
