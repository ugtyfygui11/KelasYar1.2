package com.kelasyar.app

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Menu
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.google.android.material.button.MaterialButton

/** Shows the class full screen, lets the page use camera and microphone, fills the ID and retries login once per second. */
class ClassActivity : BaseActivity() {
    private enum class S { OFF, RUNNING, STOPPED, DONE }

    private lateinit var web: WebView
    private lateinit var item: ClassItem
    private lateinit var root: FrameLayout
    private lateinit var customHost: FrameLayout
    private lateinit var banner: View
    private lateinit var tvBanner: TextView
    private lateinit var tvSub: TextView
    private lateinit var btnBanner: MaterialButton
    private lateinit var controls: LinearLayout
    private lateinit var tvTimer: TextView
    private lateinit var btnMenu: ImageButton

    private val h = Handler(Looper.getMainLooper())
    private var nid = ""
    private var loginScript = ""
    private var state = S.OFF
    private var attempts = 0
    private var noneCount = 0
    private var startedAt = 0L
    private var pageError = false
    private var fullscreen = true
    private var desktop = false
    private var defaultUa = ""
    private var lastBack = 0L
    private var customView: View? = null
    private var customCb: WebChromeClient.CustomViewCallback? = null
    private var pendingPerm: PermissionRequest? = null
    private var fileCb: ValueCallback<Array<Uri>>? = null

    private val maxMs get() = Prefs.retryMinutes(this) * 60_000L

