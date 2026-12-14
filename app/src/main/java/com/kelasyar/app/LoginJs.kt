package com.kelasyar.app

import org.json.JSONObject

/** JavaScript run inside the class page. Returns "login" (login form visible, one attempt made),
 *  "none" (no login form), "loading" or "error".
 *  It never types into a box that is not clearly the ID box, so it cannot disturb a chat box after you are in. */
object LoginJs {
    private const val BODY = """
(function (nid, idSel, btnSel) {
  try {
    if (document.readyState === 'loading' || !document.body) return 'loading';
    function vis(e) { return !!e && (e.offsetWidth > 0 || e.offsetHeight > 0 || e.getClientRects().length > 0); }
    var LOGIN = /ورود|login|log in|sign in|signin|تایید|تأیید|ثبت|submit|continue|ادامه|join|پیوستن/i;
    function label(b) { return ((b.innerText || b.value || b.getAttribute('aria-label') || '') + '').trim(); }
    function buttons(scope) {
      return [].slice.call(scope.querySelectorAll('button,input[type=submit],input[type=button],a,[role=button]')).filter(vis);
    }
    var field = null;
    if (idSel) { try { field = document.querySelector(idSel); } catch (e) {} }
    if (!field) {
      var list = [].slice.call(document.querySelectorAll('input')).filter(function (i) {
        var t = (i.type || 'text').toLowerCase();
        return vis(i) && !i.disabled && !i.readOnly && (t === 'text' || t === 'tel' || t === 'number' || t === 'search' || t === 'password' || t === '');
      });
      var re = /کد\s*ملی|شماره\s*ملی|national|melli|codemeli|nid|username|user.?name|نام\s*کاربری/i;
      field = list.filter(function (i) {
        return re.test((i.name || '') + ' ' + (i.id || '') + ' ' + (i.placeholder || '') + ' ' + (i.getAttribute('aria-label') || ''));
      })[0] || null;
      if (!field && list.length === 1) {
        var sc = list[0].form || document;
        if (buttons(sc).some(function (b) { return LOGIN.test(label(b)); })) field = list[0];
      }
    }
    if (!field || !vis(field)) return 'none';
    if (!field.value) {
      var setter = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value').set;
      field.focus();
      setter.call(field, nid);
      field.dispatchEvent(new Event('input', { bubbles: true }));
      field.dispatchEvent(new Event('change', { bubbles: true }));
    }
    var btn = null;
    if (btnSel) { try { btn = document.querySelector(btnSel); } catch (e) {} }
    if (!btn) {
      var scope = field.form || document;
      var bs = buttons(scope);
      btn = bs.filter(function (b) { return LOGIN.test(label(b)); })[0]
        || bs.filter(function (b) { return (b.type || '').toLowerCase() === 'submit'; })[0] || null;
    }
    if (btn) { btn.click(); }
    else if (field.form) { if (field.form.requestSubmit) field.form.requestSubmit(); else field.form.submit(); }
    else {
      var ev = { key: 'Enter', code: 'Enter', keyCode: 13, which: 13, bubbles: true };
      field.dispatchEvent(new KeyboardEvent('keydown', ev));
      field.dispatchEvent(new KeyboardEvent('keyup', ev));
    }
    return 'login';
  } catch (e) { return 'error'; }
})
"""

    fun script(nid: String, idSel: String, btnSel: String): String =
        BODY.trim() + "(" + JSONObject.quote(nid) + "," + JSONObject.quote(idSel) + "," + JSONObject.quote(btnSel) + ")"
}
