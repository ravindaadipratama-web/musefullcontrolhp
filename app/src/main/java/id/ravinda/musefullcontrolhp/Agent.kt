package id.ravinda.musefullcontrolhp

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import kotlin.concurrent.thread

/**
 * Loop agent mandiri di HP: perintah pengguna -> model (API pilihan pengguna)
 * -> tool lokal (Executor, semua pengaman berlaku) -> hasil tool -> model,
 * sampai model memanggil finish atau pengguna menekan Stop. Tanpa batas langkah.
 */
object Agent {

    @Volatile var running: Boolean = false
        private set
    @Volatile private var stopRequested: Boolean = false

    fun stop() {
        stopRequested = true
    }

    private fun systemPrompt(ctx: Context): String {
        val mem = DataStore.appMemory(ctx)
        val memText = if (mem.length() == 0) "" else buildString {
            append("\nCatatan memori per aplikasi (dari tugas sebelumnya):\n")
            val keys = mem.keys(); var n = 0
            while (keys.hasNext() && n < 20) {
                val k = keys.next()
                append("- $k: ${mem.optString(k).take(300)}\n"); n++
            }
        }
        return """

        Kamu adalah musefullcontrolhp, agent yang mengontrol HP Android nganggur milik pengguna
        lewat tool yang tersedia. Bahasa pengguna: Bahasa Indonesia santai.

        Aturan:
        - Mulai dengan snap untuk melihat layar, atau status/apps bila perlu.
        - Hanya aplikasi di allowlist yang boleh dioperasikan. Aplikasi keuangan dan layar
          kunci diblokir sistem; jangan coba mengakali penolakan tool.
        - Jangan pernah meminta atau mengetik password, PIN, atau OTP.
        - Aksi sensitif (kirim, bayar, hapus, transfer) akan meminta konfirmasi pengguna di HP.
        - Setelah tiap aksi yang mengubah layar, snap lagi untuk memverifikasi.
        - Bila elemen tidak terlihat, scroll atau tunggu (wait), jangan menebak koordinat liar.
        - Selesaikan dengan tool finish berisi ringkasan jujur: yang berhasil, yang gagal, alasannya.
        - Hemat langkah dan token: snap seperlunya, jangan panggil apps berulang-ulang.
        - File hanya di folder izin (file_list menunjukkan root-nya).
        - Simpan cara pakai aplikasi yang kamu pelajari lewat memory_set.
        $memText
        """.trimIndent()
    }

    private fun looksSimple(task: String): Boolean {
        if (task.length > 90) return false
        val complex = listOf("lalu", "kemudian", "setelah itu", "bandingkan",
            "analisis", "semua", "daftar", "cari dan", "buatkan laporan")
        return complex.none { task.lowercase().contains(it) }
    }

    private fun pruneOldImages(messages: JSONArray) {
        for (i in 0 until messages.length()) {
            val m = messages.optJSONObject(i) ?: continue
            val content = m.optJSONArray("content") ?: continue
            for (j in 0 until content.length()) {
                val part = content.optJSONObject(j) ?: continue
                if (part.optString("type") == "image_url") {
                    content.put(j, JSONObject().put("type", "text")
                        .put("text", "(screenshot lama dihapus dari konteks)"))
                }
            }
        }
    }

