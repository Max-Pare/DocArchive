package app.docarchive.android.ui.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.docarchive.android.data.ApiError
import app.docarchive.android.data.InvalidServerAddress
import app.docarchive.android.data.SessionManager
import app.docarchive.android.ui.UiText
import app.docarchive.android.ui.toUiText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class LoginViewModel(private val session: SessionManager, lastServer: String?) : ViewModel() {

    data class State(
        val server: String = "",
        /** A server that worked before is shown as a line of text, not a field to retype. */
        val serverLocked: Boolean = false,
        val email: String = "",
        val password: String = "",
        val busy: Boolean = false,
        val error: UiText? = null,
    ) {
        val cleartext: Boolean get() = server.trim().startsWith("http://", ignoreCase = true)
        val canSubmit: Boolean get() = server.isNotBlank() && email.isNotBlank() && password.isNotEmpty() && !busy
    }

    private val _state = MutableStateFlow(State(server = lastServer.orEmpty(), serverLocked = !lastServer.isNullOrBlank()))
    val state: StateFlow<State> = _state.asStateFlow()

    fun setServer(value: String) = _state.update { it.copy(server = value, error = null) }
    fun setEmail(value: String) = _state.update { it.copy(email = value, error = null) }
    fun setPassword(value: String) = _state.update { it.copy(password = value, error = null) }
    fun unlockServer() = _state.update { it.copy(serverLocked = false) }

    fun signIn() {
        val s = _state.value
        if (!s.canSubmit) return
        _state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                session.signIn(s.server, s.email, s.password)
                // Success replaces this screen entirely; nothing more to do here.
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Reopen the address for editing only when the address is the problem, and
                // clear the password only when it was wrong: a dropped connection is no reason
                // to make someone type it again.
                val serverProblem = e is ApiError.Network || e is ApiError.NotDocArchive || e is InvalidServerAddress
                _state.update {
                    it.copy(
                        busy = false,
                        error = e.toUiText(),
                        password = if (e is ApiError.InvalidCredentials) "" else it.password,
                        serverLocked = it.serverLocked && !serverProblem,
                    )
                }
            }
        }
    }
}
