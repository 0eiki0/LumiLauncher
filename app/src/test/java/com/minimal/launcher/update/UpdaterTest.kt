package com.minimal.launcher.update

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class UpdaterTest {
    @Test
    fun comparesVersions() {
        assertTrue(Updater.isNewer("1.0.1", "1.0"))
        assertTrue(Updater.isNewer("v1.10.0", "1.9.9"))
        assertTrue(Updater.isNewer("2.0", "1.99.99"))
        assertFalse(Updater.isNewer("1.0.0", "1.0"))
        assertFalse(Updater.isNewer("1.2.0-beta", "1.2.0"))
        assertFalse(Updater.isNewer("0.9", "1.0"))
    }

    @Test
    fun parsesGitHubRelease() {
        val json = JSONObject(
            """
            {"tag_name":"v1.2.0","draft":false,"prerelease":false,"body":"Neu: Ordner",
             "assets":[{"name":"notes.txt","browser_download_url":"https://x/notes.txt","size":1},
                       {"name":"LumiLauncher-v1.2.0.apk","browser_download_url":"https://x/a.apk","size":2700000}]}
            """.trimIndent(),
        )
        val r = Updater.parseRelease(json)!!
        assertEquals("1.2.0", r.version)
        assertEquals("https://x/a.apk", r.apkUrl)
        assertEquals("Neu: Ordner", r.notes)
        assertNull(Updater.parseRelease(JSONObject("""{"tag_name":"v2","assets":[]}""")))
        assertNull(Updater.parseRelease(JSONObject("""{"tag_name":"v2","prerelease":true,"assets":[{"name":"a.apk","browser_download_url":"u"}]}""")))
    }
}
