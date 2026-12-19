package app.docarchive.android.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface SessionState {
    /** Reading the saved session from disk. Lasts a few milliseconds. */
    data object Starting : SessionState

    data class SignedOut(val lastServer: String?, val reason: SignOutReason?) : SessionState

    data class SignedIn(val creds: Credentials, val user: User) : SessionState
}

enum class SignOutReason { Expired, UserChoice }

/**
 * Owns who is signed in. Everything per-user (lists, tags, downloaded originals) is
 * dropped through [onSignedOut] the moment that changes: this is a shared family
 * device, and the next person must not find the previous one's medical documents
 * sitting in a cache. The web client learned the same lesson (frontend AuthContext).
 */
class SessionManager(
    private val store: SessionStore,
    private val scope: CoroutineScope,
    private val onSignedOut: () -> Unit,
) {
    lateinit var api: ApiClient

    private val _state = MutableStateFlow<SessionState>(SessionState.Starting)
    val state: StateFlow<SessionState> = _state.asStateFlow()

    /** Read on every API call. */
    val credentials: Credentials?
        get() = (_state.value as? SessionState.SignedIn)?.creds

    suspend fun restore() {
        val saved = store.read()
        val apiBase = saved.apiBase
        val token = saved.token
        if (apiBase == null || token == null || saved.user == null) {
            _state.value = SessionState.SignedOut(apiBase?.let(ServerAddress::siteAddress), null)
            return
        }
        val creds = Credentials(apiBase, token)
        // Open straight into the archive with the saved user, then confirm the token in
        // the background. Offline, the archive explains it cannot reach the server; an
        // expired token comes back 401 and signs out through onSessionExpired.
        _state.value = SessionState.SignedIn(creds, saved.user)
        scope.launch {
            runCatching { api.me(creds) }.onSuccess { fresh ->
                if (credentials == creds) {
                    _state.value = SessionState.SignedIn(creds, fresh)
                    store.saveUser(fresh)
                }
            }
        }
    }

    /** Throws [ApiError] (or [InvalidServerAddress]) for the sign-in screen to explain. */
    suspend fun signIn(server: String, email: String, password: String) {
        val apiBase = ServerAddress.apiBase(server) ?: throw InvalidServerAddress()
        api.health(apiBase)
        val creds = api.login(apiBase, email, password)
        val user = api.me(creds)
        store.saveSignIn(creds, user)
        _state.value = SessionState.SignedIn(creds, user)
    }

    fun signOut(reason: SignOutReason = SignOutReason.UserChoice) {
        val server = credentials?.apiBase?.let(ServerAddress::siteAddress)
            ?: (_state.value as? SessionState.SignedOut)?.lastServer
        _state.value = SessionState.SignedOut(server, reason)
        onSignedOut()
        scope.launch { store.clearSignIn() }
    }

    /** Called by [ApiClient] on a 401. Ignores stale calls made with a token already replaced. */
    fun onSessionExpired(creds: Credentials) {
        if (credentials?.token == creds.token) signOut(SignOutReason.Expired)
    }
}

class InvalidServerAddress : Exception("invalid server address")
