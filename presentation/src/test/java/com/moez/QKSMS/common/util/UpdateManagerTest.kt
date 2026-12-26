package com.moez.QKSMS.common.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UpdateManagerTest {

    private val splitApks = listOf(
        "https://github.com/entr0pia/rlsms/releases/download/v3.12.0/RLSMS-v3.12.0-noAnalytics-armeabi-v7a-release-signed.apk",
        "https://github.com/entr0pia/rlsms/releases/download/v3.12.0/RLSMS-v3.12.0-noAnalytics-arm64-v8a-release-signed.apk",
        "https://github.com/entr0pia/rlsms/releases/download/v3.12.0/RLSMS-v3.12.0-noAnalytics-universal-release-signed.apk"
    )

    @Test
    fun `selects arm64-v8a apk when primary abi is arm64-v8a`() {
        val result = UpdateManager.selectBestApkUrl(splitApks, arrayOf("arm64-v8a", "armeabi-v7a", "armeabi"))
        assertEquals(splitApks[1], result)
    }

    @Test
    fun `selects armeabi-v7a apk when primary abi is armeabi-v7a`() {
        val result = UpdateManager.selectBestApkUrl(splitApks, arrayOf("armeabi-v7a", "armeabi"))
        assertEquals(splitApks[0], result)
    }

    @Test
    fun `selects universal apk on x86_64 emulator even with arm translation fallback`() {
        val result = UpdateManager.selectBestApkUrl(splitApks, arrayOf("x86_64", "arm64-v8a", "x86", "armeabi-v7a"))
        assertEquals(splitApks[2], result)
    }

    @Test
    fun `selects secondary abi when universal is absent and primary is missing`() {
        val apksWithoutUniversal = splitApks.take(2)
        val result = UpdateManager.selectBestApkUrl(apksWithoutUniversal, arrayOf("x86_64", "arm64-v8a"))
        assertEquals(splitApks[1], result)
    }

    @Test
    fun `returns single apk directly when only one asset exists`() {
        val single = listOf("https://github.com/entr0pia/rlsms/releases/download/v3.11.5/RLSMS-v3.11.5-noAnalytics-release-signed.apk")
        assertEquals(single[0], UpdateManager.selectBestApkUrl(single, arrayOf("arm64-v8a")))
    }

    @Test
    fun `returns null when apk list is empty`() {
        assertNull(UpdateManager.selectBestApkUrl(emptyList(), arrayOf("arm64-v8a")))
    }
}
