package com.voicall.voicecall.data

import android.content.Context
import android.os.Bundle
import com.google.firebase.analytics.FirebaseAnalytics

object AppAnalytics {
    const val OTP_REQUESTED = "otp_requested"
    const val OTP_RESENT = "otp_resent"
    const val CALL_STARTED = "call_started"
    const val CALL_ACCEPTED = "call_accepted"
    const val CALL_DECLINED = "call_declined"
    const val CALL_ENDED = "call_ended"
    const val CALL_CANCELLED = "call_cancelled"

    private lateinit var analytics: FirebaseAnalytics

    fun initialize(context: Context) {
        analytics = FirebaseAnalytics.getInstance(context.applicationContext)
    }

    fun logEvent(eventName: String) {
        analytics.logEvent(eventName, Bundle())
    }

    fun logPhoneLogin() {
        analytics.logEvent(
            FirebaseAnalytics.Event.LOGIN,
            Bundle().apply {
                putString(FirebaseAnalytics.Param.METHOD, "phone")
            },
        )
    }
}
