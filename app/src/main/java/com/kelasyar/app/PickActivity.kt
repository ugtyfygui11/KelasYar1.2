package com.kelasyar.app

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.TextView

/** Opens the class page so the person can touch the ID box or the Login button once; returns a CSS selector. */
class PickActivity : BaseActivity() {
    private lateinit var web: WebView
    private var kind = "id"

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_pick)
        val url = intent.getStringExtra("url")
        if (url.isNullOrEmpty()) { finish(); return }
        kind = if (intent.getStringExtra("kind") == "btn") "btn" else "id"

        findViewById<TextView>(R.id.tvPickHint).setText(if (kind == "btn") R.string.pick_hint_btn else R.string.pick_hint_id)
        findViewById<View>(R.id.btnPickCancel).setOnClickListener { setResult(RESULT_CANCELED); finish() }

        web = findViewById(R.id.web)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.addJavascriptInterface(Bridge(), "KYPick")
        web.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, u: String?) {
                view?.evaluateJavascript(js(kind), null)
            }
        }
        web.loadUrl(url)
    }

    private inner class Bridge {
        @JavascriptInterface
        fun picked(sel: String?) {
            if (sel.isNullOrBlank() || sel.length > 400) return
            runOnUiThread {
                setResult(RESULT_OK, Intent().putExtra("kind", kind).putExtra("sel", sel))
                finish()
            }
        }
    }

    private fun js(kind: String): String = """
(function () {
  if (window.__kyPick) return;
  window.__kyPick = true;
  var KIND = '$kind';
  function esc(s) { return (window.CSS && CSS.escape) ? CSS.escape(s) : String(s).replace(/([^\w-])/g, '\\${'$'}1'); }
  function uniq(s) { try { return document.querySelectorAll(s).length === 1; } catch (e) { return false; } }
  function cssPath(el) {
    if (el.id && uniq('#' + esc(el.id))) return '#' + esc(el.id);
    var tag = el.tagName.toLowerCase();
    var attrs = ['name', 'data-testid', 'aria-label', 'placeholder', 'type'];
    for (var i = 0; i < attrs.length; i++) {
      var v = el.getAttribute(attrs[i]);
      if (v) { var s = tag + '[' + attrs[i] + '="' + v.replace(/"/g, '\\"') + '"]'; if (uniq(s)) return s; }
    }
    var parts = [], n = el;
    while (n && n.nodeType === 1 && n !== document.body) {
      if (n.id && uniq('#' + esc(n.id))) { parts.unshift('#' + esc(n.id)); break; }
      var same = [].filter.call(n.parentElement.children, function (c) { return c.tagName === n.tagName; });
      var t = n.tagName.toLowerCase();
      parts.unshift(same.length > 1 ? t + ':nth-of-type(' + (same.indexOf(n) + 1) + ')' : t);
      var p = parts.join(' > ');
      if (uniq(p)) return p;
      n = n.parentElement;
    }
    return parts.join(' > ');
  }
  document.addEventListener('click', function (e) {
    e.preventDefault(); e.stopPropagation(); e.stopImmediatePropagation();
    var el = e.target;
    if (KIND === 'btn') {
      var b = el.closest('button,a,input[type=submit],input[type=button],[role=button]');
      if (b) el = b;
    } else {
      var f = el.closest('input,textarea');
      if (!f && el.parentElement) f = el.parentElement.querySelector('input');
      if (f) el = f;
    }
    try { el.style.outline = '3px solid #19b37d'; } catch (x) {}
    window.KYPick.picked(cssPath(el));
  }, true);
})();
"""

    override fun onDestroy() {
        if (::web.isInitialized) web.destroy()
        super.onDestroy()
    }
}
