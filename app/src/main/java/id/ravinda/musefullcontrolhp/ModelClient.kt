package id.ravinda.musefullcontrolhp

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Klien API model OpenAI-compatible (chat completions + tool calling).
 * Endpoint, API key, dan nama model diatur pengguna di HP. Data layar hanya
 * dikirim ke endpoint pilihan pengguna itu.
 */
object ModelClient {

    data class Reply(
        val message: JSONObject,
        val promptTokens: Int,
        val completionTokens: Int,
        val modelUsed: String = ""
    )

    fun toolsJson(): JSONArray {
        fun tool(name: String, desc: String, props: JSONObject, required: List<String>): JSONObject =
            JSONObject().put("type", "function").put(
                "function", JSONObject()
                    .put("name", name)
                    .put("description", desc)
                    .put(
                        "parameters", JSONObject()
                            .put("type", "object")
                            .put("properties", props)
                            .put("required", JSONArray(required))
                    )
            )
        fun prop(type: String, desc: String) =
            JSONObject().put("type", type).put("description", desc)

        return JSONArray()
            .put(tool("status", "Keadaan HP: sesi, aplikasi aktif, allowlist, Shizuku.", JSONObject(), emptyList()))
            .put(tool("snap", "Baca teks layar aktif (pohon aksesibilitas ringkas beserta koordinat).", JSONObject(), emptyList()))
            .put(
                tool(
                    "tap", "Ketuk layar. Pakai text untuk mengetuk elemen berisi teks itu, atau x/y koordinat.",
                    JSONObject()
                        .put("text", prop("string", "teks elemen yang diketuk"))
                        .put("x", prop("integer", "koordinat x"))
                        .put("y", prop("integer", "koordinat y")),
                    emptyList()
                )
            )
            .put(
                tool(
                    "longpress", "Tekan lama elemen berisi teks atau koordinat.",
                    JSONObject()
                        .put("text", prop("string", "teks elemen"))
                        .put("x", prop("integer", "koordinat x"))
                        .put("y", prop("integer", "koordinat y")),
                    emptyList()
                )
            )
            .put(
                tool(
                    "swipe", "Geser dari (x1,y1) ke (x2,y2).",
                    JSONObject()
                        .put("x1", prop("integer", "x awal")).put("y1", prop("integer", "y awal"))
                        .put("x2", prop("integer", "x akhir")).put("y2", prop("integer", "y akhir"))
                        .put("ms", prop("integer", "durasi ms")),
                    listOf("x1", "y1", "x2", "y2")
                )
            )
            .put(
                tool(
                    "scroll", "Gulir layar ke arah dir (down = konten berikutnya).",
                    JSONObject().put("dir", prop("string", "up|down|left|right")),
                    listOf("dir")
                )
            )
            .put(
                tool(
                    "text", "Ketik teks ke field yang sedang fokus. Field password/PIN/OTP selalu ditolak sistem.",
                    JSONObject()
                        .put("value", prop("string", "teks yang diketik"))
                        .put("submit", prop("boolean", "tekan Enter setelahnya")),
                    listOf("value")
                )
            )
            .put(
                tool(
                    "open", "Buka aplikasi berdasarkan package name. Hanya aplikasi allowlist.",
                    JSONObject().put("package", prop("string", "package name, mis. com.whatsapp")),
                    listOf("package")
                )
            )
            .put(tool("apps", "Daftar aplikasi terinstal yang bisa dibuka, beserta status allowlist.", JSONObject(), emptyList()))
            .put(
                tool(
                    "global", "Aksi global: back, home, recents, notifications, quicksettings, lock.",
                    JSONObject().put("action", prop("string", "back|home|recents|notifications|quicksettings|lock")),
                    listOf("action")
                )
            )
            .put(tool("screenshot", "Ambil screenshot bila tersedia (Android 10 butuh shell Shizuku aktif).", JSONObject(), emptyList()))
            .put(tool("notifications", "Notifikasi terakhir yang masuk (aplikasi keuangan disaring).", JSONObject(), emptyList()))
            .put(
                tool(
                    "shell", "Jalankan perintah shell via Shizuku. Hanya bila shell channel aktif; pengguna mengonfirmasi tiap perintah di HP.",
                    JSONObject()
                        .put("cmd", prop("string", "perintah shell"))
                        .put("timeoutSec", prop("integer", "timeout detik, maks 60")),
                    listOf("cmd")
                )
            )
            .put(tool("file_list", "Daftar file di folder izin musefullcontrolhp (Download/musefullcontrolhp, Documents/musefullcontrolhp, folder aplikasi).", JSONObject().put("path", prop("string", "path relatif/absolut di folder izin, kosong=root")), emptyList()))
            .put(tool("file_read", "Baca file teks (maks 512 KB) dari folder izin.", JSONObject().put("path", prop("string", "path file")), listOf("path")))
            .put(tool("file_write", "Tulis/tambah file teks di folder izin.", JSONObject().put("path", prop("string", "path file")).put("content", prop("string", "isi teks")).put("append", prop("boolean", "tambah di akhir, bukan timpa")), listOf("path", "content")))
            .put(tool("file_download", "Unduh file dari URL ke folder izin.", JSONObject().put("url", prop("string", "URL http/https")).put("path", prop("string", "path tujuan di folder izin")), listOf("url", "path")))
            .put(tool("file_open", "Buka dokumen dari folder izin dengan aplikasi penampil.", JSONObject().put("path", prop("string", "path file")), listOf("path")))
            .put(tool("clipboard_get", "Baca teks clipboard saat ini.", JSONObject(), emptyList()))
            .put(tool("clipboard_set", "Isi clipboard dengan teks.", JSONObject().put("text", prop("string", "teks")), listOf("text")))
            .put(tool("intent", "Buka intent/deep link spesifik. Package tujuan tetap kena allowlist + blokir keuangan.", JSONObject().put("uri", prop("string", "deep link, mis. https://wa.me/62812... atau skema aplikasi")).put("package", prop("string", "package tujuan bila tahu")), listOf("uri")))
            .put(tool("memory_get", "Baca catatan memori lokal untuk satu package aplikasi.", JSONObject().put("package", prop("string", "package name")), listOf("package")))
            .put(tool("memory_set", "Simpan catatan memori lokal untuk satu package (cara pakai/preferensi).", JSONObject().put("package", prop("string", "package name")).put("note", prop("string", "catatan singkat, kosong=hapus")), listOf("package", "note")))
            .put(tool("memory_list", "Daftar semua catatan memori per aplikasi.", JSONObject(), emptyList()))
            .put(
                tool(
                    "wait", "Tunggu beberapa detik agar aplikasi selesai memuat.",
                    JSONObject().put("seconds", prop("integer", "1-30")),
                    listOf("seconds")
                )
            )
            .put(
                tool(
                    "finish", "Selesaikan tugas dan laporkan hasil akhir ke pengguna.",
                    JSONObject().put("summary", prop("string", "ringkasan hasil untuk pengguna")),
                    listOf("summary")
                )
            )
    }

