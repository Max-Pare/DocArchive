package app.docarchive.android.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import app.docarchive.android.AppContainer
import app.docarchive.android.R
import app.docarchive.android.data.SessionState
import app.docarchive.android.data.UploadCoordinator
import app.docarchive.android.ui.document.DocumentScreen
import app.docarchive.android.ui.library.LibraryScreen
import app.docarchive.android.ui.login.LoginScreen
import app.docarchive.android.ui.theme.Archive
import app.docarchive.android.ui.users.UsersScreen
import kotlinx.serialization.Serializable

val LocalContainer = staticCompositionLocalOf<AppContainer> { error("AppContainer not provided") }

/** One snackbar queue for the signed-in app, so a message survives the screen that sent it. */
val LocalSnackbar = staticCompositionLocalOf<SnackbarHostState> { error("SnackbarHostState not provided") }

@Serializable
data object LibraryRoute

@Serializable
data class DocumentRoute(val id: Int)

@Serializable
data object UsersRoute

@Composable
fun AppRoot() {
    val container = LocalContainer.current
    val session by container.session.state.collectAsStateWithLifecycle()
    when (val s = session) {
        // Reading the saved session takes milliseconds: show bare paper, not a spinner.
        SessionState.Starting -> Box(Modifier.fillMaxSize().background(Archive.colors.paper))
        is SessionState.SignedOut -> LoginScreen(lastServer = s.lastServer, reason = s.reason)
        // Keyed on the account, so a different sign-in starts from a fresh back stack
        // instead of inheriting the previous person's screens.
        is SessionState.SignedIn -> key(s.user.id, s.creds.token) { SignedInApp(s) }
    }
}

@Composable
private fun SignedInApp(session: SessionState.SignedIn) {
    val container = LocalContainer.current
    val nav = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    val uploads = container.uploads

    LaunchedEffect(Unit) { runCatching { container.repository.refreshCatalog() } }

    // Files shared from another app, possibly before signing in.
    val pending by uploads.pending.collectAsStateWithLifecycle()
    LaunchedEffect(pending) {
        if (pending.isNotEmpty() && !uploads.isBusy) uploads.uploadUris(uploads.takePending())
    }

    val uploadState by uploads.state.collectAsStateWithLifecycle()
    LaunchedEffect(uploadState) {
        val done = uploadState as? UploadCoordinator.State.Finished ?: return@LaunchedEffect
        uploads.acknowledge()
        val ok = done.uploaded
        val failed = done.failures
        val res = context.resources
        when {
            // One file, as from the camera: go straight to it, where Auto-fill waits.
            ok.size == 1 && failed.isEmpty() -> nav.navigate(DocumentRoute(ok.single().id))
            failed.isEmpty() -> snackbar.showSnackbar(res.getQuantityString(R.plurals.upload_done, ok.size, ok.size))
            ok.isEmpty() && failed.size == 1 -> snackbar.showSnackbar(failed.single().toUiText().resolve(context))
            else -> snackbar.showSnackbar(
                res.getString(R.string.upload_partial, ok.size, failed.size, failed.first().toUiText().resolve(context)),
            )
        }
    }

    CompositionLocalProvider(LocalSnackbar provides snackbar) {
        NavHost(navController = nav, startDestination = LibraryRoute) {
            composable<LibraryRoute> {
                LibraryScreen(
                    user = session.user,
                    server = session.creds.apiBase,
                    onOpenDocument = { nav.navigate(DocumentRoute(it)) },
                    onManageUsers = { nav.navigate(UsersRoute) },
                )
            }
            composable<DocumentRoute> { entry ->
                DocumentScreen(id = entry.toRoute<DocumentRoute>().id, onDone = { nav.popBackStack() })
            }
            composable<UsersRoute> {
                UsersScreen(onBack = { nav.popBackStack() })
            }
        }
    }
}
