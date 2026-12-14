package bg.anastasov.izsledvaniya.data

import android.webkit.CookieManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.net.HttpURLConnection
import java.net.URL

/** Where each lab shows results online. */
object Labs {
    val portals = mapOf(
        "Цибалаб" to "https://res.mdlcibalab.com/",
        "Неоклиник" to "https://web.neoclinic.bg/login",
        "Рамус" to "https://ramus.glab.bg/"
    )

    fun portal(lab: String): String = portals[lab] ?: "https://www.google.com/search?q=" + java.net.URLEncoder.encode("$lab резултати онлайн", "UTF-8")

    private fun js(s: String) = "'" + s.replace("\\", "\\\\").replace("'", "\\'") + "'"

    /** Fills the first visible user field and the password on the page, firing the events modern sites listen to. */
    fun fillScript(user: String, pass: String, submit: Boolean = false): String = """
        (function(){
          function vis(e){var r=e.getBoundingClientRect();return r.width>0&&r.height>0&&!e.disabled&&!e.readOnly;}
          function set(e,v){var p=Object.getPrototypeOf(e);var d=Object.getOwnPropertyDescriptor(p,'value');
            if(d&&d.set){d.set.call(e,v);}else{e.value=v;}
            e.dispatchEvent(new Event('input',{bubbles:true}));e.dispatchEvent(new Event('change',{bubbles:true}));}
          var all=[].slice.call(document.querySelectorAll('input')).filter(vis);
          var pw=all.filter(function(e){return e.type==='password';})[0];
          var txt=all.filter(function(e){return ['text','email','number','tel',''].indexOf(e.type)>=0;});
          var u=null;
          if(pw){var i=all.indexOf(pw);for(var k=i-1;k>=0;k--){if(txt.indexOf(all[k])>=0){u=all[k];break;}}}
          if(!u)u=txt[0];
          if(u)set(u,${js(user)});
          if(pw)set(pw,${js(pass)});
          // Log in by itself once per visit; a wrong password must not loop.
          if(${submit}&&u&&pw&&${js(user)}.length&&${js(pass)}.length){
            var key='izs-login-'+location.host;
            if(!sessionStorage.getItem(key)){
              sessionStorage.setItem(key,'1');
              setTimeout(function(){
                var f=pw.form;
                var b=f?f.querySelector('button[type=submit],input[type=submit],button:not([type])'):null;
                if(!b){b=[].slice.call(document.querySelectorAll('button,input[type=button],a')).filter(function(e){
                  var t=(e.innerText||e.value||'').trim().toLowerCase();return t==='вход'||t==='login'||t==='влез';})[0];}
                if(b)b.click();else if(f){if(f.requestSubmit)f.requestSubmit();else f.submit();}
              },500);
            }
          }
          return (u?1:0)+(pw?2:0);
        })();
    """.trimIndent()

    /** Reads a file the page can see (blob:, data: or a same-site link) and hands it to the app as base64. */
    fun fetchScript(url: String): String = """
        (function(u){
          fetch(u,{credentials:'include'}).then(function(r){return r.blob();}).then(function(b){
            var fr=new FileReader();
            fr.onload=function(){IzsBridge.file(String(fr.result).split(',')[1]||'');};
            fr.readAsDataURL(b);
          }).catch(function(e){IzsBridge.fail(String(e));});
        })(${js(url)});
    """.trimIndent()

    /** If the results are shown as an embedded PDF, fetch that PDF; otherwise answer TEXT. */
    val embeddedPdfScript = """
        (function(){
          var els=[].slice.call(document.querySelectorAll('embed,iframe,object,a[download],a[href]'));
          for(var i=0;i<els.length;i++){
            var e=els[i];var src=e.src||e.data||e.href||'';var type=(e.type||'').toLowerCase();
            if(!src)continue;
            var isPdf=type.indexOf('pdf')>=0||/\.pdf(\?|#|${'$'})/i.test(src)||(src.indexOf('blob:')===0&&e.tagName!=='A');
            if(isPdf){
              fetch(src,{credentials:'include'}).then(function(r){return r.blob();}).then(function(b){
                var fr=new FileReader();fr.onload=function(){IzsBridge.file(String(fr.result).split(',')[1]||'');};fr.readAsDataURL(b);
              }).catch(function(err){IzsBridge.fail(String(err));});
              return 'PDF';
            }
          }
          return 'TEXT';
        })();
    """.trimIndent()

    /** Text of the page and of any same-site frames inside it. */
    const val textScript = """
        (function(){
          var out=document.body?document.body.innerText:'';
          [].slice.call(document.querySelectorAll('iframe,frame')).forEach(function(f){
            try{out+='\n'+f.contentDocument.body.innerText;}catch(e){}
          });
          return out;
        })();
    """

    /** Downloads a file the portal offers (usually the result PDF) with the portal's login cookies. */
    suspend fun download(url: String, userAgent: String): ByteArray? = withContext(Dispatchers.IO) {
        runCatching {
            var c = URL(url).openConnection() as HttpURLConnection
            var hops = 0
            while (true) {
                c.instanceFollowRedirects = false
                CookieManager.getInstance().getCookie(c.url.toString())?.let { c.setRequestProperty("Cookie", it) }
                c.setRequestProperty("User-Agent", userAgent)
                c.connectTimeout = 15000; c.readTimeout = 30000
                if (c.responseCode in 300..399 && hops < 5) {
                    val loc = URL(c.url, c.getHeaderField("Location")); c.disconnect()
                    c = loc.openConnection() as HttpURLConnection; hops++
                } else break
            }
            c.inputStream.use { it.readBytes() }.also { c.disconnect() }
        }.getOrNull()
    }

    fun isPdf(b: ByteArray) = b.size > 4 && b[0] == '%'.code.toByte() && b[1] == 'P'.code.toByte() && b[2] == 'D'.code.toByte() && b[3] == 'F'.code.toByte()

    fun stream(b: ByteArray) = ByteArrayInputStream(b)
}