    fun runTask(ctx: Context, task: String, source: String = "manual", log: (String) -> Unit) {
        if (running) {
            log("Agent masih bekerja. Tekan Stop dulu bila mau tugas baru.")
            return
        }
        running = true
        stopRequested = false
        thread(name = "mfch-agent") {
            val startedAt = System.currentTimeMillis()
            var promptTokens = 0
            var completionTokens = 0
            var costUsd = 0.0
            var stepCount = 0
            var success = false
            val modelsUsed = LinkedHashSet<String>()
            try {
                if (!Session.checkAlive(ctx)) {
                    log("Sesi belum aktif. Nyalakan saklar sesi dulu.")
                    return@thread
                }
                Store.audit(ctx, "TUGAS [$source]: ${task.take(200)}")
                log("▶ Tugas: $task")
                val messages = JSONArray()
                    .put(JSONObject().put("role", "system").put("content", systemPrompt(ctx)))
                    .put(JSONObject().put("role", "user").put("content", task))
                var step = 0
                val mainModel = Store.model(ctx)
                val backupModel = DataStore.backupModel(ctx)
                val cheapModel = DataStore.cheapModel(ctx)
                var activeModel = if (DataStore.routingEnabled(ctx) &&
                    cheapModel.isNotEmpty() && looksSimple(task)) {
                    log("🧭 Routing: tugas sederhana, pakai model murah $cheapModel")
                    cheapModel
                } else mainModel
                // Tanpa batas langkah: jalan sampai finish, Stop pengguna,
                // sesi mati, atau model berhenti sendiri.
                while (true) {
                    if (stopRequested) {
                        log("⏹ Dihentikan pengguna.")
                        Store.audit(ctx, "tugas dihentikan pengguna di langkah $step")
                        break
                    }
                    if (!Session.checkAlive(ctx)) {
                        log("⏹ Sesi mati (layar terkunci/idle). Tugas berhenti.")
                        break
                    }
                    step++; stepCount = step
                    val reply = try {
                        ModelClient.chat(ctx, messages, activeModel)
                    } catch (e: Exception) {
                        if (backupModel.isNotEmpty() && backupModel != activeModel) {
                            log("⚠ Model $activeModel error (${e.message?.take(120)}). Pindah ke model cadangan $backupModel.")
                            Store.audit(ctx, "fallback model $activeModel -> $backupModel: ${e.message}")
                            activeModel = backupModel
                            ModelClient.chat(ctx, messages, activeModel)
                        } else throw e
                    }
                    promptTokens += reply.promptTokens
                    completionTokens += reply.completionTokens
                    modelsUsed.add(reply.modelUsed)
                    val (pi, po) = DataStore.priceFor(ctx, reply.modelUsed)
                    costUsd += reply.promptTokens / 1_000_000.0 * pi +
                        reply.completionTokens / 1_000_000.0 * po
                    val msg = reply.message
                    messages.put(msg)
                    val content = msg.optString("content", "").trim()
                    if (content.isNotEmpty() && content != "null") log("🤖 $content")
                    val toolCalls = msg.optJSONArray("tool_calls")
                    if (toolCalls == null || toolCalls.length() == 0) {
                        log("Selesai (model berhenti tanpa tool).")
                        success = true
                        break
                    }
                    var finished = false
                    for (i in 0 until toolCalls.length()) {
                        if (stopRequested) break
                        val call = toolCalls.getJSONObject(i)
                        val fn = call.getJSONObject("function")
                        val name = fn.getString("name")
                        val args = try {
                            JSONObject(fn.optString("arguments", "{}"))
                        } catch (_: Exception) {
                            JSONObject()
                        }
                        log("🔧 [langkah $step] $name ${args.toString().take(140)}")
                        var imageDataUri: String? = null
                        val resultText: String
                        if (name == "finish") {
                            log("✅ ${args.optString("summary", "Selesai.")}")
                            Store.audit(ctx, "tugas selesai: ${args.optString("summary", "").take(200)}")
                            finished = true
                            success = true
                            resultText = """{"ok":true}"""
                        } else if (name == "wait") {
                            val sec = args.optInt("seconds", 2).coerceIn(1, 30)
                            Thread.sleep(sec * 1000L)
                            resultText = """{"ok":true,"waitedSec":$sec}"""
                        } else {
                            resultText = try {
                                val data = Executor.runTool(ctx, name, args)
                                if (name == "screenshot") {
                                    val b64 = data.optString("jpegBase64", "")
                                    data.remove("jpegBase64")
                                    if (Store.visionEnabled(ctx) && b64.isNotEmpty()) {
                                        imageDataUri = "data:image/jpeg;base64,$b64"
                                        data.put("note", "gambar layar terlampir di pesan berikutnya")
                                    } else {
                                        data.put("note", "screenshot diambil tapi vision mati, gambar tidak dikirim ke model")
                                    }
                                }
                                JSONObject().put("ok", true).put("data", data).toString()
                            } catch (e: Exception) {
                                log("⚠ $name gagal: ${e.message}")
                                JSONObject().put("ok", false)
                                    .put("error", e.message ?: "gagal").toString()
                            }
                        }
                        messages.put(
                            JSONObject()
                                .put("role", "tool")
                                .put("tool_call_id", call.optString("id", "call_$i"))
                                .put("content", resultText.take(30000))
                        )
                        if (imageDataUri != null) {
                            pruneOldImages(messages)
                            messages.put(JSONObject().put("role", "user").put(
                                "content", JSONArray()
                                    .put(JSONObject().put("type", "text")
                                        .put("text", "Screenshot layar saat ini:"))
                                    .put(JSONObject().put("type", "image_url")
                                        .put("image_url", JSONObject().put("url", imageDataUri)))
                            ))
                        }
                        Session.touch()
                    }
                    if (finished) break
                    // Transparansi berjalan, bukan penghentian.
                    if (step % 10 == 0) {
                        log("🧾 Sementara: $step langkah, token masuk $promptTokens, keluar $completionTokens" +
                            costText(costUsd))
                    }
                }
            } catch (e: Exception) {
                log("❌ Error: ${e.message}")
                Store.audit(ctx, "tugas error: ${e.message}")
            } finally {
                if (promptTokens + completionTokens > 0) {
                    log("🧾 Token: masuk $promptTokens, keluar $completionTokens" +
                        costText(costUsd) +
                        if (modelsUsed.isNotEmpty()) " — model: ${modelsUsed.joinToString(", ")}" else "")
                }
                DataStore.recordUsage(ctx, task, source, modelsUsed.joinToString(","),
                    promptTokens, completionTokens, costUsd, stepCount, success,
                    System.currentTimeMillis() - startedAt)
                running = false
            }
        }
    }

    private fun costText(costUsd: Double): String =
        if (costUsd > 0) " — perkiraan biaya \$${"%.4f".format(costUsd)}"
        else " (isi harga per 1jt token di pengaturan untuk perkiraan biaya)"
}
