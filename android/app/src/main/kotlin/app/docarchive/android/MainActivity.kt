package app.docarchive.android

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.core.content.IntentCompat
import app.docarchive.android.ui.AppRoot
import app.docarchive.android.ui.LocalContainer
import app.docarchive.android.ui.theme.DocArchiveTheme

class MainActivity : ComponentActivity() {

    private val container get() = (application as DocArchiveApp).container

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // No scrim behind the 3-button bar: the paper runs to the edge, and every
        // screen pads its own content clear of the system bars.
        enableEdgeToEdge(
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // Keep medical documents out of the recent-apps thumbnails on a shared
            // device, without blocking the user's own screenshots the way FLAG_SECURE would.
            setRecentsScreenshotEnabled(false)
        }
        if (savedInstanceState == null) receiveShared(intent)

        setContent {
            DocArchiveTheme {
                CompositionLocalProvider(LocalContainer provides container) {
                    AppRoot()
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        receiveShared(intent)
    }

    /** "Share" from another app: a PDF from the hospital portal, a photo from the gallery. */
    private fun receiveShared(intent: Intent?) {
        val uris: List<Uri> = when (intent?.action) {
            Intent.ACTION_SEND ->
                listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
            Intent.ACTION_SEND_MULTIPLE ->
                IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
            else -> emptyList()
        }
        // Held until someone is signed in; AppRoot starts the upload from there.
        if (uris.isNotEmpty()) container.uploads.holdShared(uris)
    }
}
