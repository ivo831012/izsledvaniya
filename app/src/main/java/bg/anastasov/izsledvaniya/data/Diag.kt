package bg.anastasov.izsledvaniya.data

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * A record of what a lab site does after the login: pages, requests, answers, embedded files, errors.
 * The person sends it in the chat so the automatic fetching can be taught for that lab.
 * The slip's user and password are replaced with *** everywhere.
 */
object Diag {
    private val lines = ArrayList<String>()
    private var user = ""; private var pass = ""
    private var started = 0L
    private val time = SimpleDateFormat("HH:mm:ss", Locale.US)

    @Synchronized fun start(lab: String, user: String, pass: String) {
        lines.clear(); this.user = user; this.pass = pass; started = System.currentTimeMillis()
        lines += "Изследвания — запис за проверка · $lab · ${SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())}"
        lines += "Потребителят и паролата са заменени с ***"
    }

    private fun redact(s: String): String {
        var r = s
        if (pass.length >= 3) r = r.replace(pass, "***")
        if (user.length >= 3) r = r.replace(user, "***")
        return r
    }

    @Synchronized fun add(kind: String, text: String) {
        if (lines.size > 4000) return
        lines += "[${time.format(Date())}] $kind ${redact(text).take(6000)}"
    }

    @Synchronized fun count() = lines.size

    /** Patches fetch/XHR in the page to report every request and the start of every answer. Safe to run twice. */
    val hook = """
(function(){
  if (window.__izsHook) return; window.__izsHook = 1;
  function rep(o){ try { IzsBridge.log(JSON.stringify(o)); } catch(e){} }
  // Any PDF the site receives goes straight to the app: as bytes, or as base64 inside JSON.
  function b64(buf){ var s = '', a = new Uint8Array(buf), i; for (i = 0; i < a.length; i += 32768) s += String.fromCharCode.apply(null, a.subarray(i, i + 32768)); return btoa(s); }
  function isPdf(buf){ var a = new Uint8Array(buf, 0, Math.min(5, buf.byteLength)); return a[0] === 37 && a[1] === 80 && a[2] === 68 && a[3] === 70; }
  function pdfBytes(buf, u){ try { if (buf && buf.byteLength > 100 && isPdf(buf)) { rep({k:'PDF', u:u, size:buf.byteLength}); IzsBridge.pdf(b64(buf)); } } catch(e){ rep({k:'pdf-err', err:String(e)}); } }
  function pdfText(t, u){ try { var m = /JVBERi0[A-Za-z0-9+\/=]{200,}/.exec(t || ''); if (m) { rep({k:'PDF-base64', u:u, n:m[0].length}); IzsBridge.pdf(m[0]); } } catch(e){} }
  var F = window.fetch;
  if (F) window.fetch = function(i, init){
    var u = (typeof i === 'string') ? i : (i && i.url) || '';
    var m = (init && init.method) || (i && i.method) || 'GET';
    var b = init && init.body && typeof init.body === 'string' ? init.body.slice(0, 600) : '';
    var hh = []; try { var hs = (init && init.headers) || {}; if (hs.forEach) hs.forEach(function(v, n){ hh.push(hdr(n, v)); }); else Object.keys(hs).forEach(function(n){ hh.push(hdr(n, hs[n])); }); } catch(e){}
    return F.apply(this, arguments).then(function(r){
      try {
        var ct = r.headers.get('content-type') || '';
        var c = r.clone();
        if (/json|text|xml|html/.test(ct)) c.text().then(function(t){ rep({k:'fetch', m:m, u:u, h:hh.join('; '), req:b, s:r.status, ct:ct, n:t.length, body:t.slice(0, 2500)}); pdfText(t, u); });
        else c.arrayBuffer().then(function(a){ rep({k:'fetch', m:m, u:u, req:b, s:r.status, ct:ct, n:a.byteLength}); pdfBytes(a, u); });
      } catch(e){ rep({k:'fetch', m:m, u:u, s:r.status, err:String(e)}); }
      return r;
    }, function(e){ rep({k:'fetch-fail', m:m, u:u, err:String(e)}); throw e; });
  };
  function hdr(n, v){ v = String(v); return n + '=' + (/auth|token/i.test(n) ? v.slice(0, 12) + '…(' + v.length + ')' : v.slice(0, 80)); }
  var O = XMLHttpRequest.prototype.open, S = XMLHttpRequest.prototype.send, H = XMLHttpRequest.prototype.setRequestHeader;
  XMLHttpRequest.prototype.open = function(m, u){ this.__izs = {m:m, u:u, h:[]}; return O.apply(this, arguments); };
  XMLHttpRequest.prototype.setRequestHeader = function(n, v){ try { (this.__izs = this.__izs || {h:[]}).h.push(hdr(n, v)); } catch(e){} return H.apply(this, arguments); };
  XMLHttpRequest.prototype.send = function(body){
    var x = this, info = x.__izs || {};
    var b = typeof body === 'string' ? body.slice(0, 600) : '';
    x.addEventListener('loadend', function(){
      var ct = x.getResponseHeader('content-type') || '', t = '';
      try { t = (x.responseType === '' || x.responseType === 'text') ? x.responseText : (x.responseType === 'json' ? JSON.stringify(x.response) : '[' + x.responseType + ']'); } catch(e){}
      var sz = 0; try { sz = x.response && (x.response.size || x.response.byteLength) || 0; } catch(e){}
      rep({k:'xhr', m:info.m, u:info.u, h:(info.h||[]).join('; '), rt:x.responseType, req:b, s:x.status, ct:ct, size:sz, n:(t||'').length, body:(t||'').slice(0, 2500)});
      try {
        if (x.responseType === 'arraybuffer') pdfBytes(x.response, info.u);
        else if (x.responseType === 'blob' && x.response) x.response.arrayBuffer().then(function(a){ pdfBytes(a, info.u); });
        else pdfText(t, info.u);
      } catch(e){}
    });
    return S.apply(this, arguments);
  };
  window.addEventListener('error', function(e){ rep({k:'js-error', msg:String(e.message), src:String(e.filename||'') + ':' + e.lineno}); });
  window.addEventListener('unhandledrejection', function(e){ rep({k:'promise', msg:String(e.reason)}); });
  var C = URL.createObjectURL; URL.createObjectURL = function(o){ var u = C.apply(this, arguments); rep({k:'blob-url', u:u, type:o && o.type, size:o && o.size});
    try { if (o && o.arrayBuffer && o.size > 100) o.arrayBuffer().then(function(a){ pdfBytes(a, 'blob'); }); } catch(e){}
    return u; };
  document.addEventListener('click', function(e){ var t = e.target.closest && e.target.closest('a,button'); if (t) rep({k:'click', tag:t.tagName, text:(t.innerText||'').trim().slice(0, 40), href:t.getAttribute('href') || '', dl:t.getAttribute('download') || ''}); }, true);
  var W = window.open; window.open = function(u){ rep({k:'window.open', u:String(u)}); return W ? W.apply(this, arguments) : null; };
})();
""".trimIndent()

