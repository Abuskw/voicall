package com.voicall.voicecall

import android.app.Application
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.RequestConfiguration
import com.voicall.voicecall.data.AppAnalytics
import java.util.concurrent.atomic.AtomicBoolean

class VoicallApp : Application() {

    override fun onCreate() {
        super.onCreate()
        AppAnalytics.initialize(this)

        // Initialize AdMob once per process
        val initialized = AtomicBoolean(false)
        if (initialized.compareAndSet(false, true)) {
            MobileAds.initialize(this) { }
        }

        // Mark test device — use BuildConfig.DEBUG to identify dev builds
        if (BuildConfig.DEBUG) {
            val config = RequestConfiguration.Builder()
                .setTestDeviceIds(listOf("YOUR_TEST_DEVICE_ID_HERE")) // optional, for consistent test ads
                .build()
            MobileAds.setRequestConfiguration(config)
        }
    }
}