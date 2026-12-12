package id.ravinda.musefullcontrolhp

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.FileNotFoundException

/**
 * Provider file sederhana (pengganti FileProvider tanpa dependensi):
 * hanya melayani file di folder izin FileTools dan cache update,
 * hanya baca, hanya ke aplikasi yang diberi grant URI per intent.
 */
class ApkProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val ctx = context ?: throw FileNotFoundException("tanpa konteks")
        val path = Uri.decode(uri.lastPathSegment ?: "")
        val file = File(path).canonicalFile
        val roots = FileTools.allowedRoots(ctx) + listOf(File(ctx.cacheDir, "updates"))
        val ok = roots.any { root ->
            val rc = root.canonicalFile
            file.path == rc.path || file.path.startsWith(rc.path + File.separator)
        }
        if (!ok || !file.isFile) throw FileNotFoundException(path)
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun getType(uri: Uri): String? {
        val name = uri.lastPathSegment ?: return null
        return if (name.endsWith(".apk", true))
            "application/vnd.android.package-archive"
        else null
    }

    override fun query(uri: Uri, p: Array<out String>?, s: String?,
                       a: Array<out String>?, o: String?): Cursor? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, s: String?, a: Array<out String>?): Int = 0
    override fun update(uri: Uri, v: ContentValues?, s: String?,
                        a: Array<out String>?): Int = 0
}
