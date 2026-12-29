package helium314.keyboard.latin.gesture

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import helium314.keyboard.latin.BuildConfig
import helium314.keyboard.latin.R
import org.tukaani.xz.XZInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.Files
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.zip.ZipFile

internal data class InstalledGlide(val root: File, val version: String, val code: Int, val modelVersion: Long)

internal object GlidePack {
    const val library = "libintegrated_shared_object.so"
    @Volatile private var contract: GlideRelease? = null
    private fun pinned(ctx: Context): GlideRelease = contract ?: synchronized(this) {
        contract ?: ctx.assets.open("google-glide.json").bufferedReader().use {
            GlideCatalog.pinned(it.readText(), Build.VERSION.SDK_INT)
        }.also { contract = it }
    }
    private const val apkName = "com.google.android.inputmethod.latin"
    private const val nativeMember = "lib/arm64-v8a/$library"
    private val downloadHosts = setOf("d.apkpure.net", "data.winudf.com",
        "download.apkpure.net", "www.gstatic.com")
    val supportedDevice get() = Build.VERSION.SDK_INT >= 26 && Process.is64Bit() &&
        Build.SUPPORTED_64_BIT_ABIS.firstOrNull() == "arm64-v8a" && BuildConfig.BUILD_TYPE != "nouserlib"

    fun current(ctx: Context): InstalledGlide? {
        if (!supportedDevice) return null
        val release = pinned(ctx)
        val root = File(ctx.noBackupFilesDir, "glide-${release.code}")
        val prefs = ctx.getSharedPreferences("google-glide", Context.MODE_PRIVATE)
        if (!root.isDirectory || prefs.getInt("code", -1) != release.code ||
            prefs.getLong("model", -1) != release.modelVersion) return null
        return InstalledGlide(root, release.version, release.code, release.modelVersion)
    }

    fun needsDownloadAfterUpgrade(ctx: Context): Boolean =
        supportedDevice && (ctx.getSharedPreferences("google-glide", Context.MODE_PRIVATE).contains("code") ||
            File(ctx.noBackupFilesDir, "glide-18.4.1").isDirectory) && current(ctx) == null

    fun installed(ctx: Context) = current(ctx) != null

    private fun copy(input: InputStream, output: OutputStream, limit: Long): Long {
        val buffer = ByteArray(64 * 1024)
        var size = 0L
        while (true) {
            val count = input.read(buffer)
            if (count < 0) return size
            size += count
            if (size > limit) throw IOException("Download exceeds size limit")
            output.write(buffer, 0, count)
        }
    }

    private fun <T> fetch(address: String, consume: (InputStream) -> T): T {
        var url = URL(address)
        repeat(6) {
            require(url.protocol == "https" && url.host in downloadHosts && url.userInfo == null)
            val conn = url.openConnection() as HttpURLConnection
            try {
                conn.connectTimeout = 15_000
                conn.readTimeout = 45_000
                conn.instanceFollowRedirects = false
                conn.setRequestProperty("User-Agent", "Keyboard-Glide/1 Android")
                when (val status = conn.responseCode) {
                    200 -> return conn.inputStream.buffered().use(consume)
                    301, 302, 303, 307, 308 -> url = URL(url, conn.getHeaderField("Location") ?: error("Missing redirect"))
                    else -> throw IOException("HTTP $status from ${url.host}")
                }
            } finally { conn.disconnect() }
        }
        throw IOException("Too many redirects")
    }

    private fun store(input: InputStream, target: File, spec: GlideFile) {
        val digest = MessageDigest.getInstance("SHA-256")
        val size = target.outputStream().use { out ->
            check(target.setReadOnly())
            copy(DigestInputStream(input, digest), out, spec.size)
        }
        val hash = digest.digest().joinToString("") { "%02x".format(it) }
        require(size == spec.size && hash == spec.sha256) { "Incorrect ${target.name} digest" }
    }

    private fun installedLibrary(ctx: Context, target: File, spec: GlideFile): Boolean {
        val info = try { ctx.packageManager.getApplicationInfo(apkName, 0) }
            catch (_: PackageManager.NameNotFoundException) { return false }
        for (path in listOf(info.sourceDir) + info.splitSourceDirs.orEmpty()) {
            try {
                ZipFile(path).use { apk ->
                    val entry = apk.getEntry(nativeMember) ?: return@use
                    if (entry.size == spec.size) {
                        apk.getInputStream(entry).use { store(it, target, spec) }
                        return true
                    }
                }
            } catch (_: IOException) { target.delete() }
              catch (_: IllegalArgumentException) { target.delete() }
        }
        return false
    }

    private fun downloadLibrary(ctx: Context, stage: File, release: GlideRelease) {
        val target = File(stage, library)
        if (installedLibrary(ctx, target, release.library)) return
        val base = File(stage, "base.apk")
        val bundled = release.packageFormat == "XAPK"
        val download = if (bundled) File(stage, "gboard.xapk") else base
        fetch("https://d.apkpure.net/b/${release.packageFormat}/$apkName?versionCode=${release.code}") { source ->
            download.outputStream().use { copy(source, it, if (bundled) 180_000_000L else 150_000_000L) }
        }
        if (bundled) {
            ZipFile(download).use { zip ->
                val entry = zip.getEntry("$apkName.apk") ?: error("Missing Gboard base APK")
                zip.getInputStream(entry).use { src -> base.outputStream().use { copy(src, it, 150_000_000L) } }
            }
            check(download.delete())
        }
        ZipFile(base).use { apk ->
            apk.getInputStream(requireNotNull(apk.getEntry(nativeMember))).use { store(it, target, release.library) }
        }
        check(base.delete())
    }

    @Synchronized
    fun update(ctx: Context, progress: (Int) -> Unit): Boolean {
        check(supportedDevice)
        progress(R.string.google_glide_checking)
        val release = pinned(ctx)
        if (current(ctx) != null) return false
        val stage = Files.createTempDirectory(ctx.noBackupFilesDir.toPath(), "glide-update-").toFile()
        try {
            progress(R.string.google_glide_downloading)
            downloadLibrary(ctx, stage, release)
            for ((language, model) in release.models) {
                progress(if (language == "en") R.string.google_glide_english else R.string.google_glide_french)
                fetch(requireNotNull(model.url)) { source ->
                    XZInputStream(source, 80 * 1024).use { store(it, File(stage, "$language.dict"), model) }
                }
            }
            val dest = File(ctx.noBackupFilesDir, "glide-${release.code}")
            // A previous process may have finished the atomic rename just before its preferences commit.
            if (!dest.isDirectory) check(stage.renameTo(dest))
            check(ctx.getSharedPreferences("google-glide", Context.MODE_PRIVATE).edit()
                .putString("version", release.version).putInt("code", release.code)
                .putLong("model", release.modelVersion).commit())
            ctx.noBackupFilesDir.listFiles()?.filter { it != dest &&
                (it.name.matches(Regex("glide-[0-9]+")) || it.name == "glide-18.4.1")
            }?.forEach { it.deleteRecursively() }
            return true
        } finally { stage.deleteRecursively() }
    }
}
