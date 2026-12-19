package app.docarchive.android.ui.users

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.docarchive.android.R
import app.docarchive.android.data.NewUser
import app.docarchive.android.data.Repository
import app.docarchive.android.data.User
import app.docarchive.android.ui.UiText
import app.docarchive.android.ui.toUiText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class UsersViewModel(private val repo: Repository) : ViewModel() {

    data class Draft(
        val email: String = "",
        val password: String = "",
        val isAdmin: Boolean = false,
        val emailError: UiText? = null,
        val passwordError: UiText? = null,
        val error: UiText? = null,
        val creating: Boolean = false,
    )

    data class State(
        val users: List<User> = emptyList(),
        val loading: Boolean = true,
        val error: UiText? = null,
        val draft: Draft = Draft(),
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private val _created = Channel<User>(Channel.BUFFERED)
    val created: Flow<User> = _created.receiveAsFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            try {
                val users = repo.users()
                _state.update { it.copy(users = users, loading = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, error = e.toUiText()) }
            }
        }
    }

    fun setEmail(v: String) = editDraft { it.copy(email = v, emailError = null, error = null) }
    fun setPassword(v: String) = editDraft { it.copy(password = v, passwordError = null, error = null) }
    fun setAdmin(v: Boolean) = editDraft { it.copy(isAdmin = v) }
    fun resetDraft() = editDraft { Draft() }

    private fun editDraft(f: (Draft) -> Draft) = _state.update { it.copy(draft = f(it.draft)) }

    fun create() {
        val d = _state.value.draft
        if (d.creating) return
        // Check what the backend's schema checks (EmailStr, 8..128 chars) before the
        // round trip, so the message lands on the field that is wrong.
        val emailError = if (!EMAIL.matches(d.email.trim())) UiText.Res(R.string.users_email_invalid) else null
        val passwordError = if (d.password.length !in 8..128) UiText.Res(R.string.users_password_short) else null
        if (emailError != null || passwordError != null) {
            editDraft { it.copy(emailError = emailError, passwordError = passwordError) }
            return
        }
        editDraft { it.copy(creating = true, error = null) }
        viewModelScope.launch {
            try {
                val user = repo.createUser(NewUser(d.email.trim(), d.password, d.isAdmin))
                _state.update { it.copy(users = it.users + user, draft = Draft()) }
                _created.send(user)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                editDraft { it.copy(creating = false, error = e.toUiText()) }
            }
        }
    }

    private companion object {
        val EMAIL = Regex("""^[^@\s]+@[^@\s]+\.[^@\s]+$""")
    }
}
