package com.example

import android.app.Application
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import com.example.ads.AdManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class AdManagerConfigTest {

    @Test
    fun adMobUnitIdsMatchConfiguredIds() {
        assertEquals("ca-app-pub-6058390172308737~1330891284", AdManager.APP_ID)
        assertEquals("ca-app-pub-6058390172308737/9779307071", AdManager.BANNER_AD_UNIT_ID)
        assertEquals("ca-app-pub-6058390172308737/6074584524", AdManager.INTERSTITIAL_AD_UNIT_ID)
    }

    @Test
    fun manifestDeclaresAdMobAppIdAndAdIdPermission() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val appInfo = app.packageManager.getApplicationInfo(
            app.packageName,
            PackageManager.GET_META_DATA
        )
        val appId = appInfo.metaData?.getString("com.google.android.gms.ads.APPLICATION_ID")
        assertEquals("ca-app-pub-6058390172308737~1330891284", appId)

        val pkgInfo = app.packageManager.getPackageInfo(
            app.packageName,
            PackageManager.GET_PERMISSIONS
        )
        val perms = pkgInfo.requestedPermissions?.toSet() ?: emptySet()
        assertTrue(perms.contains("com.google.android.gms.permission.AD_ID"))
        assertTrue(perms.contains("android.permission.INTERNET"))
    }

    @Test
    fun interstitialCooldownPreventsBackToBackAds() {
        assertTrue(AdManager.canRespectCooldown(lastShownMs = 0L, nowMs = 1_000L))
        assertFalse(AdManager.canRespectCooldown(lastShownMs = 10_000L, nowMs = 30_000L, cooldownMs = 45_000L))
        assertTrue(AdManager.canRespectCooldown(lastShownMs = 10_000L, nowMs = 55_000L, cooldownMs = 45_000L))
    }
}
