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
        Store.init(this)
        runCatching { bg.anastasov.izsledvaniya.data.Reminders.schedule(this) }
        handle(intent)
        setContent { App() }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    /** A PDF or photo shared from another app ("Сподели" → Изследвания). */
    private fun handle(i: Intent?) {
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
