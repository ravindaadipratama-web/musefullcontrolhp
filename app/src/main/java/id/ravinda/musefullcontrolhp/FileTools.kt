package id.ravinda.musefullcontrolhp

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.webkit.MimeTypeMap
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Tool file & clipboard yang terlingkup (scoped): hanya folder milik
 * musefullcontrolhp dan folder Download/Documents/musefullcontrolhp. Data privat
 * aplikasi lain tidak pernah disentuh.
 */
object FileTools {

    fun allowedRoots(ctx: Context): List<File> {
        val roots = mutableListOf<File>()
        roots.add(File(ctx.filesDir, "agent-files"))
        ctx.getExternalFilesDir(null)?.let { roots.add(File(it, "agent-files")) }
        @Suppress("DEPRECATION")
        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            ?.let { roots.add(File(it, "musefullcontrolhp")) }
        @Suppress("DEPRECATION")
        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
            ?.let { roots.add(File(it, "musefullcontrolhp")) }
        roots.forEach { try { it.mkdirs() } catch (_: Exception) {} }
        return roots
    }

    /** Selesaikan path relatif terhadap root pertama; tolak keluar dari root mana pun. */
    fun resolve(ctx: Context, path: String): File {
        val roots = allowedRoots(ctx)
        val candidate = if (path.startsWith("/")) File(path) else File(roots[0], path)
        val canon = candidate.canonicalFile
        val ok = roots.any { root ->
            val rc = root.canonicalFile
            canon.path == rc.path || canon.path.startsWith(rc.path + File.separator)
        }
        if (!ok) throw IllegalStateException(
            "path di luar folder yang diizinkan. Folder izin: " +
                roots.joinToString(", ") { it.absolutePath }
        )
        return canon
    }

    fun list(ctx: Context, path: String): JSONObject {
        val dir = resolve(ctx, path.ifBlank { "." })
        if (!dir.exists()) throw IllegalStateException("folder tidak ada: ${dir.absolutePath}")
        val arr = JSONArray()
        dir.listFiles()?.sortedBy { it.name.lowercase() }?.take(300)?.forEach { f ->
            arr.put(JSONObject().apply {
                put("name", f.name); put("dir", f.isDirectory)
                put("size", if (f.isFile) f.length() else 0)
                put("path", f.absolutePath)
            })
        }
        return JSONObject().put("dir", dir.absolutePath).put("items", arr)
            .put("roots", JSONArray(allowedRoots(ctx).map { it.absolutePath }))
    }

    fun read(ctx: Context, path: String): JSONObject {
        val f = resolve(ctx, path)
        if (!f.isFile) throw IllegalStateException("file tidak ada: $path")
        if (f.length() > 512 * 1024) throw IllegalStateException(
            "file terlalu besar untuk dibaca agent (maks 512 KB): ${f.length()} byte"
        )
        return JSONObject().put("path", f.absolutePath)
            .put("content", f.readText(Charsets.UTF_8))
    }

    fun write(ctx: Context, path: String, content: String, append: Boolean): JSONObject {
        val f = resolve(ctx, path)
        f.parentFile?.mkdirs()
        if (append) f.appendText(content, Charsets.UTF_8)
        else f.writeText(content, Charsets.UTF_8)
        Store.audit(ctx, "file ${if (append) "tambah" else "tulis"}: ${f.absolutePath} (${content.length} char)")
        return JSONObject().put("path", f.absolutePath).put("size", f.length())
    }

    fun download(ctx: Context, url: String, destPath: String): JSONObject {
        val dest = resolve(ctx, destPath)
        dest.parentFile?.mkdirs()
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 30000; conn.readTimeout = 120000
        conn.instanceFollowRedirects = true
        conn.setRequestProperty("User-Agent", "musefullcontrolhp")
        val code = conn.responseCode
        if (code !in 200..299) throw IllegalStateException("unduh gagal HTTP $code: $url")
        var total = 0L
        conn.inputStream.use { input ->
            dest.outputStream().use { out ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    total += n
                    if (total > 100L * 1024 * 1024) throw IllegalStateException("file unduhan > 100 MB, dihentikan")
                    out.write(buf, 0, n)
                }
            }
        }
        Store.audit(ctx, "unduh $url -> ${dest.absolutePath} ($total byte)")
        return JSONObject().put("path", dest.absolutePath).put("size", total)
    }

    fun openDoc(ctx: Context, path: String): JSONObject {
        val f = resolve(ctx, path)
        if (!f.isFile) throw IllegalStateException("file tidak ada: $path")
        val ext = f.extension.lowercase()
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
        val uri = Uri.parse("content://${ctx.packageName}.files/${Uri.encode(f.absolutePath)}")
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(intent)
        Store.audit(ctx, "buka dokumen ${f.absolutePath}")
        return JSONObject().put("opened", f.absolutePath).put("mime", mime)
    }

    fun clipboardGet(ctx: Context): JSONObject {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val text = cm.primaryClip?.takeIf { it.itemCount > 0 }
            ?.getItemAt(0)?.coerceToText(ctx)?.toString() ?: ""
        return JSONObject().put("text", text.take(20000))
    }

    fun clipboardSet(ctx: Context, text: String): JSONObject {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("musefullcontrolhp", text))
        Store.audit(ctx, "clipboard diisi agent (${text.length} char)")
        return JSONObject().put("done", true).put("length", text.length)
    }
}
