package helium314.keyboard

import helium314.keyboard.latin.gesture.GlideCatalog
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class GlideCatalogTest {
    private fun record(code: Int, bridge: Int, sdk: Int): JSONObject {
        val file = JSONObject().put("size", 256).put("sha256", "0".repeat(64))
        return JSONObject().put("abi", "arm64-v8a").put("code", code).put("bridge", bridge)
            .put("version", "v$code").put("minSdk", sdk).put("modelVersion", 123)
            .put("library", file).put("models", JSONObject().put("en", file).put("fr", file))
    }
    @Test fun readsExactPack() {
        assertEquals(8, GlideCatalog.pinned(record(8, 1, 26).toString(), 37).code)
    }
    @Test fun treatsLegacyPacksAsBundlesAndAcceptsStandaloneApks() {
        val pin = record(8, 1, 26)
        assertEquals("XAPK", GlideCatalog.pinned(pin.toString(), 37).packageFormat)
        pin.put("packageFormat", "APK")
        assertEquals("APK", GlideCatalog.pinned(pin.toString(), 37).packageFormat)
        pin.put("packageFormat", "invalid")
        assertThrows(IllegalArgumentException::class.java) { GlideCatalog.pinned(pin.toString(), 37) }
    }
    @Test fun rejectsIncompatibleBridgeAndSdk() {
        for (invalid in listOf(record(10, 2, 26), record(9, 1, 38))) {
            assertThrows(IllegalArgumentException::class.java) { GlideCatalog.pinned(invalid.toString(), 37) }
        }
    }
}
