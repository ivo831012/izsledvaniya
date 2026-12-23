package bg.anastasov.izsledvaniya

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import bg.anastasov.izsledvaniya.data.Store
import bg.anastasov.izsledvaniya.ui.App
import bg.anastasov.izsledvaniya.ui.Ui

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        // A crash is written down, so it can be sent next time.
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching {
                java.io.File(filesDir, "crash.txt").writeText(
                    "Изследвания ${packageManager.getPackageInfo(packageName, 0).versionName} · Android ${android.os.Build.VERSION.RELEASE} · ${android.os.Build.MODEL}\n" +
                        java.time.LocalDateTime.now() + "\n\n" + android.util.Log.getStackTraceString(e)
                )
            }
            prev?.uncaughtException(t, e)
        }
        Store.init(this)
        runCatching { bg.anastasov.izsledvaniya.data.Reminders.schedule(this); bg.anastasov.izsledvaniya.data.Reminders.scheduleVisit(this) }
        handle(intent)
        bg.anastasov.izsledvaniya.ui.Theme.load(this)
        bg.anastasov.izsledvaniya.ui.Intro.init(this)
        setContent {
            val sysDark = androidx.compose.foundation.isSystemInDarkTheme()
            bg.anastasov.izsledvaniya.ui.Theme.system = sysDark
            val dark = bg.anastasov.izsledvaniya.ui.Theme.dark
            androidx.compose.runtime.LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            val d = androidx.compose.ui.platform.LocalDensity.current
            val big = bg.anastasov.izsledvaniya.ui.Theme.big
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(
                    d.density * (if (big) 1.08f else 1f), d.fontScale * (if (big) 1.16f else 1f))
            ) { App() }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    /** A PDF or photo shared from another app ("Сподели" → Изследвания). */
    private fun handle(i: Intent?) {
        // От известие на аптечката: отвори раздела „Аптечка“.
        i?.getStringExtra("apt")?.let {
            // „Днес“ вече е синята плочка на началото – там се отмятат дозите.
            if (it == "today") bg.anastasov.izsledvaniya.ui.Ui.tab(bg.anastasov.izsledvaniya.ui.Screen.Home)
            else { bg.anastasov.izsledvaniya.apt.Apt.want = it; bg.anastasov.izsledvaniya.ui.Ui.tab(bg.anastasov.izsledvaniya.ui.Screen.Apteka) }
            i.removeExtra("apt"); return
        }
        if (i?.action == Intent.ACTION_VIEW) {
            val u = i.data ?: return
            Ui.pendingUri = u to (i.type ?: contentResolver.getType(u) ?: "application/pdf")
            return
        }
        if (i?.action != Intent.ACTION_SEND) return
        val uri: Uri = (if (Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        else @Suppress("DEPRECATION") i.getParcelableExtra(Intent.EXTRA_STREAM)) ?: return
        Ui.pendingUri = uri to (i.type ?: contentResolver.getType(uri) ?: "")
    }
}
