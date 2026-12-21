package com.example.ads

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.theme.BorderColor
import com.example.ui.theme.DarkSurface
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError

@Composable
fun BannerAdFooter(
    modifier: Modifier = Modifier,
    adUnitId: String = AdManager.BANNER_AD_UNIT_ID,
    showTopDivider: Boolean = true,
    backgroundColor: Color = DarkSurface
) {
    if (LocalInspectionMode.current) return

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var adLoaded by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(backgroundColor)
            .testTag("admob_banner_container"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (adLoaded && showTopDivider) {
            HorizontalDivider(color = BorderColor, thickness = 1.dp)
        }
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = if (adLoaded) 50.dp else 0.dp)
                .padding(vertical = if (adLoaded) 2.dp else 0.dp),
            contentAlignment = Alignment.Center
        ) {
            val widthDp = maxWidth.value.toInt()
            if (widthDp > 0) {
                val initialWidthDp = remember(context, adUnitId) { widthDp }
                val adView = remember(context, adUnitId) {
                    runCatching {
                        AdView(context).apply {
                            this.adUnitId = adUnitId
                            val adaptiveSize = if (initialWidthDp >= 320) {
                                runCatching {
                                    AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(
                                        context,
                                        initialWidthDp
                                    )
                                }.getOrDefault(AdSize.BANNER)
                            } else {
                                AdSize.BANNER
                            }
                            setAdSize(adaptiveSize)
                            adListener = object : AdListener() {
                                override fun onAdLoaded() {
                                    adLoaded = true
                                    Log.d("BannerAdFooter", "Banner ad loaded")
                                }

                                override fun onAdFailedToLoad(error: LoadAdError) {
                                    adLoaded = false
                                    Log.d("BannerAdFooter", "Banner failed to load: ${error.code} - ${error.message}")
                                }
                            }
                            loadAd(AdRequest.Builder().build())
                        }
                    }.onFailure { e ->
                        Log.w("BannerAdFooter", "Banner ad unavailable: ${e.message}")
                    }.getOrNull()
                }

                if (adView != null) {
                    DisposableEffect(lifecycleOwner, adView) {
                        val observer = LifecycleEventObserver { _, event ->
                            when (event) {
                                Lifecycle.Event.ON_RESUME -> runCatching { adView.resume() }
                                Lifecycle.Event.ON_PAUSE -> runCatching { adView.pause() }
                                else -> Unit
                            }
                        }
                        lifecycleOwner.lifecycle.addObserver(observer)
                        onDispose {
                            lifecycleOwner.lifecycle.removeObserver(observer)
                            runCatching { adView.destroy() }
                        }
                    }

                    AndroidView(
                        factory = { adView },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admob_banner_view")
                    )
                }
            }
        }
    }
}
