package id.ravinda.musefullcontrolhp

import android.content.Context
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Pencatat crash lokal: bila aplikasi jatuh, stack trace ditulis ke
 * Android/data/<package>/files/crash.log (bisa dibuka pengguna lewat
 * pengelola file dan dikirim ke pengembang). Tidak dikirim ke mana pun
 * secara otomatis. Crash terakhir juga ditampilkan di layar utama.
 */
object CrashLog {

    @Volatile private var installed = false

    fun file(ctx: Context): File {
        val dir = ctx.getExternalFilesDir(null) ?: ctx.filesDir
        return File(dir, "crash.log")
    }

    fun install(ctx: Context) {
        if (installed) return
        installed = true
        val appCtx = ctx.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                val sw = StringWriter()
                error.printStackTrace(PrintWriter(sw))
                val ts = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
                file(appCtx).appendText(
                    "\n=== CRASH $ts thread=${thread.name} " +
                        "android=${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) " +
                        "model=${Build.MANUFACTURER} ${Build.MODEL} ===\n$sw\n"
                )
            } catch (_: Throwable) {
            }
            previous?.uncaughtException(thread, error)
        }
    }

    /** Ringkasan crash terakhir untuk ditampilkan di UI, atau null. */
    fun lastCrashSummary(ctx: Context): String? = try {
        val f = file(ctx)
        if (!f.exists() || f.length() == 0L) null
        else f.readLines().takeLast(25).joinToString("\n")
    } catch (_: Throwable) {
        null
    }
}
