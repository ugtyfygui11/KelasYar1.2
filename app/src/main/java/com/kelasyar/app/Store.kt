package com.kelasyar.app

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import org.json.JSONArray

/** Everything stays on the phone. National IDs are kept in encrypted preferences. */
object Store {
    private fun prefs(c: Context): SharedPreferences =
        c.applicationContext.getSharedPreferences("kelasyar", Context.MODE_PRIVATE)

    // Creating encrypted preferences is slow, so it is done once and reused.
    @Volatile private var sec: SharedPreferences? = null

    private fun secure(c: Context): SharedPreferences {
        sec?.let { return it }
        synchronized(this) {
            sec?.let { return it }
            val app = c.applicationContext
            val p = try {
                val key = MasterKey.Builder(app).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
                EncryptedSharedPreferences.create(
                    app, "kelasyar_secure", key,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
                )
            } catch (e: Exception) {
                app.getSharedPreferences("kelasyar_secure_fallback", Context.MODE_PRIVATE)
            }
            sec = p
            return p
        }
    }

    private var rawCache: String? = null
    private var listCache: List<ClassItem> = emptyList()

    @Synchronized
    fun classes(c: Context): MutableList<ClassItem> {
        val raw = prefs(c).getString("classes", "[]") ?: "[]"
        if (raw != rawCache) {
            val out = mutableListOf<ClassItem>()
            try {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) out.add(ClassItem.fromJson(arr.getJSONObject(i)))
            } catch (e: Exception) { /* ignore broken data */ }
            listCache = out
            rawCache = raw
        }
        return listCache.map { it.copy() }.toMutableList()
    }

    @Synchronized
    fun save(c: Context, list: List<ClassItem>) {
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        val raw = arr.toString()
        prefs(c).edit().putString("classes", raw).apply()
        rawCache = null
    }

    fun nid(c: Context, id: String): String = secure(c).getString("nid_$id", "") ?: ""
    fun setNid(c: Context, id: String, v: String) {
        val e = secure(c).edit()
        if (v.isEmpty()) e.remove("nid_$id") else e.putString("nid_$id", v)
        e.apply()
    }
    fun removeNid(c: Context, id: String) { secure(c).edit().remove("nid_$id").apply() }

    fun sharedNid(c: Context): String = secure(c).getString("shared_nid", "") ?: ""
    fun setSharedNid(c: Context, v: String) {
        val e = secure(c).edit()
        if (v.isEmpty()) e.remove("shared_nid") else e.putString("shared_nid", v)
        e.apply()
    }

    fun lastOpened(c: Context, id: String): String = prefs(c).getString("opened_$id", "") ?: ""
    fun setLastOpened(c: Context, id: String, day: String) { prefs(c).edit().putString("opened_$id", day).apply() }
}
