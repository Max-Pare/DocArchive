package app.docarchive.android

import android.app.Application
import app.docarchive.android.data.ApiClient
import app.docarchive.android.data.Repository
import app.docarchive.android.data.SessionManager
import app.docarchive.android.data.SessionStore
import app.docarchive.android.data.TokenCipher
import app.docarchive.android.data.UploadCoordinator
import app.docarchive.android.data.UploadPreparer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/** The app's object graph, built by hand: a dozen objects do not need a DI framework. */
class AppContainer(app: Application) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        // Per write, not per upload: a slow uplink must not fail a large scan midway.
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    val session: SessionManager = SessionManager(
        store = SessionStore(app, TokenCipher()),
        scope = scope,
        onSignedOut = {
            uploads.cancel()
            repository.clear()
        },
    )

    val api: ApiClient = ApiClient(
        http = http,
        credentials = { session.credentials },
        onSessionExpired = session::onSessionExpired,
    )

    val repository: Repository = Repository(api, app.cacheDir)

    val preparer: UploadPreparer = UploadPreparer(app)

    val uploads: UploadCoordinator = UploadCoordinator(repository, preparer, scope)

    init {
        session.api = api
    }
}
