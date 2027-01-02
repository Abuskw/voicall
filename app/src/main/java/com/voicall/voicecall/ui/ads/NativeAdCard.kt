package com.voicall.voicecall.ui.ads

import android.content.Context
import android.util.Log
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdLoader
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.nativead.NativeAd
import com.google.android.gms.ads.nativead.NativeAdView

/**
 * Google's test native ad unit ID. Replace it with your AdMob native ad unit ID for release.
 */
private const val TEST_NATIVE_AD_UNIT_ID = "ca-app-pub-2504362695608539/8879123488"
private const val TAG = "NativeAdCard"

@Composable
fun NativeAdCard(modifier: Modifier = Modifier) {
    var nativeAd by remember { mutableStateOf<NativeAd?>(null) }

    DisposableEffect(nativeAd) {
        onDispose {
            nativeAd?.destroy()
        }
    }

    AndroidView(
        modifier = modifier.fillMaxWidth(),
        factory = { context ->
            // Load ad
            val adLoader = AdLoader.Builder(context, TEST_NATIVE_AD_UNIT_ID)
                .forNativeAd { ad ->
                    nativeAd = ad
                }
                .withAdListener(object : AdListener() {
                    override fun onAdFailedToLoad(error: LoadAdError) {
                        Log.w(TAG, "Native ad failed to load: ${error.message} (code ${error.code})")
                    }
                })
                .build()
            adLoader.loadAd(AdRequest.Builder().build())

            // Return a placeholder container
            FrameLayout(context)
        },
        update = { container ->
            val ad = nativeAd
            if (ad != null && container.childCount == 0) {
                val adView = createNativeAdView(container.context, ad)
                container.addView(
                    adView,
                    FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.WRAP_CONTENT,
                    ),
                )
            }
        },
    )
}

private fun createNativeAdView(context: Context, ad: NativeAd): NativeAdView {
    val adView = NativeAdView(context)
    val headline = TextView(context).apply {
        text = ad.headline.orEmpty()
        textSize = 16f
    }
    val body = TextView(context).apply {
        text = ad.body.orEmpty()
        visibility = if (ad.body.isNullOrBlank()) android.view.View.GONE else android.view.View.VISIBLE
    }
    val advertiser = TextView(context).apply {
        text = ad.advertiser.orEmpty()
        visibility = if (ad.advertiser.isNullOrBlank()) android.view.View.GONE else android.view.View.VISIBLE
        textSize = 12f
    }
    val content = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        val padding = (12 * context.resources.displayMetrics.density).toInt()
        setPadding(padding, padding, padding, padding)
        addView(TextView(context).apply {
            text = "Ad"
            textSize = 12f
        })
        addView(headline)
        addView(body)
        addView(advertiser)
    }

    adView.addView(
        content,
        FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
        ),
    )
    adView.headlineView = headline
    adView.bodyView = body
    adView.advertiserView = advertiser
    adView.setNativeAd(ad)
    return adView
}
