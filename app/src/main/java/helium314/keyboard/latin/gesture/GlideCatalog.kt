package helium314.keyboard.latin.gesture

import org.json.JSONObject

internal data class GlideFile(val size: Long, val sha256: String, val url: String? = null)
internal data class GlideRelease(
    val version: String, val code: Int, val modelVersion: Long,
    val library: GlideFile, val models: Map<String, GlideFile>, val packageFormat: String
)

internal object GlideCatalog {
    private fun file(data: JSONObject): GlideFile {
        val size = data.getLong("size")
        val hash = data.getString("sha256")
        require(size in 1..96_000_000L && hash.matches(Regex("[0-9a-f]{64}")))
        return GlideFile(size, hash, data.optString("url").takeIf { it.isNotEmpty() })
    }

    fun pinned(json: String, sdk: Int): GlideRelease {
        val record = JSONObject(json)
        require(record.getInt("bridge") == 1 && record.getString("abi") == "arm64-v8a")
        require(record.getInt("minSdk") <= sdk)
        val models = record.getJSONObject("models")
        val format = record.optString("packageFormat", "XAPK")
        require(format == "APK" || format == "XAPK")
        return GlideRelease(record.getString("version"), record.getInt("code"), record.getLong("modelVersion"),
            file(record.getJSONObject("library")), listOf("en", "fr").associateWith { file(models.getJSONObject(it)) }, format)
    }
}
