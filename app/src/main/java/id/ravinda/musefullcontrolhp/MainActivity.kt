package id.ravinda.musefullcontrolhp

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.InputType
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
    private var speech: SpeechRecognizer? = null
    private val ui = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        CrashLog.install(this)
        super.onCreate(savedInstanceState)
        val density = resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(14))
        }
        fun title(text: String, size: Float = 19f) = TextView(this).apply {
            this.text = text; textSize = size
            setPadding(0, dp(10), 0, dp(3))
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
            text = "Agent mandiri di HP ini: ketik perintah, model AI pilihanmu yang " +
                "memutuskan langkahnya, aplikasi ini yang mengeksekusi di HP. " +
                "Data layar hanya dikirim ke endpoint model yang kamu isi sendiri di bawah. " +
                "Aplikasi ini menampilkan iklan Adsterra hanya dua tempat: " +
                "banner kotak di bawah layar utama ini, dan satu iklan layar " +
                "penuh sebelum tugas yang kamu jalankan dari sini mulai. " +
                "Selama tugas berjalan tidak ada iklan lagi."
        })

        root.addView(title("Langkah awal"))
        root.addView(TextView(this).apply {
            text = "1. Beri izin (aksesibilitas + tampil di atas aplikasi lain) di bagian Status & izin di bawah.\n" +
                "2. Isi base URL, API key, dan nama model di bagian Penyedia model.\n" +
                "3. Tambah aplikasi yang boleh dioperasikan ke allowlist.\n" +
                "4. Nyalakan Saklar sesi di bawah ini.\n" +
                "5. Ketik perintah lalu tekan Jalankan tugas. Iklan layar penuh " +
                "tampil sekali dulu; tutup iklannya, tugas langsung jalan."
        })

        root.addView(title("Saklar sesi"))
        sessionSwitch = Switch(this).apply {
            text = "Saklar sesi — izinkan agent mengontrol HP"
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
            text = "Aplikasi keuangan dan layar kunci tidak pernah dioperasikan. " +
                "Field password/PIN/OTP selalu ditolak. Aksi sensitif minta konfirmasi di HP ini."
        })

        // Banner iklan tidak di dalam scroll: dipasang tetap di bawah
        // layar utama saat setContentView di akhir onCreate.

        root.addView(TextView(this).apply {
            text = "⬇ Geser layar ke bawah untuk perintah, izin, pengaturan model, allowlist, dan lainnya."
            textSize = 13f
            setPadding(0, dp(8), 0, 0)
        })
        root.addView(title("Perintah"))
        taskInput = input("Contoh: buka WhatsApp, cek chat terakhir dari Budi")
        root.addView(taskInput)
        root.addView(button("▶ Jalankan tugas") {
            val task = taskInput.text.toString().trim()
            if (task.isEmpty()) { toast("Ketik perintah dulu"); return@button }
            if (!Session.checkAlive(this)) { toast("Nyalakan Saklar sesi dulu (di bagian atas layar utama)"); return@button }
            runTaskWithAd(task)
        })
        root.addView(button("🎤 Perintah suara") { startVoice() })
        root.addView(TextView(this).apply {
            text = "Suara dikenali layanan pengenalan suara perangkat (bisa diproses " +
                "Google sesuai perangkatmu). Hasilnya masuk kotak perintah, kamu yang " +
                "menekan Jalankan. Izin mikrofon hanya diminta saat tombol ini dipakai."
        })
        root.addView(button("⏹ STOP darurat") {
            Agent.stop()
            Session.stop(this, "STOP darurat dari UI")
            sessionSwitch.isChecked = false
            appendLog("⏹ STOP darurat ditekan. Sesi dimatikan.")
            refresh()
        })
        logView = TextView(this).apply { textSize = 13f; setTextIsSelectable(true) }
        logScroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(-1, dp(200))
            addView(logView)
        }
        root.addView(logScroll)

        root.addView(title("Status & izin"))
        statusView = TextView(this)
        root.addView(statusView)
        root.addView(button("Segarkan status") { refresh() })
        root.addView(button("Aktifkan aksesibilitas") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })
        root.addView(button("Izin notifikasi (opsional)") {
            startActivity(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"))
        })
        root.addView(button("Izin tampil di atas aplikasi lain (dialog konfirmasi)") {
            if (Build.VERSION.SDK_INT >= 23) {
                startActivity(Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                ))
            }
        })
        root.addView(button("Minta izin Shizuku") {
            ShellClient.requestPermission()
            toast("Kalau Shizuku berjalan, dialog izin akan muncul")
        })

        root.addView(title("Shell (Shizuku)"))
        shellSwitch = Switch(this).apply {
            text = "Aktifkan shell channel"
            isChecked = Store.shellEnabled(this@MainActivity)
            setOnCheckedChangeListener { _, checked ->
                Store.setShellEnabled(this@MainActivity, checked)
                Store.audit(this@MainActivity, "shell channel " + if (checked) "AKTIF" else "mati")
                refresh()
            }
        }
        root.addView(shellSwitch)
        root.addView(TextView(this).apply {
            text = "Tiap perintah shell tetap minta konfirmasi di HP. Di Android 10, " +
                "Shizuku distart lewat PC/ADB tiap habis reboot."
        })

        root.addView(title("Penyedia model (OpenAI-compatible)"))
        root.addView(TextView(this).apply {
            text = "Contoh base URL: https://api.openai.com/v1, https://openrouter.ai/api/v1, " +
                "atau gateway lain yang mendukung tool calling. API key disimpan terenkripsi " +
                "Android Keystore di HP ini, tidak dikirim ke mana pun selain endpoint itu."
        })
        baseUrlInput = input("Base URL", Store.baseUrl(this))
        root.addView(baseUrlInput)
        apiKeyInput = input(
            if (Store.hasApiKey(this)) "API key (sudah tersimpan; isi untuk mengganti)" else "API key",
            "", password = true
        )
        root.addView(apiKeyInput)
        modelInput = input("Nama model, mis. gpt-4o-mini", Store.model(this))
        root.addView(modelInput)
        root.addView(TextView(this).apply {
            text = "Tanpa batas langkah: agent jalan sampai tugas selesai atau kamu tekan Stop. " +
                "Pemakaian token dan perkiraan biaya ditampilkan berjalan di log."
        })
        priceInInput = input("Harga USD per 1jt token masuk (opsional)")
        root.addView(priceInInput)
        priceOutInput = input("Harga USD per 1jt token keluar (opsional)")
        root.addView(priceOutInput)
        visionSwitch = Switch(this).apply {
            text = "Kirim screenshot ke model (vision, opsional)"
            isChecked = Store.visionEnabled(this@MainActivity)
            setOnCheckedChangeListener { _, checked ->
                Store.setVisionEnabled(this@MainActivity, checked)
            }
        }
        root.addView(visionSwitch)
        backupModelInput = input("Model cadangan (fallback saat error)", DataStore.backupModel(this))
        root.addView(backupModelInput)
        cheapModelInput = input("Model murah (tugas sederhana)", DataStore.cheapModel(this))
        root.addView(cheapModelInput)
        routingSwitch = Switch(this).apply {
            text = "Routing: tugas sederhana ke model murah"
            isChecked = DataStore.routingEnabled(this@MainActivity)
        }
        root.addView(routingSwitch)
        root.addView(button("Simpan pengaturan model") {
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

        root.addView(title("Allowlist aplikasi"))
        allowlistView = TextView(this)
        root.addView(allowlistView)
        allowAddInput = input("Package name, mis. com.whatsapp")
        root.addView(allowAddInput)
        root.addView(button("Tambah ke allowlist") {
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
        root.addView(button("Hapus package di atas dari allowlist") {
            val pkg = allowAddInput.text.toString().trim()
            val set = Store.allowlist(this)
            set.remove(pkg)
            Store.setAllowlist(this, set)
            Store.audit(this, "allowlist hapus $pkg (dari UI)")
            refresh()
        })
        root.addView(button("Kosongkan allowlist") {
            Store.setAllowlist(this, emptySet())
            Store.audit(this, "allowlist dikosongkan dari UI")
            refresh()
        })


        root.addView(title("Resep (tombol satu ketuk)"))
        recipesBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(recipesBox)
        recipeNameInput = input("Nama resep")
        root.addView(recipeNameInput)
        recipeCmdInput = input("Perintah resep")
        root.addView(recipeCmdInput)
        root.addView(button("Simpan resep") {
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
        root.addView(button("Hapus resep (nama di kotak di atas)") {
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
        root.addView(recipeJsonInput)
        root.addView(button("Ekspor resep ke Download/musefullcontrolhp/resep.json") {
            try {
                val dir = FileTools.allowedRoots(this).getOrElse(2) { FileTools.allowedRoots(this)[0] }
                dir.mkdirs()
                val f = File(dir, "resep.json")
                f.writeText(DataStore.recipes(this).toString(2))
                toast("Resep diekspor: ${f.absolutePath}")
            } catch (e: Exception) { toast("Ekspor gagal: ${e.message}") }
        })
        root.addView(button("Impor resep dari JSON di atas") {
            try {
                val arr = JSONArray(recipeJsonInput.text.toString())
                DataStore.saveRecipes(this, arr)
                toast("Resep diimpor: ${arr.length()} resep"); refresh()
            } catch (e: Exception) { toast("JSON tidak valid: ${e.message}") }
        })

        root.addView(title("Jadwal tugas"))
        schedulesView = TextView(this)
        root.addView(schedulesView)
        schedNameInput = input("Nama jadwal")
        root.addView(schedNameInput)
        schedTimeInput = input("Jam HH:MM, mis. 08:00")
        root.addView(schedTimeInput)
        schedDaysInput = input("Hari: kosong=tiap hari, atau 1-7 Senin-Minggu pisah koma")
        root.addView(schedDaysInput)
        schedCmdInput = input("Perintah agent saat jadwal bunyi")
        root.addView(schedCmdInput)
        root.addView(button("Simpan jadwal") {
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
        root.addView(button("Hapus jadwal (nama di kotak di atas)") {
            val name = schedNameInput.text.toString().trim()
            val arr = DataStore.schedules(this); val out = JSONArray()
            for (i in 0 until arr.length()) {
                val it2 = arr.getJSONObject(i)
                if (it2.optString("name") == name) Scheduler.cancelOne(this, it2.optInt("id"))
                else out.put(it2)
            }
            DataStore.saveSchedules(this, out); refresh()
        })

        root.addView(title("Pemicu notifikasi"))
        triggersSwitch = Switch(this).apply {
            text = "Aktifkan pemicu notifikasi"
            isChecked = DataStore.triggersEnabled(this@MainActivity)
            setOnCheckedChangeListener { _, checked ->
                DataStore.setTriggersEnabled(this@MainActivity, checked)
                Store.audit(this@MainActivity, "pemicu notifikasi " + if (checked) "AKTIF" else "mati")
            }
        }
        root.addView(triggersSwitch)
        root.addView(TextView(this).apply {
            text = "Butuh izin listener notifikasi di atas. Aturan cocok -> perintah agent " +
                "jalan hanya bila sesi aktif. {title} {text} {package} bisa dipakai di perintah. " +
                "Aplikasi keuangan tidak pernah memicu."
        })
        triggersView = TextView(this)
        root.addView(triggersView)
        trigNameInput = input("Nama pemicu"); root.addView(trigNameInput)
        trigPkgInput = input("Package aplikasi (kosong = semua)"); root.addView(trigPkgInput)
        trigKeywordInput = input("Kata kunci di notifikasi (kosong = semua)"); root.addView(trigKeywordInput)
        trigCmdInput = input("Perintah agent saat cocok"); root.addView(trigCmdInput)
        root.addView(button("Simpan pemicu") {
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
        root.addView(button("Hapus pemicu (nama di kotak di atas)") {
            val name = trigNameInput.text.toString().trim()
            val arr = DataStore.triggers(this); val out = JSONArray()
            for (i in 0 until arr.length()) {
                val r = arr.getJSONObject(i)
                if (r.optString("name") != name) out.put(r)
            }
            DataStore.saveTriggers(this, out); refresh()
        })

        root.addView(title("Memori per aplikasi"))
        memoryView = TextView(this)
        root.addView(memoryView)
        memoryPkgInput = input("Package untuk dihapus memorinya")
        root.addView(memoryPkgInput)
        root.addView(button("Hapus memori package di atas") {
            val pkg = memoryPkgInput.text.toString().trim()
            val mem = DataStore.appMemory(this); mem.remove(pkg)
            DataStore.saveAppMemory(this, mem); refresh()
        })
        root.addView(button("Hapus semua memori") {
            DataStore.saveAppMemory(this, JSONObject()); refresh()
        })

        root.addView(title("Dashboard pemakaian"))
        root.addView(DashboardChartView(this))
        dashboardView = TextView(this).apply { textSize = 13f }
        root.addView(dashboardView)

        root.addView(title("Update dari GitHub Releases"))
        root.addView(TextView(this).apply {
            text = "Versi terpasang: ${Updater.currentVersion(this@MainActivity)} — semua fitur gratis " +
                "untuk semua pengguna. Isi repo GitHub pemilik (owner/repo) untuk cek " +
                "update; kosong = nonaktif. APK update diverifikasi tanda tangannya " +
                "sama dengan aplikasi ini sebelum ditawarkan install."
        })
        repoInput = input("owner/repo, mis. ravinda/musefullcontrolhp", DataStore.githubRepo(this))
        root.addView(repoInput)
        updateView = TextView(this)
        root.addView(updateView)
        root.addView(button("Simpan repo + cek update") {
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

        root.addView(title("Log audit"))
        CrashLog.lastCrashSummary(this)?.let { crash ->
            root.addView(TextView(this).apply {
                text = "⚠ Crash terakhir tercatat (file crash.log di folder " +
                    "Android/data/id.ravinda.musefullcontrolhp/files):\n$crash"
                textSize = 11f; setTextIsSelectable(true)
            })
        }
        auditView = TextView(this).apply { textSize = 11f; setTextIsSelectable(true) }
        root.addView(auditView)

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
        statusView.text = buildString {
            appendLine("Aksesibilitas: " + if (ControlService.instance != null) "AKTIF" else "belum aktif")
            appendLine("Notifikasi listener: " + if (NotifService.instance != null) "AKTIF" else "belum aktif (opsional)")
            appendLine("Overlay dialog: " + if (overlay) "AKTIF" else "belum aktif")
            appendLine(
                "Shizuku: " + when {
                    !ShellClient.binderAlive() -> "tidak berjalan"
                    ShellClient.permissionGranted() -> "berjalan, izin diberikan (uid ${ShellClient.uid()})"
                    else -> "berjalan, izin belum diberikan"
                }
            )
            appendLine("Sesi: " + if (Session.checkAlive(this@MainActivity)) "AKTIF" else "nonaktif")
            appendLine("Agent: " + if (Agent.running) "sedang bekerja" else "diam")
            appendLine("Model: " + Store.model(this@MainActivity).ifEmpty { "(belum diisi)" } +
                " @ " + Store.baseUrl(this@MainActivity))
            append("API key: " + if (Store.hasApiKey(this@MainActivity)) "tersimpan (Keystore)" else "belum diisi")
        }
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
