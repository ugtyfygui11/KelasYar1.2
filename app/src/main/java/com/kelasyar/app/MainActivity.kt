package com.kelasyar.app

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date

class MainActivity : BaseActivity() {
    private val h = Handler(Looper.getMainLooper())
    private var tab = 0
    private var classes: List<ClassItem> = emptyList()
    private var heroAction: (() -> Unit)? = null

    private lateinit var panels: List<View>
    private lateinit var nav: BottomNavigationView
    private lateinit var heroState: TextView
    private lateinit var heroName: TextView
    private lateinit var heroWhen: TextView
    private lateinit var heroCount: TextView
    private lateinit var btnHero: MaterialButton

    private val notifLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { renderSetup() }
    private val mediaLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { renderSetup() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        panels = listOf<View>(findViewById(R.id.panelHome), findViewById(R.id.panelClasses), findViewById(R.id.panelSettings))
        heroState = findViewById(R.id.heroState)
        heroName = findViewById(R.id.heroName)
        heroWhen = findViewById(R.id.heroWhen)
        heroCount = findViewById(R.id.heroCount)
        btnHero = findViewById(R.id.btnHero)
        btnHero.setOnClickListener { heroAction?.invoke() }

        nav = findViewById(R.id.nav)
        nav.setOnItemSelectedListener { item ->
            select(when (item.itemId) { R.id.nav_home -> 0; R.id.nav_classes -> 1; else -> 2 })
            true
        }
        tab = savedInstanceState?.getInt("tab") ?: 0
        nav.selectedItemId = when (tab) { 1 -> R.id.nav_classes; 2 -> R.id.nav_settings; else -> R.id.nav_home }

        findViewById<View>(R.id.btnAdd).setOnClickListener { startActivity(Intent(this, EditActivity::class.java)) }
        findViewById<View>(R.id.cardTelegram).setOnClickListener { openUrl(TELEGRAM) }
        findViewById<View>(R.id.cardYoutube).setOnClickListener { openUrl(YOUTUBE) }
        findViewById<View>(R.id.rowTelegram).setOnClickListener { openUrl(TELEGRAM) }
        findViewById<View>(R.id.rowYoutube).setOnClickListener { openUrl(YOUTUBE) }
        val ver = try { packageManager.getPackageInfo(packageName, 0).versionName } catch (e: Exception) { "1.2" }
        findViewById<TextView>(R.id.tvVersion).text = Fmt.digits(this, getString(R.string.version_fmt, ver))
        bindSettings()
        Scheduler.scheduleAll(this)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("tab", tab)
    }

    override fun onResume() {
        super.onResume()
        classes = Store.classes(this)
        renderSetup()
        renderClasses()
        renderToday()
        select(tab)
        h.removeCallbacks(tick)
        h.post(tick)
    }

    override fun onPause() {
        h.removeCallbacks(tick)
        super.onPause()
    }

    private val tick = object : Runnable {
        override fun run() {
            updateHero()
            h.postDelayed(this, 1000)
        }
    }

    private fun select(i: Int) {
        tab = i
        panels.forEachIndexed { idx, v -> v.visibility = if (idx == i) View.VISIBLE else View.GONE }
        if (i == 0) updateHero()
    }

