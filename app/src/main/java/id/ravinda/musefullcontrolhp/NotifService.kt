package id.ravinda.musefullcontrolhp

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import org.json.JSONArray
import org.json.JSONObject

/**
 * Menyimpan notifikasi terakhir di memori dan menjalankan aturan pemicu
 * buatan pengguna (aplikasi + kata kunci -> perintah agent), bila pemicu
 * diaktifkan pengguna dan sesi kontrol hidup. Aplikasi keuangan disaring.
 */
class NotifService : NotificationListenerService() {

    companion object {
        @Volatile var instance: NotifService? = null
        private val recent = ArrayDeque<JSONObject>()
        private const val MAX = 50

        @Synchronized
        fun push(item: JSONObject) {
            recent.addLast(item)
            while (recent.size > MAX) recent.removeFirst()
        }

        val lastFired = HashMap<String, Long>()

        @Synchronized
        fun list(): JSONArray {
            val arr = JSONArray()
            for (item in recent) arr.put(item)
            return arr
        }
    }

    override fun onListenerConnected() { instance = this }
    override fun onListenerDisconnected() { if (instance === this) instance = null }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        if (Guard.isFinance(sbn.packageName)) return
        if (sbn.packageName == packageName) return
        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence("android.title")?.toString()?.take(160) ?: ""
        val text = extras.getCharSequence("android.text")?.toString()?.take(300) ?: ""
        push(JSONObject().apply {
            put("package", sbn.packageName)
            put("title", title); put("text", text); put("time", sbn.postTime)
        })
        checkTriggers(sbn.packageName, title, text)
    }

    private fun checkTriggers(pkg: String, title: String, text: String) {
        if (!DataStore.triggersEnabled(this)) return
        val rules = DataStore.triggers(this)
        val haystack = "$title $text".lowercase()
        for (i in 0 until rules.length()) {
            val r = rules.getJSONObject(i)
            if (!r.optBoolean("enabled", true)) continue
            val rulePkg = r.optString("package", "").trim()
            if (rulePkg.isNotEmpty() && rulePkg != pkg) continue
            val keyword = r.optString("keyword", "").trim().lowercase()
            if (keyword.isNotEmpty() && !haystack.contains(keyword)) continue
            val name = r.optString("name", "pemicu")
            val now = System.currentTimeMillis()
            synchronized(lastFired) {
                if (now - (lastFired[name] ?: 0) < 60_000) return
                lastFired[name] = now
            }
            Store.audit(this, "PEMICU '$name' cocok: $pkg / $title")
            if (!Session.checkAlive(this)) {
                Store.audit(this, "pemicu $name tidak jalan: sesi mati")
                Scheduler.notify(this, "musefullcontrolhp: pemicu $name",
                    "Notifikasi cocok tapi sesi kontrol mati, agent tidak jalan.")
                return
            }
            if (Agent.running) {
                Store.audit(this, "pemicu $name dilewati: agent sedang bekerja")
                return
            }
            val command = r.optString("command", "")
                .replace("{title}", title).replace("{text}", text)
                .replace("{package}", pkg)
            Store.audit(this, "pemicu $name jalan tanpa iklan layar penuh (tugas latar, tidak ada yang menonton)")
            Agent.runTask(this, command, source = "pemicu:$name") { line ->
                Store.audit(this, "pemicu $name: $line")
            }
            return
        }
    }


}
