package com.kelasyar.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale

/** One class. [days] use Calendar.DAY_OF_WEEK values. Times are "HH:mm". [end] is "" when not set. */
data class ClassItem(
    val id: String,
    var name: String,
    var url: String,
    var days: List<Int>,
    var start: String,
    var end: String,
    var lead: Int,
    var retry: Boolean,
    var idSel: String,
    var btnSel: String
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("url", url)
        put("days", JSONArray(days))
        put("start", start)
        put("end", end)
        put("lead", lead)
        put("retry", retry)
        put("idSel", idSel)
        put("btnSel", btnSel)
    }

    companion object {
        fun fromJson(o: JSONObject): ClassItem {
            val d = o.optJSONArray("days") ?: JSONArray()
            return ClassItem(
                id = o.getString("id"),
                name = o.optString("name"),
                url = o.optString("url"),
                days = (0 until d.length()).map { d.getInt(it) },
                start = o.optString("start", "08:00"),
                end = o.optString("end", ""),
                lead = o.optInt("lead", 0),
                retry = o.optBoolean("retry", true),
                idSel = o.optString("idSel", ""),
                btnSel = o.optString("btnSel", "")
            )
        }
    }
}

object Times {
    const val DAY = 24L * 3600 * 1000
    private const val HOUR = 3600L * 1000

    fun parse(hhmm: String): Pair<Int, Int> {
        val p = hhmm.split(":")
        return Pair(p.getOrNull(0)?.toIntOrNull() ?: 0, p.getOrNull(1)?.toIntOrNull() ?: 0)
    }

    fun at(day: Calendar, hhmm: String): Calendar {
        val (h, m) = parse(hhmm)
        return (day.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, h)
            set(Calendar.MINUTE, m)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }

    private fun dayAt(nowMs: Long, offsetDays: Int): Calendar =
        Calendar.getInstance().apply {
            timeInMillis = nowMs
            add(Calendar.DAY_OF_YEAR, offsetDays)
        }

    /** (start, end?) of the session that belongs to [day], or null when the class does not meet that day. */
    private fun sessionOn(c: ClassItem, day: Calendar): Pair<Long, Long?>? {
        if (!c.days.contains(day.get(Calendar.DAY_OF_WEEK))) return null
        val s = at(day, c.start).timeInMillis
        var e: Long? = null
        if (c.end.isNotBlank()) {
            var x = at(day, c.end).timeInMillis
            if (x <= s) x += DAY // crosses midnight
            e = x
        }
        return Pair(s, e)
    }

    /** Session running now as (start, end). A class without an end time counts as one hour. */
    fun liveSession(c: ClassItem, nowMs: Long): Pair<Long, Long>? {
        for (back in intArrayOf(1, 0)) {
            val s = sessionOn(c, dayAt(nowMs, -back)) ?: continue
            val end = s.second ?: (s.first + HOUR)
            if (nowMs >= s.first && nowMs < end) return Pair(s.first, end)
        }
        return null
    }

    /** Start of the next session after [nowMs], or null. */
    fun nextStart(c: ClassItem, nowMs: Long): Long? {
        for (i in 0..7) {
            val s = sessionOn(c, dayAt(nowMs, i)) ?: continue
            if (s.first > nowMs) return s.first
        }
        return null
    }

    /** Timer for the class screen: (true, msLeft) with an end time, (false, msElapsed) without one. */
    fun timerInfo(c: ClassItem, nowMs: Long): Pair<Boolean, Long>? {
        for (back in intArrayOf(1, 0)) {
            val s = sessionOn(c, dayAt(nowMs, -back)) ?: continue
            val e = s.second
            if (e != null) {
                if (nowMs >= s.first - 30 * 60_000L && nowMs < e) return Pair(true, e - nowMs)
            } else if (nowMs >= s.first && nowMs - s.first < 6 * HOUR) {
                return Pair(false, nowMs - s.first)
            }
        }
        return null
    }
}

object Fmt {
    fun isFa(c: Context): Boolean = c.resources.configuration.locales.get(0).language == "fa"

    /** Persian digits when the app language is Persian. */
    fun digits(c: Context, s: String): String =
        if (!isFa(c)) s else s.map { if (it in '0'..'9') '۰' + (it - '0') else it }.joinToString("")

    /** Persian / Arabic-Indic digits typed on a Persian keyboard -> ASCII digits. */
    fun latin(s: String): String = s.map {
        when (it) {
            in '۰'..'۹' -> '0' + (it - '۰')
            in '٠'..'٩' -> '0' + (it - '٠')
            else -> it
        }
    }.joinToString("")

    fun clock(ms: Long): String {
        val s = maxOf(0L, ms) / 1000
        val h = s / 3600
        val m = (s % 3600) / 60
        val x = s % 60
        return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, x)
        else String.format(Locale.US, "%02d:%02d", m, x)
    }
}
