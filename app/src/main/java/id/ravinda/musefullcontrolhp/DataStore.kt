package id.ravinda.musefullcontrolhp

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Penyimpanan fitur tambahan: resep, jadwal, pemicu notifikasi, memori per
 * aplikasi, riwayat pemakaian, model cadangan/murah, repo update. Semua lokal di HP (SharedPreferences JSON), tidak dikirim
 * ke mana pun kecuali konteks yang memang perlu ke model pilihan pengguna.
 */
object DataStore {
    private fun prefs(ctx: Context) =
        ctx.getSharedPreferences("mfch", Context.MODE_PRIVATE)

    private fun getJsonArray(ctx: Context, key: String): JSONArray = try {
        JSONArray(prefs(ctx).getString(key, "[]") ?: "[]")
    } catch (_: Exception) { JSONArray() }

    private fun putJsonArray(ctx: Context, key: String, arr: JSONArray) =
        prefs(ctx).edit().putString(key, arr.toString()).apply()

    private fun getJsonObject(ctx: Context, key: String): JSONObject = try {
        JSONObject(prefs(ctx).getString(key, "{}") ?: "{}")
    } catch (_: Exception) { JSONObject() }

    private fun putJsonObject(ctx: Context, key: String, obj: JSONObject) =
        prefs(ctx).edit().putString(key, obj.toString()).apply()

    // ---------- model cadangan / murah / routing ----------
    fun backupModel(ctx: Context) = prefs(ctx).getString("modelBackup", "")?.trim() ?: ""
    fun cheapModel(ctx: Context) = prefs(ctx).getString("modelCheap", "")?.trim() ?: ""
    fun routingEnabled(ctx: Context) = prefs(ctx).getBoolean("routingCheap", false)
    fun setExtraModels(ctx: Context, backup: String, cheap: String, routing: Boolean) =
        prefs(ctx).edit().putString("modelBackup", backup.trim())
            .putString("modelCheap", cheap.trim())
            .putBoolean("routingCheap", routing).apply()

    /** Harga per model: map nama model -> [inUsd, outUsd] per 1jt token. */
    fun modelPrices(ctx: Context): JSONObject = getJsonObject(ctx, "modelPrices")
    fun setModelPrice(ctx: Context, model: String, inUsd: Double, outUsd: Double) {
        if (model.isBlank()) return
        val o = modelPrices(ctx)
        o.put(model, JSONArray(listOf(inUsd, outUsd)))
        putJsonObject(ctx, "modelPrices", o)
    }
    fun priceFor(ctx: Context, model: String): Pair<Double, Double> {
        val arr = modelPrices(ctx).optJSONArray(model)
        if (arr != null) return arr.optDouble(0, 0.0) to arr.optDouble(1, 0.0)
        if (model == Store.model(ctx)) return Store.priceIn(ctx) to Store.priceOut(ctx)
        return 0.0 to 0.0
    }

    // ---------- resep / makro ----------
    fun recipes(ctx: Context): JSONArray = getJsonArray(ctx, "recipes")
    fun saveRecipes(ctx: Context, arr: JSONArray) = putJsonArray(ctx, "recipes", arr)

    // ---------- jadwal ----------
    fun schedules(ctx: Context): JSONArray = getJsonArray(ctx, "schedules")
    fun saveSchedules(ctx: Context, arr: JSONArray) = putJsonArray(ctx, "schedules", arr)

    // ---------- pemicu notifikasi ----------
    fun triggers(ctx: Context): JSONArray = getJsonArray(ctx, "triggers")
    fun saveTriggers(ctx: Context, arr: JSONArray) = putJsonArray(ctx, "triggers", arr)
    fun triggersEnabled(ctx: Context) = prefs(ctx).getBoolean("triggersEnabled", false)
    fun setTriggersEnabled(ctx: Context, v: Boolean) =
        prefs(ctx).edit().putBoolean("triggersEnabled", v).apply()

    // ---------- memori per aplikasi ----------
    fun appMemory(ctx: Context): JSONObject = getJsonObject(ctx, "appMemory")
    fun saveAppMemory(ctx: Context, obj: JSONObject) = putJsonObject(ctx, "appMemory", obj)
    fun memoryFor(ctx: Context, pkg: String): String =
        appMemory(ctx).optString(pkg, "")

    // ---------- riwayat pemakaian ----------
    fun usage(ctx: Context): JSONArray = getJsonArray(ctx, "usage")
    fun recordUsage(
        ctx: Context, task: String, source: String, models: String,
        inTok: Int, outTok: Int, costUsd: Double, steps: Int,
        success: Boolean, durationMs: Long
    ) {
        val arr = usage(ctx)
        arr.put(JSONObject().apply {
            put("ts", System.currentTimeMillis())
            put("task", task.take(160)); put("source", source)
            put("models", models); put("inTok", inTok); put("outTok", outTok)
            put("costUsd", costUsd); put("steps", steps)
            put("success", success); put("durationMs", durationMs)
        })
        while (arr.length() > 500) arr.remove(0)
        putJsonArray(ctx, "usage", arr)
    }

    // ---------- update GitHub ----------
    fun githubRepo(ctx: Context) = prefs(ctx).getString("githubRepo", "")?.trim() ?: ""
    fun setGithubRepo(ctx: Context, repo: String) =
        prefs(ctx).edit().putString("githubRepo", repo.trim().trim('/')).apply()
}
