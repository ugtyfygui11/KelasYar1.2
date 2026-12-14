package com.kelasyar.app

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate

/** App settings (not secrets). Reads are cheap: SharedPreferences are cached in memory. */
object Prefs {
    private fun p(c: Context) = c.applicationContext.getSharedPreferences("kelasyar_settings", Context.MODE_PRIVATE)

    fun bool(c: Context, k: String, def: Boolean) = p(c).getBoolean(k, def)
    fun setBool(c: Context, k: String, v: Boolean) { p(c).edit().putBoolean(k, v).apply() }
    fun int(c: Context, k: String, def: Int) = p(c).getInt(k, def)
    fun setInt(c: Context, k: String, v: Int) { p(c).edit().putInt(k, v).apply() }

    // appearance
    fun themeMode(c: Context) = int(c, "theme_mode", 0) // 0 system, 1 light, 2 dark
    fun accent(c: Context) = int(c, "accent", 0)
    fun lang(c: Context): String = p(c).getString("lang", "system") ?: "system"
    fun setLang(c: Context, v: String) { p(c).edit().putString("lang", v).apply() }

    fun applyNight(c: Context) {
        AppCompatDelegate.setDefaultNightMode(
            when (themeMode(c)) {
                1 -> AppCompatDelegate.MODE_NIGHT_NO
                2 -> AppCompatDelegate.MODE_NIGHT_YES
                else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            }
        )
    }

    fun themeRes(c: Context): Int = when (accent(c)) {
        1 -> R.style.Theme_KelasYar_Blue
        2 -> R.style.Theme_KelasYar_Purple
        3 -> R.style.Theme_KelasYar_Orange
        4 -> R.style.Theme_KelasYar_Rose
        else -> R.style.Theme_KelasYar
    }

    // class screen
    fun fullscreen(c: Context) = bool(c, "fullscreen", true)
    fun keepOn(c: Context) = bool(c, "keep_on", true)
    fun camMic(c: Context) = bool(c, "cam_mic", true)
    fun desktop(c: Context) = bool(c, "desktop", false)
    fun orient(c: Context) = int(c, "orient", 0) // 0 auto, 1 portrait, 2 landscape
    fun timerColor(c: Context) = int(c, "timer_color", 0) // 0 white, 1 yellow, 2 black
    fun retryMinutes(c: Context) = int(c, "retry_min", 30)

    // notifications
    fun vibrate(c: Context) = bool(c, "vibrate", true)
}

object Lang {
    /** Change the app language. "system" follows the phone. Activities are recreated automatically. */
    fun set(c: Context, code: String) {
        Prefs.setLang(c, code)
        val list = if (code == "system") androidx.core.os.LocaleListCompat.getEmptyLocaleList()
        else androidx.core.os.LocaleListCompat.forLanguageTags(code)
        AppCompatDelegate.setApplicationLocales(list)
    }

    /** Context with the chosen language, for strings used outside an Activity (notifications). */
    fun wrap(c: Context): Context {
        val code = Prefs.lang(c)
        if (code == "system") return c
        val cfg = android.content.res.Configuration(c.resources.configuration)
        cfg.setLocale(java.util.Locale(code))
        return c.createConfigurationContext(cfg)
    }
}
