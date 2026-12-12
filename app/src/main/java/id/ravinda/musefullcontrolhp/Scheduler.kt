package id.ravinda.musefullcontrolhp

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import org.json.JSONObject
import java.util.Calendar

/**
 * Jadwal tugas agent (AlarmManager, tanpa dependensi berat).
 * Jadwal: {id, name, hour, minute, days:[1..7 Senin..Minggu, kosong=tiap hari],
 *          command, enabled}
 * Saat alarm bunyi: hormati saklar sesi — sesi mati = tidak jalan,
 * hanya dicatat + notifikasi. Pengaman lain tetap berlaku di Executor.
 */
object Scheduler {

    fun rescheduleAll(ctx: Context) {
        val arr = DataStore.schedules(ctx)
        for (i in 0 until arr.length()) {
            val s = arr.getJSONObject(i)
            if (s.optBoolean("enabled", true)) scheduleOne(ctx, s)
            else cancelOne(ctx, s.optInt("id"))
        }
    }

    fun scheduleOne(ctx: Context, s: JSONObject) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val trigger = nextTrigger(s)
        val pi = pendingIntent(ctx, s.optInt("id"))
        try {
            if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi)
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi)
            }
        } catch (_: Exception) {
            try { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi) }
            catch (_: Exception) {}
        }
        Store.audit(ctx, "jadwal '${s.optString("name")}' berikutnya ${java.util.Date(trigger)}")
    }

    fun cancelOne(ctx: Context, id: Int) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        try { am.cancel(pendingIntent(ctx, id)) } catch (_: Exception) {}
    }

    private fun pendingIntent(ctx: Context, id: Int): PendingIntent {
        val intent = Intent(ctx, ScheduleReceiver::class.java)
            .putExtra("scheduleId", id)
        return PendingIntent.getBroadcast(
            ctx, 5000 + id, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** Waktu picu berikutnya dari jam/menit/hari jadwal. */
    fun nextTrigger(s: JSONObject, from: Long = System.currentTimeMillis()): Long {
        val hour = s.optInt("hour", 8).coerceIn(0, 23)
        val minute = s.optInt("minute", 0).coerceIn(0, 59)
        val days = s.optJSONArray("days")
        val allowed = HashSet<Int>()
        if (days != null) for (i in 0 until days.length()) allowed.add(days.optInt(i))
        val cal = Calendar.getInstance().apply {
            timeInMillis = from
            set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        repeat(8) {
            // Calendar: Minggu=1..Sabtu=7 -> ubah ke Senin=1..Minggu=7
            val dow = ((cal.get(Calendar.DAY_OF_WEEK) + 5) % 7) + 1
            if (cal.timeInMillis > from && (allowed.isEmpty() || dow in allowed)) {
                return cal.timeInMillis
            }
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return cal.timeInMillis
    }

    fun notify(ctx: Context, title: String, text: String) {
        try {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= 26) {
                nm.createNotificationChannel(
                    NotificationChannel("mfch", "musefullcontrolhp", NotificationManager.IMPORTANCE_DEFAULT)
                )
            }
            val builder = if (Build.VERSION.SDK_INT >= 26)
                android.app.Notification.Builder(ctx, "mfch")
            else @Suppress("DEPRECATION") android.app.Notification.Builder(ctx)
            val n = builder.setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title).setContentText(text.take(200))
                .setAutoCancel(true).build()
            nm.notify((System.currentTimeMillis() % 100000).toInt(), n)
        } catch (_: Exception) {}
    }
}

class ScheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra("scheduleId", -1)
        val arr = DataStore.schedules(context)
        var found: JSONObject? = null
        for (i in 0 until arr.length()) {
            val s = arr.getJSONObject(i)
            if (s.optInt("id") == id) { found = s; break }
        }
        val s = found ?: return
        // Jadwalkan kemunculan berikutnya dulu agar tidak putus.
        if (s.optBoolean("enabled", true)) Scheduler.scheduleOne(context, s)
        val name = s.optString("name", "jadwal")
        val command = s.optString("command", "")
        Store.audit(context, "JADWAL bunyi: $name -> $command")
        if (!Session.checkAlive(context)) {
            Store.audit(context, "jadwal $name tidak jalan: sesi mati")
            Scheduler.notify(context, "musefullcontrolhp: jadwal $name",
                "Tidak jalan karena sesi kontrol mati. Nyalakan sesi bila mau jalan.")
            return
        }
        if (Agent.running) {
            Store.audit(context, "jadwal $name dilewati: agent sedang bekerja")
            return
        }
        Store.audit(context, "jadwal $name jalan tanpa iklan layar penuh (tugas latar, tidak ada yang menonton)")
        Agent.runTask(context, command, source = "jadwal:$name") { line ->
            Store.audit(context, "jadwal $name: $line")
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            Scheduler.rescheduleAll(context)
            Store.audit(context, "boot: jadwal dipasang ulang")
        }
    }
}
