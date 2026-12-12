package id.ravinda.musefullcontrolhp

import android.app.KeyguardManager
import android.content.Context
import java.util.concurrent.atomic.AtomicLong

/**
 * Keadaan sesi kontrol. Sesi hanya aktif bila pengguna menyalakannya di
 * aplikasi; mati saat layar mati/terkunci atau idle 30 menit.
 */
object Session {
    @Volatile var active: Boolean = false
        private set
    @Volatile var locked: Boolean = false
    private val lastActivity = AtomicLong(0)
    private val allowSessionSensitive = HashSet<String>()

    const val IDLE_TIMEOUT_MS = 30 * 60 * 1000L

    fun start(ctx: Context) {
        active = true
        touch()
        synchronized(allowSessionSensitive) { allowSessionSensitive.clear() }
        Store.audit(ctx, "SESI MULAI")
    }

    fun stop(ctx: Context, reason: String) {
        if (active) Store.audit(ctx, "SESI BERHENTI: $reason")
        active = false
        synchronized(allowSessionSensitive) { allowSessionSensitive.clear() }
    }

    fun touch() = lastActivity.set(System.currentTimeMillis())

    fun checkAlive(ctx: Context): Boolean {
        if (!active) return false
        val km = ctx.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        locked = km.isKeyguardLocked
        if (locked) {
            stop(ctx, "layar terkunci")
            return false
        }
        if (System.currentTimeMillis() - lastActivity.get() > IDLE_TIMEOUT_MS) {
            stop(ctx, "idle 30 menit")
            return false
        }
        return true
    }

    fun sensitiveAllowedForSession(key: String): Boolean =
        synchronized(allowSessionSensitive) { key in allowSessionSensitive }

    fun allowSensitiveForSession(key: String) {
        synchronized(allowSessionSensitive) { allowSessionSensitive.add(key) }
    }
}
