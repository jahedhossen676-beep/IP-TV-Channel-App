package com.example

import com.example.update.AppUpdateInfo
import com.example.update.AppUpdatePolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateSecurityTest {

    private val baseGitHubAssetUrl =
        "https://github.com/jahed/iptv-channel/releases/download/v1.2/app-debug.apk"

    @Test
    fun `allows long pre-signed GitHub Releases CDN redirect URLs over 800 chars`() {
        val longSignature = "a1b2c3d4".repeat(95) // 760 chars
        val preSignedUrl =
            "https://release-assets.githubusercontent.com/github-production-release-asset/123456/abcdef" +
                "?sp=r&sv=2018-11-09&sr=b&spr=https&se=2026-12-27T12%3A00%3A00Z" +
                "&rscd=attachment%3B+filename%3Dapp-debug.apk" +
                "&rsct=application%2Foctet-stream&skoid=12345&sktid=67890" +
                "&sig=$longSignature"
        assertTrue("Expected test URL length > 800, got ${preSignedUrl.length}", preSignedUrl.length > 800)

        val result = AppUpdatePolicy.resolveAndValidateRedirectUrl(baseGitHubAssetUrl, preSignedUrl)
        assertTrue(result is AppUpdatePolicy.RedirectResolution.Allowed)
        assertEquals(preSignedUrl, (result as AppUpdatePolicy.RedirectResolution.Allowed).url)
    }

    @Test
    fun `allows objects githubusercontent redirect URLs`() {
        val target =
            "https://objects.githubusercontent.com/github-production-release-asset-2e65be/99/app.apk?X-Amz-Algorithm=AWS4-HMAC-SHA256&X-Amz-Signature=" +
                "deadbeef".repeat(60)
        val result = AppUpdatePolicy.resolveAndValidateRedirectUrl(baseGitHubAssetUrl, target)
        assertTrue(result is AppUpdatePolicy.RedirectResolution.Allowed)
    }

    @Test
    fun `resolves relative redirect URL safely`() {
        val result = AppUpdatePolicy.resolveAndValidateRedirectUrl(
            baseGitHubAssetUrl,
            "/jahed/iptv-channel/releases/download/v1.2/app-v2.apk"
        )
        assertTrue(result is AppUpdatePolicy.RedirectResolution.Allowed)
        assertEquals(
            "https://github.com/jahed/iptv-channel/releases/download/v1.2/app-v2.apk",
            (result as AppUpdatePolicy.RedirectResolution.Allowed).url
        )
    }

    @Test
    fun `normalizes literal spaces in CDN redirect filename parameter`() {
        val rawLocation =
            "https://release-assets.githubusercontent.com/asset?rscd=attachment; filename=IP TV Channel.apk"
        val result = AppUpdatePolicy.resolveAndValidateRedirectUrl(baseGitHubAssetUrl, rawLocation)
        assertTrue(result is AppUpdatePolicy.RedirectResolution.Allowed)
        val allowed = (result as AppUpdatePolicy.RedirectResolution.Allowed).url
        assertFalse(allowed.contains(" "))
        assertTrue(allowed.contains("IP%20TV%20Channel.apk"))
    }

    @Test
    fun `blocks insecure HTTP downgrade redirect and marks as security error`() {
        val result = AppUpdatePolicy.resolveAndValidateRedirectUrl(
            baseGitHubAssetUrl,
            "http://release-assets.githubusercontent.com/app-debug.apk"
        )
        assertTrue(result is AppUpdatePolicy.RedirectResolution.Blocked)
        val reason = (result as AppUpdatePolicy.RedirectResolution.Blocked).reason
        assertTrue(AppUpdatePolicy.isSecurityVerificationError(reason))
    }

    @Test
    fun `blocks non-https schemes and control characters in redirect header`() {
        val ftpResult = AppUpdatePolicy.resolveAndValidateRedirectUrl(
            baseGitHubAssetUrl,
            "ftp://example.com/app.apk"
        )
        assertTrue(ftpResult is AppUpdatePolicy.RedirectResolution.Blocked)

        val crlfResult = AppUpdatePolicy.resolveAndValidateRedirectUrl(
            baseGitHubAssetUrl,
            "https://release-assets.githubusercontent.com/app.apk\r\nX-Injected: 1"
        )
        assertTrue(crlfResult is AppUpdatePolicy.RedirectResolution.Blocked)
    }

    @Test
    fun `blocks private loopback link-local and metadata hosts on redirect`() {
        val blockedHosts = listOf(
            "https://127.0.0.1/app.apk",
            "https://10.0.0.1/app.apk",
            "https://169.254.169.254/latest/meta-data/",
            "https://192.168.1.5/app.apk",
            "https://172.16.0.1/app.apk",
            "https://[::1]/app.apk",
            "https://localhost/app.apk",
            "https://metadata.google.internal/app.apk"
        )
        blockedHosts.forEach { badUrl ->
            val result = AppUpdatePolicy.resolveAndValidateRedirectUrl(baseGitHubAssetUrl, badUrl)
            assertTrue("Expected blocked redirect for $badUrl, got $result", result is AppUpdatePolicy.RedirectResolution.Blocked)
            assertFalse("Expected isSafeUpdateUrl=false for $badUrl", AppUpdatePolicy.isSafeUpdateUrl(badUrl))
        }
    }

    @Test
    fun `rejects embedded credentials in update and redirect URLs`() {
        val credUrl = "https://user:pass@github.com/jahed/iptv/releases/download/v1.2/app.apk"
        assertFalse(AppUpdatePolicy.isSafeUpdateUrl(credUrl))
        val redirectResult = AppUpdatePolicy.resolveAndValidateRedirectUrl(baseGitHubAssetUrl, credUrl)
        assertTrue(redirectResult is AppUpdatePolicy.RedirectResolution.Blocked)
    }

    @Test
    fun `rejects GitHub release HTML web pages during publish validation`() {
        val tagPage = AppUpdateInfo(
            latestVersionCode = 3,
            latestVersionName = "1.2",
            updateTitle = "New Update",
            releaseNotes = "Bug fixes",
            updateUrl = "https://github.com/jahed/iptv-channel/releases/tag/v1.2"
        )
        assertTrue(AppUpdatePolicy.isGitHubReleaseHtmlPageUrl(tagPage.updateUrl))
        val tagErr = AppUpdatePolicy.validateForPublish(tagPage)
        assertNotNull(tagErr)
        assertTrue(tagErr!!.contains("/releases/download/"))

        val latestPage = tagPage.copy(
            updateUrl = "https://github.com/jahed/iptv-channel/releases/latest"
        )
        assertTrue(AppUpdatePolicy.isGitHubReleaseHtmlPageUrl(latestPage.updateUrl))
        assertNotNull(AppUpdatePolicy.validateForPublish(latestPage))
    }

    @Test
    fun `accepts direct GitHub release APK URL during publish validation`() {
        val validRelease = AppUpdateInfo(
            latestVersionCode = 3,
            latestVersionName = "1.2",
            updateTitle = "New Update",
            releaseNotes = "Faster live TV & update fix",
            updateUrl = baseGitHubAssetUrl,
            sha256 = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"
        )
        assertFalse(AppUpdatePolicy.isGitHubReleaseHtmlPageUrl(validRelease.updateUrl))
        assertNull(AppUpdatePolicy.validateForPublish(validRelease))
    }

    @Test
    fun `verifySha256Digest validates case-insensitively and rejects mismatch or malformed hashes`() {
        val lower = "afc7d5744661c59b4a8d1a8d4750c9c307f2ec4053d4f5cc3f33acb6975ad1b5"
        val upper = lower.uppercase()
        val wrong = "bfc7d5744661c59b4a8d1a8d4750c9c307f2ec4053d4f5cc3f33acb6975ad1b5"

        assertTrue(AppUpdatePolicy.verifySha256Digest(lower, lower))
        assertTrue(AppUpdatePolicy.verifySha256Digest(upper, lower))
        assertFalse(AppUpdatePolicy.verifySha256Digest(wrong, lower))
        assertFalse(AppUpdatePolicy.verifySha256Digest("abc123", lower))
        assertFalse(AppUpdatePolicy.verifySha256Digest("", lower))
        assertFalse(AppUpdatePolicy.verifySha256Digest("z".repeat(64), lower))
    }

    @Test
    fun `shouldClearStaleSha256 clears old hash when version or url changes`() {
        val oldHash = "062c66fc8751659b5bda058df178bfc2d75f08cce584761869a3d9741bbc971d"
        val newHash = "1111111111111111111111111111111111111111111111111111111111111111"
        val prev = AppUpdateInfo(
            latestVersionCode = 2,
            latestVersionName = "1.1",
            updateUrl = "https://github.com/jahed/iptv-channel/releases/download/v1.1/app-debug.apk",
            sha256 = oldHash
        )

        // Same release keeps hash
        assertFalse(AppUpdatePolicy.shouldClearStaleSha256(prev, 2, "1.1", prev.updateUrl, oldHash))
        // Version code bump clears stale hash
        assertTrue(AppUpdatePolicy.shouldClearStaleSha256(prev, 3, "1.1", prev.updateUrl, oldHash))
        // Version name change clears stale hash
        assertTrue(AppUpdatePolicy.shouldClearStaleSha256(prev, 2, "1.2", prev.updateUrl, oldHash))
        // URL change clears stale hash (case-insensitive hash compare)
        assertTrue(AppUpdatePolicy.shouldClearStaleSha256(prev, 2, "1.1", baseGitHubAssetUrl, oldHash.uppercase()))
        // Newly typed hash is preserved
        assertFalse(AppUpdatePolicy.shouldClearStaleSha256(prev, 3, "1.2", baseGitHubAssetUrl, newHash))
        // Blank hash needs no clearing
        assertFalse(AppUpdatePolicy.shouldClearStaleSha256(prev, 3, "1.2", baseGitHubAssetUrl, ""))
    }

    @Test
    fun `resolveOneTapApkSha256 never reuses old hash on bumped version or changed url`() {
        val oldHash = "062c66fc8751659b5bda058df178bfc2d75f08cce584761869a3d9741bbc971d"
        val prev = AppUpdateInfo(
            latestVersionCode = 2,
            latestVersionName = "1.1",
            updateUrl = "https://github.com/jahed/iptv-channel/releases/download/v1.1/app-debug.apk",
            sha256 = oldHash
        )

        assertEquals("", AppUpdatePolicy.resolveOneTapApkSha256(prev, oldHash, 3, prev.updateUrl))
        assertEquals("", AppUpdatePolicy.resolveOneTapApkSha256(prev, oldHash, 2, baseGitHubAssetUrl))
        assertEquals("", AppUpdatePolicy.resolveOneTapApkSha256(null, oldHash, 3, baseGitHubAssetUrl))
        assertEquals(oldHash, AppUpdatePolicy.resolveOneTapApkSha256(prev, "", 2, prev.updateUrl))
    }
}
