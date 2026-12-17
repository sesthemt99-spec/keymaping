package com.personal.padmapper.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseInfoTest {

    // 실제 GitHub Releases API(`/releases/latest`) 응답에서 쓰는 필드만 추린 샘플
    private val sampleJson = """
        {
          "tag_name": "v1.8.0",
          "name": "PadMapper v1.8.0",
          "body": "자동 업데이트 기능을 추가했어요.\n\nSHA-256: ${"a".repeat(64)}",
          "html_url": "https://github.com/sesthemt99-spec/keymaping/releases/tag/v1.8.0",
          "assets": [
            {
              "name": "padmapper-v1.8.0.apk",
              "browser_download_url": "https://github.com/sesthemt99-spec/keymaping/releases/download/v1.8.0/padmapper-v1.8.0.apk",
              "size": 2385716
            },
            {
              "name": "padmapper-v1.8.0.apk.sha256",
              "browser_download_url": "https://github.com/sesthemt99-spec/keymaping/releases/download/v1.8.0/padmapper-v1.8.0.apk.sha256",
              "size": 96
            }
          ]
        }
    """.trimIndent()

    @Test fun parsesBasicFields() {
        val r = ReleaseInfo.fromJson(sampleJson)
        assertEquals("v1.8.0", r.tagName)
        assertEquals("1.8.0", r.versionName)
        assertEquals("PadMapper v1.8.0", r.name)
        assertTrue(r.body.contains("자동 업데이트"))
        assertEquals(2, r.assets.size)
    }

    @Test fun findsApkAsset() {
        val r = ReleaseInfo.fromJson(sampleJson)
        val apk = r.apkAsset()
        assertNotNull(apk)
        assertEquals("padmapper-v1.8.0.apk", apk!!.name)
        assertEquals(2385716L, apk.size)
        assertTrue(apk.downloadUrl.startsWith("https://github.com/"))
    }

    @Test fun findsChecksumAssetForApk() {
        val r = ReleaseInfo.fromJson(sampleJson)
        val apk = r.apkAsset()!!
        val sum = r.checksumAssetFor(apk)
        assertNotNull(sum)
        assertEquals("padmapper-v1.8.0.apk.sha256", sum!!.name)
    }

    @Test fun missingChecksumAssetReturnsNull() {
        val json = """{"tag_name":"v1.0.0","name":"","body":"","html_url":"","assets":[
            {"name":"app.apk","browser_download_url":"https://x/app.apk","size":10}
        ]}"""
        val r = ReleaseInfo.fromJson(json)
        val apk = r.apkAsset()!!
        assertNull(r.checksumAssetFor(apk))
    }

    @Test fun handlesMissingFieldsGracefully() {
        val r = ReleaseInfo.fromJson("{}")
        assertEquals("", r.tagName)
        assertEquals("", r.versionName)
        assertTrue(r.assets.isEmpty())
        assertNull(r.apkAsset())
    }

    @Test fun versionNameStripsLowercaseAndUppercaseV() {
        assertEquals("2.0.0", ReleaseInfo.fromJson("""{"tag_name":"v2.0.0"}""").versionName)
        assertEquals("2.0.0", ReleaseInfo.fromJson("""{"tag_name":"V2.0.0"}""").versionName)
        assertEquals("2.0.0", ReleaseInfo.fromJson("""{"tag_name":"2.0.0"}""").versionName)
    }
}
