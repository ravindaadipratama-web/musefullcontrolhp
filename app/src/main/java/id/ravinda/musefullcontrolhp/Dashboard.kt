package id.ravinda.musefullcontrolhp

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View
import org.json.JSONArray
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/** Ringkasan + grafik batang sederhana pemakaian 7 hari terakhir. */
object Dashboard {

    data class Day(val label: String, val tasks: Int, val costUsd: Double, val tokens: Int)

    fun last7Days(ctx: Context): List<Day> {
        val usage = DataStore.usage(ctx)
        val fmt = SimpleDateFormat("EEE", Locale("id", "ID"))
        val days = mutableListOf<Day>()
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
        cal.add(Calendar.DAY_OF_YEAR, -6)
        repeat(7) {
            val start = cal.timeInMillis
            val end = start + 24L * 3600 * 1000
            var tasks = 0; var cost = 0.0; var tokens = 0
            for (i in 0 until usage.length()) {
                val u = usage.getJSONObject(i)
                val ts = u.optLong("ts")
                if (ts in start until end) {
                    tasks++; cost += u.optDouble("costUsd")
                    tokens += u.optInt("inTok") + u.optInt("outTok")
                }
            }
            days.add(Day(fmt.format(cal.time), tasks, cost, tokens))
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return days
    }

    fun summaryText(ctx: Context): String {
        val usage: JSONArray = DataStore.usage(ctx)
        if (usage.length() == 0) return "(belum ada riwayat tugas)"
        var ok = 0; var inTok = 0; var outTok = 0; var cost = 0.0
        val perModel = HashMap<String, Double>()
        for (i in 0 until usage.length()) {
            val u = usage.getJSONObject(i)
            if (u.optBoolean("success")) ok++
            inTok += u.optInt("inTok"); outTok += u.optInt("outTok")
            cost += u.optDouble("costUsd")
            val m = u.optString("models", "?")
            perModel[m] = (perModel[m] ?: 0.0) + u.optDouble("costUsd")
        }
        val rate = if (usage.length() > 0) ok * 100 / usage.length() else 0
        return buildString {
            appendLine("Total tugas tercatat: ${usage.length()} (berhasil $ok, $rate%)")
            appendLine("Token: masuk $inTok, keluar $outTok")
            appendLine("Perkiraan biaya total: \$${"%.4f".format(cost)}")
            perModel.entries.sortedByDescending { it.value }.forEach {
                appendLine("  ${it.key}: \$${"%.4f".format(it.value)}")
            }
            appendLine("— 10 tugas terakhir —")
            val fmt = SimpleDateFormat("dd/MM HH:mm", Locale.US)
            for (i in maxOf(0, usage.length() - 10) until usage.length()) {
                val u = usage.getJSONObject(i)
                appendLine(
                    "${fmt.format(java.util.Date(u.optLong("ts")))} " +
                        (if (u.optBoolean("success")) "✅" else "❌") +
                        " [${u.optString("source")}] ${u.optString("task").take(60)}" +
                        " (${u.optInt("steps")} langkah, \$${"%.4f".format(u.optDouble("costUsd"))})"
                )
            }
        }.trimEnd()
    }
}

class DashboardChartView(ctx: Context) : View(ctx) {
    private val barPaint = Paint().apply { color = Color.parseColor("#6D28D9") }
    private val textPaint = Paint().apply {
        color = Color.parseColor("#555560"); textSize = 28f; isAntiAlias = true
    }

    override fun onMeasure(w: Int, h: Int) {
        setMeasuredDimension(
            MeasureSpec.getSize(w),
            (150 * resources.displayMetrics.density).toInt()
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        try { drawChart(canvas) } catch (_: Throwable) {}
    }

    private fun drawChart(canvas: Canvas) {
        val days = Dashboard.last7Days(context)
        val maxCost = days.maxOfOrNull { it.costUsd } ?: 0.0
        val maxTasks = days.maxOfOrNull { it.tasks } ?: 0
        val slot = width / 7f
        val base = height - 40f
        days.forEachIndexed { i, d ->
            val frac = when {
                maxCost > 0 -> (d.costUsd / maxCost).toFloat()
                maxTasks > 0 -> d.tasks.toFloat() / maxTasks
                else -> 0f
            }
            val barH = frac * (height - 90f)
            val left = i * slot + slot * 0.2f
            val right = (i + 1) * slot - slot * 0.2f
            if (barH > 0) canvas.drawRect(left, base - barH, right, base, barPaint)
            canvas.drawText(d.label, left, height - 8f, textPaint)
            if (d.tasks > 0) canvas.drawText("${d.tasks}", left, base - barH - 8f, textPaint)
        }
    }
}
