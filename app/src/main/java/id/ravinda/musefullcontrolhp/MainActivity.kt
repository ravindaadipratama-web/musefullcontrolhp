package id.ravinda.musefullcontrolhp

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build as AndroidBuild
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.concurrent.thread

/**
 * Layar utama agent mandiri: chat perintah, log langkah, tombol Stop,
 * saklar sesi/shell, pengaturan model, allowlist, log audit.
 * UI programatis agar ringan di HP lama.
 */
class MainActivity : Activity() {

    private lateinit var statusView: TextView
    private lateinit var sessionSwitch: Switch
    private lateinit var sessionStatusView: TextView
    private lateinit var shellSwitch: Switch
    private lateinit var visionSwitch: Switch
    private lateinit var taskInput: EditText
    private lateinit var logView: TextView
    private lateinit var logScroll: ScrollView
    private lateinit var baseUrlInput: EditText
    private lateinit var apiKeyInput: EditText
    private lateinit var modelInput: EditText
    private lateinit var priceInInput: EditText
    private lateinit var priceOutInput: EditText
    private lateinit var allowlistView: TextView
    private lateinit var allowAddInput: EditText
    private lateinit var auditView: TextView
    private var adBanner: android.view.View? = null
    private lateinit var backupModelInput: EditText
    private lateinit var cheapModelInput: EditText
    private lateinit var routingSwitch: Switch
    private lateinit var recipesBox: LinearLayout
    private lateinit var recipeNameInput: EditText
    private lateinit var recipeCmdInput: EditText
    private lateinit var recipeJsonInput: EditText
    private lateinit var schedulesView: TextView
    private lateinit var schedNameInput: EditText
    private lateinit var schedTimeInput: EditText
    private lateinit var schedDaysInput: EditText
    private lateinit var schedCmdInput: EditText
    private lateinit var triggersSwitch: Switch
    private lateinit var triggersView: TextView
    private lateinit var trigNameInput: EditText
    private lateinit var trigPkgInput: EditText
    private lateinit var trigKeywordInput: EditText
    private lateinit var trigCmdInput: EditText
    private lateinit var memoryView: TextView
    private lateinit var memoryPkgInput: EditText
    private lateinit var dashboardView: TextView
    private lateinit var repoInput: EditText
    private lateinit var updateView: TextView
    private lateinit var step1View: TextView
    private lateinit var step2View: TextView
    private lateinit var step3View: TextView
    private lateinit var step4View: TextView
    private lateinit var quickApiKeyInput: EditText
    private lateinit var advancedBox: LinearLayout
    private lateinit var advancedToggle: Button
    private var speech: SpeechRecognizer? = null
    private val ui = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        CrashLog.install(this)
        super.onCreate(savedInstanceState)
        val density = resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(6), dp(14), dp(10))
        }
        fun title(text: String, size: Float = 19f) = TextView(this).apply {
            this.text = text; textSize = size
            setPadding(0, dp(6), 0, dp(2))
        }
        fun button(text: String, onClick: () -> Unit) = Button(this).apply {
            this.text = text
            minHeight = dp(44); minimumHeight = dp(44)
            setPadding(dp(8), dp(4), dp(8), dp(4))
            setOnClickListener { onClick() }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        fun input(hint: String, value: String = "", password: Boolean = false) = EditText(this).apply {
            this.hint = hint
            minHeight = dp(44); setPadding(dp(8), dp(4), dp(8), dp(4))
            setText(value)
            if (password) inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }

        root.addView(title("musefullcontrolhp", 26f))
        root.addView(TextView(this).apply {
            text = "Ketik perintah. AI yang mengerjakan di HP ini."
            textSize = 16f
        })

        root.addView(title("Penyiapan sekali jalan"))
        step1View = TextView(this).apply { textSize = 16f }
        root.addView(step1View)
        root.addView(button("1. Aktifkan aksesibilitas") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })
        step2View = TextView(this).apply { textSize = 16f }
        root.addView(step2View)
        quickApiKeyInput = input(
            if (Store.hasApiKey(this)) "Tempel API key OpenRouter (sudah tersimpan)" else "Tempel API key OpenRouter",
            "", password = true
        )
        root.addView(quickApiKeyInput)
        root.addView(TextView(this).apply {
            text = "Sudah diatur: OpenRouter • openai/gpt-4o-mini. Penyedia lain di Pengaturan lanjutan."
            textSize = 13f
        })
        root.addView(button("2. Simpan API key") {
            val key = quickApiKeyInput.text.toString().trim()
            if (key.isEmpty() && !Store.hasApiKey(this)) {
                toast("Tempel API key dulu"); return@button
            }
            try {
                Store.setBaseUrl(this, Store.DEFAULT_BASE_URL)
                Store.setModel(this, Store.DEFAULT_MODEL)
                if (key.isNotEmpty()) {
                    Store.setApiKey(this, key)
                    quickApiKeyInput.setText("")
                }
                if (::baseUrlInput.isInitialized) baseUrlInput.setText(Store.DEFAULT_BASE_URL)
                if (::modelInput.isInitialized) modelInput.setText(Store.DEFAULT_MODEL)
                toast("API key tersimpan")
            } catch (e: Exception) {
                toast("Gagal menyimpan API key: ${e.message}")
            }
            refresh()
        })
        step3View = TextView(this).apply { textSize = 16f }
        root.addView(step3View)
        root.addView(button("3. Pilih aplikasi yang boleh dikontrol") { showAppPicker() })
        step4View = TextView(this).apply { textSize = 16f }
        root.addView(step4View)
        sessionSwitch = Switch(this).apply {
            text = "4. Nyalakan sesi — izinkan agent mengontrol HP"
            textSize = 18f
            setOnCheckedChangeListener { _, checked ->
                if (checked) {
                    Session.start(this@MainActivity)
                    toast("Sesi aktif. Mati saat layar mati / idle 30 menit.")
                } else {
                    Agent.stop()
                    Session.stop(this@MainActivity, "saklar dimatikan pengguna")
                }
                refresh()
            }
        }
        root.addView(sessionSwitch)
        sessionStatusView = TextView(this).apply { textSize = 15f }
        root.addView(sessionStatusView)
        root.addView(TextView(this).apply {
            text = "Aplikasi keuangan diblokir. Password/PIN/OTP ditolak."
            textSize = 13f
        })

        root.addView(title("Perintah"))
        taskInput = input("Contoh: buka WhatsApp, cek chat terakhir dari Budi").apply {
            minHeight = dp(56); textSize = 18f
        }
        root.addView(taskInput)
        root.addView(button("▶ Jalankan tugas") {
            val task = taskInput.text.toString().trim()
            if (task.isEmpty()) { toast("Ketik perintah dulu"); return@button }
            if (!Session.checkAlive(this)) { toast("Nyalakan Saklar sesi dulu (di bagian atas layar utama)"); return@button }
            runTaskWithAd(task)
        })
        root.addView(button("🎤 Perintah suara") { startVoice() })
        root.addView(button("⏹ STOP darurat") {
            Agent.stop()
            Session.stop(this, "STOP darurat dari UI")
            sessionSwitch.isChecked = false
            appendLog("⏹ STOP darurat ditekan. Sesi dimatikan.")
            refresh()
        })
        logView = TextView(this).apply { textSize = 13f; setTextIsSelectable(true) }
        logScroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(-1, dp(80))
            addView(logView)
        }
        root.addView(logScroll)
        statusView = TextView(this).apply { textSize = 14f }
        root.addView(statusView)

        advancedBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }
        advancedToggle = button("Pengaturan lanjutan ▸") {
            val open = advancedBox.visibility != View.VISIBLE
            advancedBox.visibility = if (open) View.VISIBLE else View.GONE
            advancedToggle.text = if (open) "Pengaturan lanjutan ▾" else "Pengaturan lanjutan ▸"
        }
        root.addView(advancedToggle)
        root.addView(advancedBox)
        val adv = advancedBox
        adv.addView(title("Izin lain"))
        adv.addView(button("Segarkan status") { refresh() })
        adv.addView(button("Izin notifikasi (opsional)") {
            startActivity(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"))
        })
        adv.addView(button("Izin tampil di atas aplikasi lain (dialog konfirmasi)") {
            if (Build.VERSION.SDK_INT >= 23) {
                startActivity(Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                ))
            }
        })
        adv.addView(button("Minta izin Shizuku") {
            ShellClient.requestPermission()
            toast("Kalau Shizuku berjalan, dialog izin akan muncul")
        })

        adv.addView(title("Shell (Shizuku)"))
        shellSwitch = Switch(this).apply {
            text = "Aktifkan shell channel"
            isChecked = Store.shellEnabled(this@MainActivity)
            setOnCheckedChangeListener { _, checked ->
                Store.setShellEnabled(this@MainActivity, checked)
                Store.audit(this@MainActivity, "shell channel " + if (checked) "AKTIF" else "mati")
                refresh()
            }
        }
        adv.addView(shellSwitch)
        adv.addView(TextView(this).apply {
            text = "Tiap perintah shell tetap minta konfirmasi di HP. Di Android 10, " +
                "Shizuku distart lewat PC/ADB tiap habis reboot."
        })

        adv.addView(title("Penyedia model (OpenAI-compatible)"))
        adv.addView(TextView(this).apply {
            text = "Bawaan: OpenRouter + openai/gpt-4o-mini. Ganti di sini bila memakai " +
                "penyedia OpenAI-compatible lain. API key tersimpan terenkripsi Keystore."
        })
        baseUrlInput = input("Base URL", Store.baseUrl(this))
        adv.addView(baseUrlInput)
        apiKeyInput = input(
            if (Store.hasApiKey(this)) "API key (sudah tersimpan; isi untuk mengganti)" else "API key",
            "", password = true
        )
        adv.addView(apiKeyInput)
        modelInput = input("Nama model", Store.model(this))
        adv.addView(modelInput)
        adv.addView(TextView(this).apply {
            text = "Tanpa batas langkah: agent jalan sampai tugas selesai atau kamu tekan Stop. " +
                "Pemakaian token dan perkiraan biaya ditampilkan berjalan di log."
        })
        priceInInput = input("Harga USD per 1jt token masuk (opsional)")
        adv.addView(priceInInput)
        priceOutInput = input("Harga USD per 1jt token keluar (opsional)")
        adv.addView(priceOutInput)
        visionSwitch = Switch(this).apply {
            text = "Kirim screenshot ke model (vision, opsional)"
            isChecked = Store.visionEnabled(this@MainActivity)
            setOnCheckedChangeListener { _, checked ->
                Store.setVisionEnabled(this@MainActivity, checked)
            }
        }
        adv.addView(visionSwitch)
        backupModelInput = input("Model cadangan (fallback saat error)", DataStore.backupModel(this))
        adv.addView(backupModelInput)
        cheapModelInput = input("Model murah (tugas sederhana)", DataStore.cheapModel(this))
        adv.addView(cheapModelInput)
        routingSwitch = Switch(this).apply {
            text = "Routing: tugas sederhana ke model murah"
            isChecked = DataStore.routingEnabled(this@MainActivity)
        }
        adv.addView(routingSwitch)
        adv.addView(button("Simpan pengaturan model") {
            try {
                Store.setBaseUrl(this, baseUrlInput.text.toString())
                val key = apiKeyInput.text.toString().trim()
                if (key.isNotEmpty()) {
                    Store.setApiKey(this, key)
                    apiKeyInput.setText("")
                }
                Store.setModel(this, modelInput.text.toString())
                Store.setPrices(this, priceInInput.text.toString(), priceOutInput.text.toString())
                DataStore.setExtraModels(this, backupModelInput.text.toString(),
                    cheapModelInput.text.toString(), routingSwitch.isChecked)
                val pi = priceInInput.text.toString().toDoubleOrNull() ?: 0.0
                val po = priceOutInput.text.toString().toDoubleOrNull() ?: 0.0
                DataStore.setModelPrice(this, Store.model(this), pi, po)
                toast("Pengaturan model disimpan")
            } catch (e: Exception) {
                toast("Gagal menyimpan (Keystore): ${e.message}")
            }
            refresh()
        })

        adv.addView(title("Allowlist aplikasi"))
        allowlistView = TextView(this)
        adv.addView(allowlistView)
        allowAddInput = input("Package name, mis. com.whatsapp")
        adv.addView(allowAddInput)
        adv.addView(button("Tambah ke allowlist") {
            val pkg = allowAddInput.text.toString().trim()
            if (pkg.isEmpty()) return@button
            if (Guard.isFinance(pkg)) {
                toast("Aplikasi keuangan diblokir permanen, tidak bisa masuk allowlist")
                return@button
            }
            val set = Store.allowlist(this)
            set.add(pkg)
            Store.setAllowlist(this, set)
            Store.audit(this, "allowlist tambah $pkg (dari UI)")
            allowAddInput.setText("")
            refresh()
        })
        adv.addView(button("Hapus package di atas dari allowlist") {
            val pkg = allowAddInput.text.toString().trim()
            val set = Store.allowlist(this)
            set.remove(pkg)
            Store.setAllowlist(this, set)
            Store.audit(this, "allowlist hapus $pkg (dari UI)")
            refresh()
        })
        adv.addView(button("Kosongkan allowlist") {
            Store.setAllowlist(this, emptySet())
            Store.audit(this, "allowlist dikosongkan dari UI")
            refresh()
        })


        adv.addView(title("Resep (tombol satu ketuk)"))
        recipesBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        adv.addView(recipesBox)
        recipeNameInput = input("Nama resep")
        adv.addView(recipeNameInput)
        recipeCmdInput = input("Perintah resep")
        adv.addView(recipeCmdInput)
        adv.addView(button("Simpan resep") {
            val name = recipeNameInput.text.toString().trim()
            val cmd = recipeCmdInput.text.toString().trim()
            if (name.isEmpty() || cmd.isEmpty()) { toast("Isi nama + perintah resep"); return@button }
            val arr = DataStore.recipes(this)
            var replaced = false
            for (i in 0 until arr.length()) {
                if (arr.getJSONObject(i).optString("name") == name) {
                    arr.put(i, JSONObject().put("name", name).put("command", cmd)); replaced = true
                }
            }
            if (!replaced) arr.put(JSONObject().put("name", name).put("command", cmd))
            DataStore.saveRecipes(this, arr)
            recipeNameInput.setText(""); recipeCmdInput.setText("")
            refresh()
        })
        adv.addView(button("Hapus resep (nama di kotak di atas)") {
            val name = recipeNameInput.text.toString().trim()
            val arr = DataStore.recipes(this)
            val out = JSONArray()
            for (i in 0 until arr.length()) {
                val r = arr.getJSONObject(i)
                if (r.optString("name") != name) out.put(r)
            }
            DataStore.saveRecipes(this, out); refresh()
        })
        recipeJsonInput = input("JSON resep untuk impor (tempel di sini)")
        adv.addView(recipeJsonInput)
        adv.addView(button("Ekspor resep ke Download/musefullcontrolhp/resep.json") {
            try {
                val dir = FileTools.allowedRoots(this).getOrElse(2) { FileTools.allowedRoots(this)[0] }
                dir.mkdirs()
                val f = File(dir, "resep.json")
                f.writeText(DataStore.recipes(this).toString(2))
                toast("Resep diekspor: ${f.absolutePath}")
            } catch (e: Exception) { toast("Ekspor gagal: ${e.message}") }
        })
        adv.addView(button("Impor resep dari JSON di atas") {
            try {
                val arr = JSONArray(recipeJsonInput.text.toString())
                DataStore.saveRecipes(this, arr)
                toast("Resep diimpor: ${arr.length()} resep"); refresh()
            } catch (e: Exception) { toast("JSON tidak valid: ${e.message}") }
        })

        adv.addView(title("Jadwal tugas"))
        schedulesView = TextView(this)
        adv.addView(schedulesView)
        schedNameInput = input("Nama jadwal")
        adv.addView(schedNameInput)
        schedTimeInput = input("Jam HH:MM, mis. 08:00")
        adv.addView(schedTimeInput)
        schedDaysInput = input("Hari: kosong=tiap hari, atau 1-7 Senin-Minggu pisah koma")
        adv.addView(schedDaysInput)
        schedCmdInput = input("Perintah agent saat jadwal bunyi")
        adv.addView(schedCmdInput)
        adv.addView(button("Simpan jadwal") {
            val name = schedNameInput.text.toString().trim()
            val time = schedTimeInput.text.toString().trim().split(":")
            val cmd = schedCmdInput.text.toString().trim()
            val hour = time.getOrNull(0)?.toIntOrNull()
            val minute = time.getOrNull(1)?.toIntOrNull() ?: 0
            if (name.isEmpty() || cmd.isEmpty() || hour == null || hour !in 0..23) {
                toast("Isi nama, jam HH:MM, dan perintah"); return@button
            }
            val days = JSONArray()
            schedDaysInput.text.toString().split(",").mapNotNull { it.trim().toIntOrNull() }
                .filter { it in 1..7 }.forEach { days.put(it) }
            val arr = DataStore.schedules(this)
            var maxId = 0; var replaced = false
            for (i in 0 until arr.length()) {
                val it2 = arr.getJSONObject(i)
                maxId = maxOf(maxId, it2.optInt("id"))
                if (it2.optString("name") == name) {
                    arr.put(i, JSONObject().put("id", it2.optInt("id")).put("name", name)
                        .put("hour", hour).put("minute", minute).put("days", days)
                        .put("command", cmd).put("enabled", true))
                    replaced = true
                }
            }
            if (!replaced) arr.put(JSONObject().put("id", maxId + 1).put("name", name)
                .put("hour", hour).put("minute", minute).put("days", days)
                .put("command", cmd).put("enabled", true))
            DataStore.saveSchedules(this, arr)
            Scheduler.rescheduleAll(this)
            toast("Jadwal disimpan. Hanya jalan bila sesi kontrol aktif.")
            refresh()
        })
        adv.addView(button("Hapus jadwal (nama di kotak di atas)") {
            val name = schedNameInput.text.toString().trim()
            val arr = DataStore.schedules(this); val out = JSONArray()
            for (i in 0 until arr.length()) {
                val it2 = arr.getJSONObject(i)
                if (it2.optString("name") == name) Scheduler.cancelOne(this, it2.optInt("id"))
                else out.put(it2)
            }
            DataStore.saveSchedules(this, out); refresh()
        })

        adv.addView(title("Pemicu notifikasi"))
        triggersSwitch = Switch(this).apply {
            text = "Aktifkan pemicu notifikasi"
            isChecked = DataStore.triggersEnabled(this@MainActivity)
            setOnCheckedChangeListener { _, checked ->
                DataStore.setTriggersEnabled(this@MainActivity, checked)
                Store.audit(this@MainActivity, "pemicu notifikasi " + if (checked) "AKTIF" else "mati")
            }
        }
        adv.addView(triggersSwitch)
        adv.addView(TextView(this).apply {
            text = "Butuh izin listener notifikasi di atas. Aturan cocok -> perintah agent " +
                "jalan hanya bila sesi aktif. {title} {text} {package} bisa dipakai di perintah. " +
                "Aplikasi keuangan tidak pernah memicu."
        })
        triggersView = TextView(this)
        adv.addView(triggersView)
        trigNameInput = input("Nama pemicu"); adv.addView(trigNameInput)
        trigPkgInput = input("Package aplikasi (kosong = semua)"); adv.addView(trigPkgInput)
        trigKeywordInput = input("Kata kunci di notifikasi (kosong = semua)"); adv.addView(trigKeywordInput)
        trigCmdInput = input("Perintah agent saat cocok"); adv.addView(trigCmdInput)
        adv.addView(button("Simpan pemicu") {
            val name = trigNameInput.text.toString().trim()
            val cmd = trigCmdInput.text.toString().trim()
            if (name.isEmpty() || cmd.isEmpty()) { toast("Isi nama + perintah pemicu"); return@button }
            val arr = DataStore.triggers(this); var replaced = false
            val obj = JSONObject().put("name", name)
                .put("package", trigPkgInput.text.toString().trim())
                .put("keyword", trigKeywordInput.text.toString().trim())
                .put("command", cmd).put("enabled", true)
            for (i in 0 until arr.length()) {
                if (arr.getJSONObject(i).optString("name") == name) { arr.put(i, obj); replaced = true }
            }
            if (!replaced) arr.put(obj)
            DataStore.saveTriggers(this, arr); refresh()
        })
        adv.addView(button("Hapus pemicu (nama di kotak di atas)") {
            val name = trigNameInput.text.toString().trim()
            val arr = DataStore.triggers(this); val out = JSONArray()
            for (i in 0 until arr.length()) {
                val r = arr.getJSONObject(i)
                if (r.optString("name") != name) out.put(r)
            }
            DataStore.saveTriggers(this, out); refresh()
        })

        adv.addView(title("Memori per aplikasi"))
        memoryView = TextView(this)
        adv.addView(memoryView)
        memoryPkgInput = input("Package untuk dihapus memorinya")
        adv.addView(memoryPkgInput)
        adv.addView(button("Hapus memori package di atas") {
            val pkg = memoryPkgInput.text.toString().trim()
            val mem = DataStore.appMemory(this); mem.remove(pkg)
            DataStore.saveAppMemory(this, mem); refresh()
        })
        adv.addView(button("Hapus semua memori") {
            DataStore.saveAppMemory(this, JSONObject()); refresh()
        })

        adv.addView(title("Dashboard pemakaian"))
        adv.addView(DashboardChartView(this))
        dashboardView = TextView(this).apply { textSize = 13f }
        adv.addView(dashboardView)

        adv.addView(title("Update dari GitHub Releases"))
        adv.addView(TextView(this).apply {
            text = "Versi terpasang: ${Updater.currentVersion(this@MainActivity)} — semua fitur gratis " +
                "untuk semua pengguna. Isi repo GitHub pemilik (owner/repo) untuk cek " +
                "update; kosong = nonaktif. APK update diverifikasi tanda tangannya " +
                "sama dengan aplikasi ini sebelum ditawarkan install."
        })
        repoInput = input("owner/repo, mis. ravinda/musefullcontrolhp", DataStore.githubRepo(this))
        adv.addView(repoInput)
        updateView = TextView(this)
        adv.addView(updateView)
        adv.addView(button("Simpan repo + cek update") {
            DataStore.setGithubRepo(this, repoInput.text.toString())
            if (DataStore.githubRepo(this).isBlank()) {
                updateView.text = "Repo kosong, cek update nonaktif."; return@button
            }
            updateView.text = "Mengecek GitHub Releases…"
            thread {
                try {
                    val rel = Updater.checkLatest(this)
                    ui.post {
                        if (rel == null) updateView.text = "Repo belum diisi."
                        else if (Updater.compareVersion(rel.tag, Updater.currentVersion(this@MainActivity)) <= 0)
                            updateView.text = "Sudah versi terbaru (${Updater.currentVersion(this@MainActivity)}). Rilis terakhir: ${rel.tag}"
                        else {
                            updateView.text = "Ada update ${rel.tag}. Mengunduh + verifikasi tanda tangan…"
                            thread {
                                try {
                                    val apk = Updater.downloadAndVerify(this, rel)
                                    ui.post {
                                        updateView.text = "Update ${rel.tag} terunduh, tanda tangan cocok. Membuka installer…"
                                        Updater.offerInstall(this, apk)
                                    }
                                } catch (e: Exception) {
                                    ui.post { updateView.text = "Update ditolak/gagal: ${e.message}" }
                                }
                            }
                        }
                    }
                } catch (e: Exception) {
                    ui.post { updateView.text = "Cek update gagal: ${e.message}" }
                }
            }
        })

        adv.addView(title("Log audit"))
        CrashLog.lastCrashSummary(this)?.let { crash ->
            adv.addView(TextView(this).apply {
                text = "⚠ Crash terakhir tercatat (file crash.log di folder " +
                    "Android/data/id.ravinda.musefullcontrolhp/files):\n$crash"
                textSize = 11f; setTextIsSelectable(true)
            })
        }
        auditView = TextView(this).apply { textSize = 11f; setTextIsSelectable(true) }
        adv.addView(auditView)

        // Layar utama: isi bisa di-scroll, banner iklan kotak tetap di
        // bawah layar (disembunyikan saat agent bekerja lewat refresh()).
        adBanner = Ads.bannerView(this)
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(ScrollView(this@MainActivity).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
                )
                addView(root)
            })
            adBanner?.let { addView(it) }
        })
        refresh()
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }


    /** Pilih aplikasi yang boleh dikontrol lewat daftar centang, bukan ketik package. */
    private fun showAppPicker() {
        try {
            val pm = packageManager
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val apps = pm.queryIntentActivities(intent, 0)
                .mapNotNull { it.activityInfo?.packageName }
                .distinct()
                .filter { it != packageName && !Guard.isFinance(it) }
                .map { pkg ->
                    val label = try {
                        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
                    } catch (_: Exception) { pkg }
                    label to pkg
                }
                .sortedBy { it.first.lowercase() }
            if (apps.isEmpty()) { toast("Tidak ada aplikasi yang bisa dipilih"); return }
            val current = Store.allowlist(this)
            val checked = BooleanArray(apps.size) { apps[it].second in current }
            AlertDialog.Builder(this)
                .setTitle("Aplikasi yang boleh dikontrol")
                .setMessage("Aplikasi keuangan tidak ditampilkan karena diblokir permanen.")
                .setMultiChoiceItems(
                    apps.map { "${it.first}\n${it.second}" }.toTypedArray(), checked
                ) { _, which, isChecked -> checked[which] = isChecked }
                .setPositiveButton("Simpan") { _, _ ->
                    val selected = apps.filterIndexed { i, _ -> checked[i] }.map { it.second }.toSet()
                    Store.setAllowlist(this, selected)
                    Store.audit(this, "allowlist dipilih dari daftar centang: ${selected.size} aplikasi")
                    toast("${selected.size} aplikasi boleh dikontrol")
                    refresh()
                }
                .setNegativeButton("Batal", null)
                .show()
        } catch (e: Throwable) {
            toast("Daftar aplikasi gagal dibuka: ${e.message}")
        }
    }

    private fun startVoice() {
        if (AndroidBuild.VERSION.SDK_INT >= 23 &&
            checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 2001)
            toast("Izinkan mikrofon, lalu tekan Perintah suara lagi")
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            toast("Pengenalan suara tidak tersedia di perangkat ini"); return
        }
        speech?.destroy()
        speech = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onResults(results: Bundle?) {
                    val texts = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val heard = texts?.firstOrNull().orEmpty()
                    if (heard.isNotBlank()) {
                        taskInput.setText(heard)
                        appendLog("🎤 Terdengar: $heard")
                    } else toast("Tidak terdengar, coba lagi")
                }
                override fun onError(error: Int) { toast("Pengenalan suara error: $error") }
                override fun onReadyForSpeech(p: Bundle?) { appendLog("🎤 Mendengarkan…") }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(r: Float) {}
                override fun onBufferReceived(b: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onPartialResults(p: Bundle?) {}
                override fun onEvent(t: Int, p: Bundle?) {}
            })
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "id-ID")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
        }
        speech?.startListening(intent)
    }

    override fun onDestroy() {
        Ads.destroy(adBanner)
        speech?.destroy()
        super.onDestroy()
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_LONG).show()

    /**
     * Tugas yang dimulai dari UI (tombol Jalankan / resep): iklan layar
     * penuh tampil sekali dulu, setelah ditutup tugas langsung jalan dan
     * tidak ada iklan lagi selama tugas. Tugas pemicu/jadwal di latar tidak
     * lewat sini (tidak ada yang menonton iklan).
     */
    private fun runTaskWithAd(task: String, source: String = "manual") {
        if (Agent.running) {
            toast("Agent masih bekerja. Tekan STOP dulu bila mau tugas baru.")
            return
        }
        appendLog("Iklan layar penuh tampil dulu; tugas jalan setelah iklan ditutup.")
        Ads.showBeforeTask(this) {
            if (!Session.checkAlive(this)) {
                toast("Sesi mati. Nyalakan Saklar sesi dulu, tugas tidak jalan.")
                appendLog("Tugas tidak jalan: sesi mati setelah iklan ditutup.")
                return@showBeforeTask
            }
            Agent.runTask(this, task, source = source) { line -> appendLog(line) }
            refresh()
        }
    }

    private fun appendLog(line: String) {
        ui.post {
            logView.append(line + "\n")
            logScroll.post { logScroll.fullScroll(ScrollView.FOCUS_DOWN) }
        }
    }

    private fun refresh() {
        // Status (Shizuku, dashboard, prefs) tidak boleh menjatuhkan UI:
        // Error apa pun ditampilkan sebagai teks, bukan crash.
        try {
            refreshInner()
        } catch (e: Throwable) {
            try {
                if (::statusView.isInitialized)
                    statusView.text = "Status gagal dibaca: ${e.javaClass.simpleName}: ${e.message}"
            } catch (_: Throwable) {}
        }
    }

    private fun refreshInner() {
        if (!::statusView.isInitialized) return
        val overlay = if (Build.VERSION.SDK_INT >= 23) Settings.canDrawOverlays(this) else true
        val a11y = ControlService.instance != null
        val allowCount = Store.allowlist(this).size
        val sessionOn = Session.checkAlive(this)
        statusView.text = "Status: aksesibilitas " + (if (a11y) "aktif" else "belum aktif") +
            " • model " + Store.model(this) +
            " • API key " + (if (Store.hasApiKey(this)) "tersimpan" else "belum diisi") +
            " • sesi " + (if (sessionOn) "AKTIF" else "mati") +
            if (Agent.running) " • agent bekerja" else ""
        if (::step1View.isInitialized) step1View.text =
            (if (a11y) "✅ " else "⬜ ") + "1. Aksesibilitas " + if (a11y) "aktif" else "belum aktif"
        if (::step2View.isInitialized) step2View.text =
            (if (Store.hasApiKey(this)) "✅ " else "⬜ ") + "2. API key " +
                if (Store.hasApiKey(this)) "tersimpan" else "belum diisi"
        if (::step3View.isInitialized) step3View.text =
            (if (allowCount > 0) "✅ " else "⬜ ") + "3. Aplikasi dipilih: $allowCount"
        if (::step4View.isInitialized) step4View.text =
            (if (sessionOn) "✅ " else "⬜ ") + "4. Sesi " + if (sessionOn) "aktif" else "mati"
        adBanner?.visibility = if (Agent.running) android.view.View.GONE else android.view.View.VISIBLE
        sessionSwitch.isChecked = Session.active
        if (::sessionStatusView.isInitialized) sessionStatusView.text =
            "Status sesi: " + if (Session.checkAlive(this)) "AKTIF — agent boleh mengontrol HP" else "MATI — nyalakan saklar di atas untuk mulai"
        shellSwitch.isChecked = Store.shellEnabled(this)
        val allow = Store.allowlist(this).sorted()
        allowlistView.text = if (allow.isEmpty())
            "(kosong — belum ada aplikasi pihak ketiga yang boleh dioperasikan)"
        else allow.joinToString("\n")
        if (::recipesBox.isInitialized) {
            recipesBox.removeAllViews()
            val recipes = DataStore.recipes(this)
            if (recipes.length() == 0) recipesBox.addView(TextView(this).apply {
                text = "(belum ada resep)"
            })
            for (i in 0 until recipes.length()) {
                val r = recipes.getJSONObject(i)
                val name = r.optString("name"); val cmd = r.optString("command")
                recipesBox.addView(Button(this).apply {
                    text = "▶ $name"
                    setOnClickListener {
                        if (!Session.checkAlive(this@MainActivity)) {
                            toast("Nyalakan Saklar sesi dulu (di bagian atas layar utama)"); return@setOnClickListener
                        }
                        runTaskWithAd(cmd, source = "resep:$name")
                    }
                })
            }
        }
        if (::schedulesView.isInitialized) {
            val arr = DataStore.schedules(this)
            schedulesView.text = if (arr.length() == 0) "(belum ada jadwal)" else buildString {
                for (i in 0 until arr.length()) {
                    val it2 = arr.getJSONObject(i)
                    appendLine("${it2.optString("name")} — %02d:%02d hari=${it2.optJSONArray("days")} : ${it2.optString("command")}"
                        .format(it2.optInt("hour"), it2.optInt("minute")))
                }
            }.trimEnd()
        }
        if (::triggersView.isInitialized) {
            val arr = DataStore.triggers(this)
            triggersView.text = if (arr.length() == 0) "(belum ada pemicu)" else buildString {
                for (i in 0 until arr.length()) {
                    val r = arr.getJSONObject(i)
                    appendLine("${r.optString("name")} — pkg=${r.optString("package").ifEmpty { "*" }} kata='${r.optString("keyword")}' -> ${r.optString("command")}")
                }
            }.trimEnd()
            triggersSwitch.isChecked = DataStore.triggersEnabled(this)
        }
        if (::memoryView.isInitialized) {
            val mem = DataStore.appMemory(this)
            memoryView.text = if (mem.length() == 0) "(memori kosong)" else buildString {
                val keys = mem.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    appendLine("$k: ${mem.optString(k).take(200)}")
                }
            }.trimEnd()
        }
        if (::dashboardView.isInitialized) dashboardView.text = Dashboard.summaryText(this)
        auditView.text = Store.auditTail(this, 60)
    }
}
