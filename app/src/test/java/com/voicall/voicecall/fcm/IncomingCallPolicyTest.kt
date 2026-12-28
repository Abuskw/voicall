package com.voicall.voicecall.fcm

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IncomingCallPolicyTest {
    @Test
    fun acceptsOnlyUnexpiredRingingCallsForTheSignedInUser() {
        assertTrue(isLiveIncomingCall("ringing", "user-1", "user-1", 2_000, 1_000))
        assertFalse(isLiveIncomingCall("ended", "user-1", "user-1", 2_000, 1_000))
        assertFalse(isLiveIncomingCall("ringing", "user-2", "user-1", 2_000, 1_000))
        assertFalse(isLiveIncomingCall("ringing", "user-1", "user-1", 1_000, 1_000))
    }
}