    /** What is on the page now: address, embedded files, links, frames and the first part of the HTML. */
    val snapshot = """
(function(){
  var o = {url: location.href, title: document.title};
  o.frames = [].slice.call(document.querySelectorAll('iframe,embed,object')).map(function(x){ return x.tagName + ' ' + (x.src || x.data || '') + ' ' + (x.type || ''); });
  o.links = [].slice.call(document.querySelectorAll('a')).map(function(a){ return (a.innerText || '').trim().slice(0, 40) + ' -> ' + (a.getAttribute('href') || ''); }).filter(function(s){ return !/-> $/.test(s); }).slice(0, 80);
  o.buttons = [].slice.call(document.querySelectorAll('button,[role=button]')).map(function(b){ return (b.innerText || b.title || '').trim().slice(0, 40); }).filter(Boolean).slice(0, 60);
  o.storage = Object.keys(localStorage || {}).concat(Object.keys(sessionStorage || {}));
  o.text = (document.body && document.body.innerText || '').slice(0, 4000);
  o.html = document.documentElement.outerHTML.slice(0, 20000);
  return JSON.stringify(o);
})()
""".trimIndent()

    /** Saves the record and opens Android's share menu (Claude, Viber, имейл…). */
    @Synchronized fun share(ctx: Context) {
        val dir = File(ctx.cacheDir, "diag").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val f = File(dir, "zapis-" + SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date()) + ".txt")
        f.writeText(lines.joinToString("\n"))
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(send, "Изпрати записа").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Looks through the site's own code for its API paths, so a new lab can be taught quickly. */
    val scanCode = """
(function(){
  [].slice.call(document.querySelectorAll('script[src]')).forEach(function(sc){
    fetch(sc.src).then(function(r){ return r.text(); }).then(function(t){
      var re = /[A-Za-z]{3,40}Service\/[A-Za-z]{3,60}|\/api\/[A-Za-z0-9_\/-]{3,60}/g, m, seen = {}, out = [];
      while ((m = re.exec(t)) && out.length < 80) { if (seen[m[0]]) continue; seen[m[0]] = 1; out.push(t.slice(Math.max(0, m.index - 160), m.index + 220)); }
      IzsBridge.log(JSON.stringify({k:'КОД', src:sc.src, found:out}));
    }).catch(function(e){ IzsBridge.log(JSON.stringify({k:'КОД-грешка', err:String(e)})); });
  });
})();
""".trimIndent()

    /** Presses the site's "view result" button (newest first) once the list is there. Returns how many were found. */
    val pressView = """
(function(){
  var b = [].slice.call(document.querySelectorAll('button,a,[role=button]')).filter(function(x){ return /^\s*(виж резултат|виж резултата|преглед на резултат|покажи резултат)\s*$/i.test(x.innerText || ''); });
  var v = b.filter(function(x){ return x.offsetParent !== null; });
  if (v.length) v[0].click(); else if (b.length) b[0].click();
  return b.length;
})()
""".trimIndent()
}