    fun chat(ctx: Context, messages: JSONArray, modelOverride: String? = null): Reply {
        val base = Store.baseUrl(ctx)
        val key = Store.apiKey(ctx) ?: throw IllegalStateException("API key belum diisi di pengaturan")
        val model = (modelOverride ?: Store.model(ctx)).trim()
        if (model.isEmpty()) throw IllegalStateException("Nama model belum diisi di pengaturan")
        val body = JSONObject()
            .put("model", model)
            .put("messages", messages)
            .put("tools", toolsJson())
            .put("tool_choice", "auto")
            .put("temperature", 0.2)
        val conn = URL("$base/chat/completions").openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.connectTimeout = 30000
        conn.readTimeout = 180000
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/json")
        conn.setRequestProperty("Authorization", "Bearer $key")
        conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
            ?.bufferedReader()?.readText().orEmpty()
        if (code !in 200..299) {
            throw IllegalStateException("API model HTTP $code: ${text.take(300)}")
        }
        val json = JSONObject(text)
        val message = json.getJSONArray("choices").getJSONObject(0).getJSONObject("message")
        val usage = json.optJSONObject("usage")
        return Reply(
            message,
            usage?.optInt("prompt_tokens", 0) ?: 0,
            usage?.optInt("completion_tokens", 0) ?: 0,
            model
        )
    }
}
