package id.ravinda.musefullcontrolhp

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Update dari GitHub Releases repo pengguna sendiri.
 * - URL repo diatur pengguna (format owner/repo), default kosong = nonaktif.
 * - Cek rilis terbaru, unduh APK, VERIFIKASI tanda tangan sama persis dengan
 *   aplikasi terpasang sebelum menawarkan install. Tidak install diam-diam.
 */
object Updater {

    data class Release(val tag: String, val name: String, val apkUrl: String, val notes: String)

    fun currentVersion(ctx: Context): String = try {
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "0"
    } catch (_: Exception) { "0" }

    /** Bandingkan versi "1.2.3" / "v1.2.3". Positif bila a > b. */
    fun compareVersion(a: String, b: String): Int {
        fun parts(v: String) = v.trim().trimStart('v', 'V')
            .split('.').map { it.takeWhile { c -> c.isDigit() }.toIntOrNull() ?: 0 }
        val pa = parts(a); val pb = parts(b)
        for (i in 0 until maxOf(pa.size, pb.size)) {
            val d = (pa.getOrElse(i) { 0 }) - (pb.getOrElse(i) { 0 })
            if (d != 0) return d
        }
        return 0
    }

    fun checkLatest(ctx: Context): Release? {
        val repo = DataStore.githubRepo(ctx)
        if (repo.isBlank() || !repo.contains('/')) return null
        val conn = URL("https://api.github.com/repos/$repo/releases/latest")
            .openConnection() as HttpURLConnection
        conn.connectTimeout = 20000; conn.readTimeout = 30000
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        conn.setRequestProperty("User-Agent", "musefullcontrolhp")
        val code = conn.responseCode
        if (code == 404) throw IllegalStateException("repo/rilis tidak ditemukan: $repo")
        if (code !in 200..299) throw IllegalStateException("GitHub HTTP $code")
        val json = JSONObject(conn.inputStream.bufferedReader().readText())
        val assets = json.optJSONArray("assets")
        var apkUrl = ""
        if (assets != null) for (i in 0 until assets.length()) {
            val a = assets.getJSONObject(i)
            if (a.optString("name").endsWith(".apk", true)) {
                apkUrl = a.optString("browser_download_url"); break
            }
        }
        if (apkUrl.isBlank()) throw IllegalStateException("rilis terbaru tidak punya aset .apk")
        return Release(
            json.optString("tag_name"), json.optString("name"),
            apkUrl, json.optString("body").take(1000)
        )
    }

    /** Unduh APK rilis ke cache dan verifikasi tanda tangannya. */
    fun downloadAndVerify(ctx: Context, release: Release): File {
        val dir = File(ctx.cacheDir, "updates").apply { mkdirs() }
        val dest = File(dir, "musefullcontrolhp-${release.tag}.apk")
        val conn = URL(release.apkUrl).openConnection() as HttpURLConnection
        conn.connectTimeout = 30000; conn.readTimeout = 180000
        conn.instanceFollowRedirects = true
        conn.setRequestProperty("User-Agent", "musefullcontrolhp")
        if (conn.responseCode !in 200..299)
            throw IllegalStateException("unduh APK gagal HTTP ${conn.responseCode}")
        conn.inputStream.use { input ->
            dest.outputStream().use { out -> input.copyTo(out, 64 * 1024) }
        }
        if (!sameSigner(ctx, dest)) {
            dest.delete()
            throw IllegalStateException(
                "tanda tangan APK rilis TIDAK sama dengan aplikasi terpasang. " +
                    "Update ditolak demi keamanan."
            )
        }
        Store.audit(ctx, "update ${release.tag} terunduh, tanda tangan cocok")
        return dest
    }

    private fun certHashes(ctx: Context, apk: File?): Set<String> {
        val pm = ctx.packageManager
        val info = if (apk == null) {
            if (Build.VERSION.SDK_INT >= 28)
                pm.getPackageInfo(ctx.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            else @Suppress("DEPRECATION")
                pm.getPackageInfo(ctx.packageName, PackageManager.GET_SIGNATURES)
        } else {
            if (Build.VERSION.SDK_INT >= 28)
                pm.getPackageArchiveInfo(apk.absolutePath, PackageManager.GET_SIGNING_CERTIFICATES)
            else @Suppress("DEPRECATION")
                pm.getPackageArchiveInfo(apk.absolutePath, PackageManager.GET_SIGNATURES)
        } ?: return emptySet()
        val sigs = if (Build.VERSION.SDK_INT >= 28) {
            info.signingInfo?.apkContentsSigners ?: emptyArray()
        } else {
            @Suppress("DEPRECATION") info.signatures ?: emptyArray()
        }
        return sigs.map { sig ->
            MessageDigest.getInstance("SHA-256").digest(sig.toByteArray())
                .joinToString("") { "%02x".format(it) }
        }.toSet()
    }

    fun sameSigner(ctx: Context, apk: File): Boolean {
        val installed = certHashes(ctx, null)
        val candidate = certHashes(ctx, apk)
        return installed.isNotEmpty() && installed == candidate
    }

    /** Tawarkan install lewat installer sistem. Pengguna yang memutuskan. */
    fun offerInstall(ctx: Context, apk: File) {
        val uri = Uri.parse("content://${ctx.packageName}.files/${Uri.encode(apk.absolutePath)}")
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(intent)
    }
}