    private val permLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        val req = pendingPerm
        pendingPerm = null
        if (req != null) answer(req)
    }
    private val askLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }
    private val fileLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        fileCb?.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(r.resultCode, r.data))
        fileCb = null
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        @Suppress("DEPRECATION")
        window.addFlags(
            WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
        )
        if (Prefs.keepOn(this)) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        requestedOrientation = when (Prefs.orient(this)) {
            1 -> ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT
            2 -> ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE
            else -> ActivityInfo.SCREEN_ORIENTATION_FULL_USER
        }
        setContentView(R.layout.activity_class)

        val id = intent.getStringExtra("id")
        val found = Store.classes(this).firstOrNull { it.id == id }
        if (found == null || id == null) { finish(); return }
        item = found
        nid = Store.nid(this, id)
        loginScript = if (nid.isNotEmpty()) LoginJs.script(nid, item.idSel, item.btnSel) else ""

        root = findViewById(R.id.root)
        customHost = findViewById(R.id.customHost)
        web = findViewById(R.id.web)
        banner = findViewById(R.id.banner)
        tvBanner = findViewById(R.id.tvBanner)
        tvSub = findViewById(R.id.tvSub)
        btnBanner = findViewById(R.id.btnBanner)
        controls = findViewById(R.id.controls)
        tvTimer = findViewById(R.id.tvTimer)
        btnMenu = findViewById(R.id.btnMenu)

        fullscreen = Prefs.fullscreen(this)
        desktop = Prefs.desktop(this)
        styleTimer()
        btnMenu.setOnClickListener { showMenu() }
        keepControlsClearOfCutouts()
        setupWeb()
        applyFullscreen(fullscreen)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    customView != null -> hideCustom()
                    web.canGoBack() -> web.goBack()
                    System.currentTimeMillis() - lastBack < 2000 -> finish()
                    else -> {
                        lastBack = System.currentTimeMillis()
                        Toast.makeText(this@ClassActivity, R.string.back_again, Toast.LENGTH_SHORT).show()
                    }
                }
            }
        })

        askCameraMicOnce()
        web.loadUrl(item.url)
        if (nid.isNotEmpty()) restart()
        timerRun.run()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // The same class opening again (alarm + tap) must not reload the page you are in.
        if (intent.getStringExtra("id") != item.id) {
            setIntent(intent)
            recreate()
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && fullscreen && customView == null) applyFullscreen(true)
    }

    // ---------- full screen ----------
    private fun applyFullscreen(on: Boolean) {
        WindowCompat.setDecorFitsSystemWindows(window, !on)
        val c = WindowInsetsControllerCompat(window, window.decorView)
        if (on) {
            c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            c.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            c.show(WindowInsetsCompat.Type.systemBars())
        }
        if (Build.VERSION.SDK_INT >= 28) {
            val lp = window.attributes
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            window.attributes = lp
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun keepControlsClearOfCutouts() {
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val i = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val cl = controls.layoutParams as FrameLayout.LayoutParams
            cl.topMargin = i.top + dp(8)
            cl.marginEnd = i.right + dp(8)
            controls.layoutParams = cl
            val bl = banner.layoutParams as FrameLayout.LayoutParams
            bl.topMargin = i.top + dp(56)
            banner.layoutParams = bl
            insets
        }
    }

    // ---------- web view ----------
    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWeb() {
        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            cacheMode = WebSettings.LOAD_DEFAULT
            useWideViewPort = true
            loadWithOverviewMode = true
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            javaScriptCanOpenWindowsAutomatically = true
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        }
        defaultUa = web.settings.userAgentString
        if (desktop) web.settings.userAgentString = desktopUa(defaultUa)
        CookieManager.getInstance().apply {
            setAcceptCookie(true)
            setAcceptThirdPartyCookies(web, true) // many class pages sign in inside a frame
        }
        web.setDownloadListener { url, _, _, _, _ ->
            try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (e: Exception) { /* no app */ }
        }
        web.webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) { pageError = false }

            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val u = request?.url ?: return false
                return when (u.scheme) {
                    "http", "https", "about", "blob", "data", "javascript" -> false
                    else -> {
                        try { startActivity(Intent(Intent.ACTION_VIEW, u)) } catch (e: Exception) { /* no app */ }
                        true
                    }
                }
            }

            override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                if (request?.isForMainFrame == true) {
                    pageError = true
                    // Site not up yet: keep reloading while we are trying to get in.
                    if (state == S.RUNNING) h.postDelayed({ if (state == S.RUNNING) web.reload() }, 2000)
                }
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onPermissionRequest(request: PermissionRequest) {
                runOnUiThread { handlePermission(request) }
            }

            override fun onPermissionRequestCanceled(request: PermissionRequest) { pendingPerm = null }

            override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                if (customView != null) { callback.onCustomViewHidden(); return }
                customView = view
                customCb = callback
                customHost.addView(view, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                customHost.visibility = View.VISIBLE
                applyFullscreen(true)
            }

            override fun onHideCustomView() { hideCustom() }

            override fun onShowFileChooser(
                webView: WebView, callback: ValueCallback<Array<Uri>>, params: FileChooserParams
            ): Boolean {
                fileCb?.onReceiveValue(null)
                fileCb = callback
                return try {
                    fileLauncher.launch(params.createIntent())
                    true
                } catch (e: Exception) {
                    fileCb = null
                    callback.onReceiveValue(null)
                    false
                }
            }
        }
    }

    private fun hideCustom() {
        val v = customView ?: return
        customHost.removeView(v)
        customHost.visibility = View.GONE
        customView = null
        customCb?.onCustomViewHidden()
        customCb = null
        applyFullscreen(fullscreen)
    }

    private fun desktopUa(ua: String) = ua
        .replace(Regex("\\(Linux; Android[^)]*\\)"), "(X11; Linux x86_64)")
        .replace("Version/4.0 ", "")
        .replace("Mobile Safari", "Safari")

    // ---------- camera and microphone ----------
    private fun has(p: String) = checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    private fun androidPermsFor(req: PermissionRequest): List<String> {
        val out = mutableListOf<String>()
        for (r in req.resources) {
            if (r == PermissionRequest.RESOURCE_AUDIO_CAPTURE) out.add(Manifest.permission.RECORD_AUDIO)
            if (r == PermissionRequest.RESOURCE_VIDEO_CAPTURE) out.add(Manifest.permission.CAMERA)
        }
        return out
    }

    private fun handlePermission(req: PermissionRequest) {
        val origin = req.origin
        val secure = origin.scheme == "https" || origin.host == "localhost"
        val wanted = androidPermsFor(req)
        if (!Prefs.camMic(this) || !secure || wanted.isEmpty()) { req.deny(); return }
        val missing = wanted.filter { !has(it) }
        if (missing.isEmpty()) { answer(req); return }
        pendingPerm?.deny()
        pendingPerm = req
        permLauncher.launch(missing.toTypedArray())
    }

    /** Grants exactly the resources whose Android permission is now available. */
    private fun answer(req: PermissionRequest) {
        val ok = req.resources.filter {
            (it == PermissionRequest.RESOURCE_AUDIO_CAPTURE && has(Manifest.permission.RECORD_AUDIO)) ||
                (it == PermissionRequest.RESOURCE_VIDEO_CAPTURE && has(Manifest.permission.CAMERA))
        }
        if (ok.isEmpty()) req.deny() else req.grant(ok.toTypedArray())
    }

    /** Ask for camera and microphone the first time a class opens, so the page does not fail later. */
    private fun askCameraMicOnce() {
        if (!Prefs.camMic(this) || Prefs.bool(this, "asked_cam_mic", false)) return
        Prefs.setBool(this, "asked_cam_mic", true)
        val need = listOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO).filter { !has(it) }
        if (need.isNotEmpty()) askLauncher.launch(need.toTypedArray())
    }

    // ---------- menu ----------
    private fun showMenu() {
        val pm = PopupMenu(this, btnMenu)
        pm.menu.add(Menu.NONE, 1, Menu.NONE, R.string.m_reload)
        if (nid.isNotEmpty()) pm.menu.add(Menu.NONE, 2, Menu.NONE, R.string.m_retry)
        pm.menu.add(Menu.NONE, 3, Menu.NONE, R.string.m_desktop).apply { isCheckable = true; isChecked = desktop }
        pm.menu.add(Menu.NONE, 4, Menu.NONE, R.string.m_fullscreen).apply { isCheckable = true; isChecked = fullscreen }
        pm.menu.add(Menu.NONE, 5, Menu.NONE, R.string.m_close)
        pm.setOnMenuItemClickListener { m ->
            when (m.itemId) {
                1 -> web.reload()
                2 -> restart()
                3 -> {
                    desktop = !desktop
                    web.settings.userAgentString = if (desktop) desktopUa(defaultUa) else defaultUa
                    web.reload()
                }
                4 -> { fullscreen = !fullscreen; applyFullscreen(fullscreen) }
                5 -> finish()
            }
            true
        }
        pm.show()
    }

    // ---------- login loop: exactly one attempt per second ----------
    private val tick = object : Runnable {
        override fun run() {
            if (state != S.RUNNING) return
            if (System.currentTimeMillis() - startedAt > maxMs) {
                state = S.STOPPED
                showBanner(getString(R.string.login_timeout, attempts), "", R.string.login_again) { restart() }
                return
            }
            web.evaluateJavascript(loginScript) { onProbe(it) }
            h.postDelayed(this, 1000)
        }
    }

    private fun restart() {
        if (loginScript.isEmpty()) return
        attempts = 0
        noneCount = 0
        startedAt = System.currentTimeMillis()
        state = S.RUNNING
        hideBanner()
        h.removeCallbacks(tick)
        h.post(tick)
    }

    private fun stop() {
        state = S.STOPPED
        h.removeCallbacks(tick)
        showBanner(getString(R.string.login_stopped), "", R.string.login_again) { restart() }
    }

    private fun onProbe(raw: String?) {
        if (state != S.RUNNING || pageError) return
        when (raw?.trim('"')) {
            "login" -> {
                noneCount = 0
                attempts++
                if (!item.retry) { // single attempt only
                    state = S.DONE
                    h.removeCallbacks(tick)
                    hideBanner()
                    return
                }
                showBanner(getString(R.string.login_trying, attempts), getString(R.string.login_every), R.string.login_cancel) { stop() }
            }
            "none" -> {
                // the form can appear a moment after load; once we got in, 3 quiet checks are enough
                noneCount++
                if (noneCount >= (if (attempts > 0) 3 else 5)) {
                    state = S.DONE
                    h.removeCallbacks(tick)
                    if (attempts > 0) {
                        showBanner(getString(R.string.login_ok), "", null, null)
                        h.postDelayed({ hideBanner() }, 3000)
                    } else hideBanner()
                }
            }
            else -> Unit // loading / error: try again next second
        }
    }

    private fun showBanner(title: String, sub: String, btnText: Int?, onClick: (() -> Unit)?) {
        banner.visibility = View.VISIBLE
        tvBanner.text = Fmt.digits(this, title)
        tvSub.text = sub
        tvSub.visibility = if (sub.isEmpty()) View.GONE else View.VISIBLE
        if (btnText == null || onClick == null) {
            btnBanner.visibility = View.GONE
        } else {
            btnBanner.visibility = View.VISIBLE
            btnBanner.setText(btnText)
            btnBanner.setOnClickListener { onClick() }
        }
    }

    private fun hideBanner() { banner.visibility = View.GONE }

    // ---------- timer ----------
    private fun styleTimer() {
        val (text, bg) = when (Prefs.timerColor(this)) {
            1 -> Pair(Color.parseColor("#FFD43B"), Color.parseColor("#B3000000"))
            2 -> Pair(Color.parseColor("#111111"), Color.parseColor("#F2FFFFFF"))
            else -> Pair(Color.WHITE, Color.parseColor("#B3000000"))
        }
        tvTimer.setTextColor(text)
        controls.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(24).toFloat()
            setColor(bg)
        }
        btnMenu.setColorFilter(text)
    }

    private val timerRun = object : Runnable {
        override fun run() {
            val t = Times.timerInfo(item, System.currentTimeMillis())
            if (t == null) {
                tvTimer.visibility = View.GONE
            } else {
                val clock = Fmt.digits(this@ClassActivity, Fmt.clock(t.second))
                tvTimer.text = getString(if (t.first) R.string.timer_left else R.string.timer_up, clock)
                tvTimer.visibility = View.VISIBLE
            }
            h.postDelayed(this, 1000)
        }
    }

    override fun onDestroy() {
        h.removeCallbacksAndMessages(null)
        fileCb?.onReceiveValue(null)
        if (::web.isInitialized) web.destroy()
        super.onDestroy()
    }
}