    private fun openUrl(u: String) {
        try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u))) } catch (e: Exception) { /* no browser */ }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun isDark() = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    private fun locale() = resources.configuration.locales.get(0)

    // =============== HOME ===============
    private fun updateHero() {
        if (tab != 0) return
        val now = System.currentTimeMillis()
        var liveC: ClassItem? = null
        var liveStart = 0L
        var liveEnd = 0L
        var nextC: ClassItem? = null
        var nextT = Long.MAX_VALUE
        for (c in classes) {
            val s = Times.liveSession(c, now)
            if (s != null && (liveC == null || s.second < liveEnd)) { liveC = c; liveStart = s.first; liveEnd = s.second }
            val t = Times.nextStart(c, now)
            if (t != null && t < nextT) { nextT = t; nextC = c }
        }
        val lc = liveC
        val nc = nextC
        when {
            lc != null -> {
                heroState.setText(R.string.hero_live)
                heroName.text = lc.name
                val hhmm = SimpleDateFormat("HH:mm", locale())
                heroWhen.text = Fmt.digits(this,
                    if (lc.end.isNotBlank()) getString(R.string.hero_until, hhmm.format(Date(liveEnd)))
                    else getString(R.string.hero_started, hhmm.format(Date(liveStart))))
                val ms = if (lc.end.isNotBlank()) liveEnd - now else now - liveStart
                setCount(Fmt.clock(ms))
                btnHero.setText(R.string.open_class)
                heroAction = { openClass(lc) }
            }
            nc != null -> {
                heroState.setText(R.string.hero_next)
                heroName.text = nc.name
                heroWhen.text = Fmt.digits(this, SimpleDateFormat("EEEE  HH:mm", locale()).format(Date(nextT)))
                val rem = nextT - now
                val d = rem / Times.DAY
                setCount(if (d > 0) getString(R.string.count_days, d.toInt(), Fmt.clock(rem % Times.DAY)) else Fmt.clock(rem))
                btnHero.setText(R.string.open_now)
                heroAction = { openClass(nc) }
            }
            else -> {
                heroState.setText(R.string.hero_welcome)
                heroName.setText(R.string.no_classes)
                heroWhen.setText(R.string.no_classes_hint)
                heroCount.visibility = View.GONE
                btnHero.setText(R.string.add_class)
                heroAction = { startActivity(Intent(this, EditActivity::class.java)) }
            }
        }
    }

    private fun setCount(s: String) {
        heroCount.visibility = View.VISIBLE
        heroCount.text = Fmt.digits(this, s)
    }

    /** Header weekday + the list of classes that meet today. */
    private fun renderToday() {
        findViewById<TextView>(R.id.tvDate).text = SimpleDateFormat("EEEE", locale()).format(Date())
        val box = findViewById<LinearLayout>(R.id.todayList)
        box.removeAllViews()
        val now = System.currentTimeMillis()
        val today = Calendar.getInstance().get(Calendar.DAY_OF_WEEK)
        val todays = classes.filter { it.days.contains(today) }.sortedBy { it.start }
        findViewById<View>(R.id.todayEmpty).visibility = if (todays.isEmpty()) View.VISIBLE else View.GONE
        val hhmm = SimpleDateFormat("HH:mm", locale())
        for ((i, c) in todays.withIndex()) {
            val v = LayoutInflater.from(this).inflate(R.layout.item_today, box, false)
            v.findViewById<TextView>(R.id.tvTodayTime).text = Fmt.digits(this, c.start)
            v.findViewById<TextView>(R.id.tvTodayName).text = c.name
            val live = Times.liveSession(c, now)
            val state = v.findViewById<TextView>(R.id.tvTodayState)
            val startToday = Times.at(Calendar.getInstance(), c.start).timeInMillis
            var endToday = if (c.end.isNotBlank()) Times.at(Calendar.getInstance(), c.end).timeInMillis else startToday + 3600_000L
            if (endToday <= startToday) endToday += Times.DAY // crosses midnight
            when {
                live != null -> {
                    state.setText(R.string.hero_live)
                    state.setTextColor(resources.getColor(R.color.live, theme))
                    v.findViewById<View>(R.id.dotLive).visibility = View.VISIBLE
                }
                now >= endToday -> { state.setText(R.string.today_done); v.alpha = 0.55f }
                else -> state.text = Fmt.digits(this, getString(R.string.today_later, hhmm.format(Date(startToday))))
            }
            v.setOnClickListener { openClass(c) }
            box.addView(v)
            if (i < todays.size - 1) box.addView(View(this).apply {
                setBackgroundColor(com.google.android.material.color.MaterialColors.getColor(this, com.google.android.material.R.attr.colorOutlineVariant))
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1).apply { marginStart = dp(94); marginEnd = dp(16) }
            })
        }
    }

    private fun openClass(c: ClassItem) {
        startActivity(Intent(this, ClassActivity::class.java).putExtra("id", c.id))
    }

    // setup checklist: only what still needs fixing
    private fun renderSetup() {
        val box = findViewById<LinearLayout>(R.id.setupCard)
        box.removeAllViews()
        val rows = mutableListOf<Pair<Int, () -> Unit>>()
        fun addRow(label: Int, action: () -> Unit) { rows.add(Pair(label, action)) }

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) addRow(R.string.setup_notif) { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }

        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        if (!pm.isIgnoringBatteryOptimizations(packageName)) addRow(R.string.setup_battery) {
            try {
                startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
            } catch (e: Exception) { appSettings() }
        }

        if (Build.VERSION.SDK_INT >= 34) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (!nm.canUseFullScreenIntent()) addRow(R.string.setup_fsi) {
                try {
                    startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:$packageName")))
                } catch (e: Exception) { appSettings() }
            }
        }

        if (Prefs.camMic(this) &&
            (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED ||
                checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
        ) addRow(R.string.setup_cam) {
            mediaLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
        }

        if (rows.isEmpty()) { box.visibility = View.GONE; return }

        val card = MaterialCardView(this).apply {
            radius = dp(24).toFloat()
            cardElevation = 0f
            strokeWidth = 0
            setCardBackgroundColor(resources.getColor(R.color.warn_bg, theme))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { bottomMargin = dp(16) }
        }
        val ink = resources.getColor(R.color.warn_ink, theme)
        val inner = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(14), dp(16), dp(10)) }
        inner.addView(TextView(this).apply {
            setText(R.string.setup_title); textSize = 15f; setTextColor(ink)
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        })
        for ((label, action) in rows) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            row.addView(TextView(this).apply {
                setText(label); setTextColor(ink)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            row.addView(MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                setText(R.string.setup_fix)
                setOnClickListener { action() }
            })
            inner.addView(row)
        }
        inner.addView(TextView(this).apply {
            setText(R.string.setup_note); textSize = 12f; alpha = 0.8f; setTextColor(ink); setPadding(0, dp(8), 0, 0)
        })
        inner.addView(MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            setText(R.string.setup_open_settings)
            setOnClickListener { appSettings() }
        })
        card.addView(inner)
        box.addView(card)
        box.visibility = View.VISIBLE
    }

    private fun appSettings() {
        try { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) } catch (e: Exception) { /* ignore */ }
    }

    // =============== CLASSES ===============
    private fun dayLabel(d: Int): String = getString(when (d) {
        Calendar.SATURDAY -> R.string.day_sat
        Calendar.SUNDAY -> R.string.day_sun
        Calendar.MONDAY -> R.string.day_mon
        Calendar.TUESDAY -> R.string.day_tue
        Calendar.WEDNESDAY -> R.string.day_wed
        Calendar.THURSDAY -> R.string.day_thu
        else -> R.string.day_fri
    })

    private fun renderClasses() {
        val list = findViewById<LinearLayout>(R.id.list)
        list.removeAllViews()
        findViewById<View>(R.id.empty).visibility = if (classes.isEmpty()) View.VISIBLE else View.GONE
        val tvCount = findViewById<TextView>(R.id.tvCount)
        tvCount.visibility = if (classes.isEmpty()) View.GONE else View.VISIBLE
        tvCount.text = Fmt.digits(this,
            if (classes.size == 1) getString(R.string.classes_count_one) else getString(R.string.classes_count, classes.size))
        val order = listOf(Calendar.SATURDAY, Calendar.SUNDAY, Calendar.MONDAY, Calendar.TUESDAY, Calendar.WEDNESDAY, Calendar.THURSDAY, Calendar.FRIDAY)
        val fmt = SimpleDateFormat("EEE d MMM HH:mm", locale())
        for (c in classes) {
            val v = LayoutInflater.from(this).inflate(R.layout.item_class, list, false)
            v.findViewById<TextView>(R.id.tvName).text = c.name
            val days = order.filter { c.days.contains(it) }.joinToString(" · ") { dayLabel(it) }
            v.findViewById<TextView>(R.id.tvMeta).text = days
            v.findViewById<TextView>(R.id.tvTime).text = Fmt.digits(this, c.start)
            val tEnd = v.findViewById<TextView>(R.id.tvTimeEnd)
            tEnd.text = if (c.end.isBlank()) "" else Fmt.digits(this, "${getString(R.string.to)} ${c.end}")
            tEnd.visibility = if (c.end.isBlank()) View.GONE else View.VISIBLE
            val next = Scheduler.nextOpen(c)
            v.findViewById<TextView>(R.id.tvNext).text =
                if (next == null) "" else Fmt.digits(this, getString(R.string.next_at, fmt.format(Date(next))))
            val badges = mutableListOf<String>()
            if (Store.nid(this, c.id).isNotEmpty()) {
                badges.add(getString(R.string.badge_login))
                if (c.retry) badges.add(getString(R.string.badge_quick))
            }
            val tb = v.findViewById<TextView>(R.id.tvBadges)
            tb.text = badges.joinToString(" · ")
            tb.visibility = if (badges.isEmpty()) View.GONE else View.VISIBLE
            v.findViewById<View>(R.id.btnOpen).setOnClickListener { openClass(c) }
            v.findViewById<View>(R.id.btnEdit).setOnClickListener {
                startActivity(Intent(this, EditActivity::class.java).putExtra("id", c.id))
            }
            v.findViewById<View>(R.id.btnDelete).setOnClickListener {
                MaterialAlertDialogBuilder(this)
                    .setMessage(getString(R.string.delete_confirm, c.name))
                    .setNegativeButton(R.string.cancel, null)
                    .setPositiveButton(R.string.yes) { _, _ ->
                        val all = Store.classes(this)
                        all.removeAll { it.id == c.id }
                        Store.save(this, all)
                        Store.removeNid(this, c.id)
                        Scheduler.cancel(this, c.id)
                        classes = Store.classes(this)
                        renderClasses()
                        renderToday()
                    }
                    .show()
            }
            list.addView(v)
        }
    }

    // =============== SETTINGS ===============
    private fun chipsRow(box: LinearLayout, title: Int, labels: List<String>, selected: Int, onSel: (Int) -> Unit) {
        box.addView(TextView(this).apply {
            setText(title); textSize = 13f; alpha = 0.8f; setPadding(0, dp(14), 0, dp(6))
        })
        val group = MaterialButtonToggleGroup(this)
        group.isSingleSelection = true
        group.isSelectionRequired = true
        val ids = mutableListOf<Int>()
        for (l in labels) {
            val b = LayoutInflater.from(this).inflate(R.layout.item_seg, group, false) as MaterialButton
            b.id = View.generateViewId()
            b.text = l
            ids.add(b.id)
            group.addView(b)
        }
        group.check(ids[selected.coerceIn(0, ids.size - 1)])
        group.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (isChecked) onSel(ids.indexOf(checkedId))
        }
        box.addView(group, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
    }

    private fun switchRow(box: LinearLayout, title: Int, sub: Int, checked: Boolean, onChange: (Boolean) -> Unit) {
        val v = LayoutInflater.from(this).inflate(R.layout.item_switch, box, false)
        v.findViewById<TextView>(R.id.tvTitle).setText(title)
        v.findViewById<TextView>(R.id.tvSub).setText(sub)
        val sw = v.findViewById<MaterialSwitch>(R.id.sw)
        sw.isChecked = checked
        sw.setOnCheckedChangeListener { _, on -> onChange(on) }
        v.setOnClickListener { sw.toggle() }
        box.addView(v)
    }

    private fun bindSettings() {
        // ---- appearance ----
        val ap = findViewById<LinearLayout>(R.id.boxAppearance)
        chipsRow(ap, R.string.set_theme,
            listOf(getString(R.string.th_system), getString(R.string.th_light), getString(R.string.th_dark)),
            Prefs.themeMode(this)) { Prefs.setInt(this, "theme_mode", it); Prefs.applyNight(this) }

        ap.addView(TextView(this).apply {
            setText(R.string.set_accent); textSize = 13f; alpha = 0.8f; setPadding(0, dp(14), 0, dp(6))
        })
        val names = resources.getStringArray(R.array.accent_names)
        val colors = intArrayOf(0xFF0E9B69.toInt(), 0xFF2563EB.toInt(), 0xFF7C3AED.toInt(), 0xFFEA580C.toInt(), 0xFFE11D48.toInt())
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val cur = Prefs.accent(this)
        val ring = if (isDark()) Color.WHITE else Color.BLACK
        for (i in colors.indices) {
            val dot = ImageView(this)
            dot.scaleType = ImageView.ScaleType.CENTER
            if (i == cur) { dot.setImageResource(R.drawable.ic_check); dot.setColorFilter(Color.WHITE) }
            dot.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(colors[i])
                if (i == cur) setStroke(dp(3), ring)
            }
            dot.contentDescription = names[i]
            dot.layoutParams = LinearLayout.LayoutParams(dp(44), dp(44)).apply { marginEnd = dp(12) }
            dot.setOnClickListener {
                if (Prefs.accent(this) != i) {
                    Prefs.setInt(this, "accent", i)
                    recreate()
                }
            }
            row.addView(dot)
        }
        ap.addView(row)

        // ---- language (with flags) ----
        val lb = findViewById<LinearLayout>(R.id.boxLanguage)
        val currentLang = Prefs.lang(this)
        fun langRow(code: String, label: Int, flag: Int) {
            val v = LayoutInflater.from(this).inflate(R.layout.item_choice, lb, false) as MaterialCardView
            v.findViewById<ImageView>(R.id.ivFlag).setImageResource(flag)
            v.findViewById<TextView>(R.id.tvLabel).setText(label)
            v.isCheckable = true
            v.isChecked = code == currentLang
            v.setOnClickListener { if (code != Prefs.lang(this)) Lang.set(this, code) }
            lb.addView(v)
        }
        langRow("en", R.string.lang_en, R.drawable.flag_en)
        langRow("fa", R.string.lang_fa, R.drawable.flag_fa)
        langRow("system", R.string.lang_system, R.drawable.ic_globe)

        // ---- class screen ----
        val cb = findViewById<LinearLayout>(R.id.boxClass)
        switchRow(cb, R.string.set_fullscreen, R.string.set_fullscreen_sub, Prefs.fullscreen(this)) { Prefs.setBool(this, "fullscreen", it) }
        switchRow(cb, R.string.set_keep_on, R.string.set_keep_on_sub, Prefs.keepOn(this)) { Prefs.setBool(this, "keep_on", it) }
        switchRow(cb, R.string.set_cam_mic, R.string.set_cam_mic_sub, Prefs.camMic(this)) { Prefs.setBool(this, "cam_mic", it); renderSetup() }
        switchRow(cb, R.string.set_desktop, R.string.set_desktop_sub, Prefs.desktop(this)) { Prefs.setBool(this, "desktop", it) }
        chipsRow(cb, R.string.set_orient,
            listOf(getString(R.string.or_auto), getString(R.string.or_portrait), getString(R.string.or_landscape)),
            Prefs.orient(this)) { Prefs.setInt(this, "orient", it) }
        chipsRow(cb, R.string.set_timer_color,
            listOf(getString(R.string.col_white), getString(R.string.col_yellow), getString(R.string.col_black)),
            Prefs.timerColor(this)) { Prefs.setInt(this, "timer_color", it) }
        val mins = listOf(10, 20, 30, 60)
        chipsRow(cb, R.string.set_retry_max,
            mins.map { Fmt.digits(this, getString(R.string.retry_min_fmt, it)) },
            mins.indexOf(Prefs.retryMinutes(this)).coerceAtLeast(0)) { Prefs.setInt(this, "retry_min", mins[it]) }

        // ---- notifications ----
        switchRow(findViewById(R.id.boxNotif), R.string.set_vibrate, R.string.set_vibrate_sub, Prefs.vibrate(this)) { Prefs.setBool(this, "vibrate", it) }
        findViewById<View>(R.id.btnNotifSettings).setOnClickListener {
            try {
                startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
            } catch (e: Exception) { appSettings() }
        }
    }

    companion object {
        private const val TELEGRAM = "https://t.me/KelasYar123"
        private const val YOUTUBE = "https://www.youtube.com/@KelasYar"
    }
}
