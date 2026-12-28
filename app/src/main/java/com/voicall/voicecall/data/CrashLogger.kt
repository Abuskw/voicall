package com.voicall.voicecall.data

import android.util.Log
import com.google.firebase.crashlytics.ktx.crashlytics
import com.google.firebase.ktx.Firebase

object CrashLogger {
    private const val TAG = "CRASHLOG"

    /** Breadcrumb — appears in the timeline when a crash or non-fatal occurs. */
    fun log(message: String) {
        Log.d(TAG, message)
        try {
            Firebase.crashlytics.log(message)
        } catch (_: Exception) { }
    }

    /** Persistent key — stays on the crash report. */
    fun key(name: String, value: String) {
        try {
            Firebase.crashlytics.setCustomKey(name, value)
        } catch (_: Exception) { }
    }

    fun key(name: String, value: Boolean) {
        try {
            Firebase.crashlytics.setCustomKey(name, value)
        } catch (_: Exception) { }
    }

    fun key(name: String, value: Int) {
        try {
            Firebase.crashlytics.setCustomKey(name, value)
        } catch (_: Exception) { }
    }

    /** Non-fatal exception — appears in Crashlytics dashboard without crashing the app. */
    fun nonFatal(e: Throwable, context: String = "") {
        val msg = if (context.isNotBlank()) "[$context] ${e.message}" else e.message ?: "unknown"
        Log.e(TAG, msg, e)
        try {
            Firebase.crashlytics.recordException(e)
        } catch (_: Exception) { }
    }

    /** For multi-screen correlation — track which screen the user is on. */
    fun screen(name: String) {
        key("screen", name)
        log("Screen: $name")
    }
}