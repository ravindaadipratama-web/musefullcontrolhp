package id.ravinda.musefullcontrolhp

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import rikka.shizuku.Shizuku
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/** Klien Shizuku: status, izin, dan eksekusi shell lewat UserService. */
object ShellClient {

    fun binderAlive(): Boolean = try { Shizuku.pingBinder() } catch (_: Throwable) { false }

    fun permissionGranted(): Boolean = try {
        binderAlive() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    } catch (_: Throwable) { false }

    fun requestPermission() {
        try {
            if (binderAlive() && !permissionGranted()) Shizuku.requestPermission(1001)
        } catch (_: Throwable) {
        }
    }

    fun uid(): Int = try { Shizuku.getUid() } catch (_: Throwable) { -1 }

    /** Jalankan perintah shell; mengembalikan output atau melempar exception berpesan jelas. */
    fun exec(ctx: Context, cmd: String, timeoutSec: Int): String {
        if (!binderAlive()) throw IllegalStateException(
            "Shizuku tidak berjalan. Di Android 10, start Shizuku lewat PC/ADB tiap habis reboot."
        )
        if (!permissionGranted()) throw IllegalStateException(
            "Izin Shizuku untuk musefullcontrolhp belum diberikan. Buka aplikasi, tekan tombol izin Shizuku."
        )
        val latch = CountDownLatch(1)
        val ref = AtomicReference<IShell?>(null)
        val conn = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName, binder: IBinder) {
                ref.set(IShell.Stub.asInterface(binder))
                latch.countDown()
            }
            override fun onServiceDisconnected(name: ComponentName) {
                ref.set(null)
            }
        }
        val args = Shizuku.UserServiceArgs(
            ComponentName(ctx.packageName, ShellUserService::class.java.name)
        )
            .daemon(false)
            .processNameSuffix("shell")
            .debuggable(false)
            .version(1)
        Shizuku.bindUserService(args, conn)
        try {
            if (!latch.await(15, TimeUnit.SECONDS)) {
                throw IllegalStateException("UserService Shizuku tidak terhubung dalam 15 detik")
            }
            val svc = ref.get() ?: throw IllegalStateException("UserService Shizuku kosong")
            return svc.exec(cmd, timeoutSec)
        } finally {
            try { Shizuku.unbindUserService(args, conn, true) } catch (_: Throwable) {}
        }
    }
}
