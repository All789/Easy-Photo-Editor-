package com.example.ads

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

object AdManager {
    private const val TAG = "AdManager"

    const val APP_ID = "ca-app-pub-6058390172308737~1330891284"
    const val BANNER_AD_UNIT_ID = "ca-app-pub-6058390172308737/9779307071"
    const val INTERSTITIAL_AD_UNIT_ID = "ca-app-pub-6058390172308737/6074584524"

    private const val INTERSTITIAL_COOLDOWN_MS = 45_000L

    private val initStarted = AtomicBoolean(false)
    @Volatile
    private var isInitialized = false
    @Volatile
    private var interstitialAd: InterstitialAd? = null
    @Volatile
    private var isLoadingInterstitial = false
    @Volatile
    private var lastInterstitialShownAtMs = 0L

    private val bgScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())

    fun initializeAsync(context: Context) {
        val appContext = context.applicationContext ?: context
        if (!initStarted.compareAndSet(false, true)) return

        bgScope.launch {
            runCatching {
                MobileAds.initialize(appContext) {
                    isInitialized = true
                    mainHandler.post {
                        preloadInterstitial(appContext)
                    }
                }
            }.onFailure { e ->
                Log.w(TAG, "AdMob initialization unavailable on this device: ${e.message}")
                initStarted.set(false)
            }
        }
    }

    fun preloadInterstitial(context: Context) {
        val appContext = context.applicationContext ?: context
        if (!isInitialized || isLoadingInterstitial || interstitialAd != null) return

        mainHandler.post {
            if (isLoadingInterstitial || interstitialAd != null) return@post
            isLoadingInterstitial = true
            runCatching {
                val request = AdRequest.Builder().build()
                InterstitialAd.load(
                    appContext,
                    INTERSTITIAL_AD_UNIT_ID,
                    request,
                    object : InterstitialAdLoadCallback() {
                        override fun onAdLoaded(ad: InterstitialAd) {
                            interstitialAd = ad
                            isLoadingInterstitial = false
                            Log.d(TAG, "Interstitial ad loaded")
                        }

                        override fun onAdFailedToLoad(error: LoadAdError) {
                            interstitialAd = null
                            isLoadingInterstitial = false
                            Log.d(TAG, "Interstitial failed to load: ${error.code} - ${error.message}")
                        }
                    }
                )
            }.onFailure { e ->
                isLoadingInterstitial = false
                interstitialAd = null
                Log.w(TAG, "Interstitial load error: ${e.message}")
            }
        }
    }

    fun showInterstitialIfReady(
        context: Context,
        ignoreCooldown: Boolean = false,
        onFinished: () -> Unit = {}
    ) {
        val activity = findActivity(context)
        val ad = interstitialAd
        val now = System.currentTimeMillis()
        val cooldownPassed = ignoreCooldown ||
            lastInterstitialShownAtMs == 0L ||
            (now - lastInterstitialShownAtMs) >= INTERSTITIAL_COOLDOWN_MS

        if (activity == null || activity.isFinishing || activity.isDestroyed || ad == null || !cooldownPassed) {
            if (ad == null) {
                preloadInterstitial(context)
            }
            onFinished()
            return
        }

        interstitialAd = null
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() {
                lastInterstitialShownAtMs = System.currentTimeMillis()
            }

            override fun onAdDismissedFullScreenContent() {
                preloadInterstitial(activity.applicationContext)
                onFinished()
            }

            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                Log.d(TAG, "Interstitial failed to show: ${error.code} - ${error.message}")
                preloadInterstitial(activity.applicationContext)
                onFinished()
            }
        }

        runCatching {
            ad.show(activity)
        }.onFailure { e ->
            Log.w(TAG, "Could not show interstitial ad: ${e.message}")
            preloadInterstitial(activity.applicationContext)
            onFinished()
        }
    }

    internal fun canRespectCooldown(
        lastShownMs: Long,
        nowMs: Long,
        cooldownMs: Long = INTERSTITIAL_COOLDOWN_MS
    ): Boolean {
        if (lastShownMs <= 0L) return true
        return (nowMs - lastShownMs) >= cooldownMs
    }

    private fun findActivity(context: Context): Activity? {
        var current: Context? = context
        while (current is ContextWrapper) {
            if (current is Activity) return current
            current = current.baseContext
        }
        return null
    }
}
