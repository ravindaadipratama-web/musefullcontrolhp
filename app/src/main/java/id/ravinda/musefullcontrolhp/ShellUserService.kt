package id.ravinda.musefullcontrolhp

import android.content.Context
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.system.exitProcess

/**
 * Berjalan di proses ber-UID shell (2000) lewat Shizuku UserService.
 * Hanya menjalankan perintah yang sudah lolos deny-list + konfirmasi di HP.
 */
class ShellUserService(@Suppress("UNUSED_PARAMETER") context: Context) : IShell.Stub() {

    /** Shizuku mengirim transaksi destroy khusus (16777115) saat unbind. */
    override fun onTransact(code: Int, data: android.os.Parcel, reply: android.os.Parcel?, flags: Int): Boolean {
        if (code == 16777115) {
            exitProcess(0)
        }
        return super.onTransact(code, data, reply, flags)
    }

    override fun exec(cmd: String, timeoutSec: Int): String {
        val timeout = timeoutSec.coerceIn(1, 60)
        return try {
            val proc = ProcessBuilder("sh", "-c", cmd)
                .redirectErrorStream(true)
                .start()
            val sb = StringBuilder()
            val reader = thread {
                try {
                    BufferedReader(InputStreamReader(proc.inputStream)).use { r ->
                        val buf = CharArray(4096)
                        while (true) {
                            val n = r.read(buf)
                            if (n < 0) break
                            synchronized(sb) {
                                if (sb.length < 64 * 1024) sb.append(buf, 0, minOf(n, 64 * 1024 - sb.length))
                            }
                        }
                    }
                } catch (_: Exception) {
                }
            }
            val finished = proc.waitFor(timeout.toLong(), TimeUnit.SECONDS)
            if (!finished) {
                proc.destroyForcibly()
                reader.join(1000)
                synchronized(sb) { sb.toString() } + "\n[timeout ${timeout}s, proses dihentikan]"
            } else {
                reader.join(2000)
                synchronized(sb) { sb.toString() } + "\n[exit ${proc.exitValue()}]"
            }
        } catch (e: Exception) {
            "[gagal menjalankan: ${e.message}]"
        }
    }
}
