package app.docarchive.android.ui.login

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.docarchive.android.R
import app.docarchive.android.data.SignOutReason
import app.docarchive.android.ui.LocalContainer
import app.docarchive.android.ui.components.BrandStamp
import app.docarchive.android.ui.components.LinedField
import app.docarchive.android.ui.components.Notice
import app.docarchive.android.ui.components.PrimaryButton
import app.docarchive.android.ui.theme.Archive
import java.time.LocalDate

@Composable
fun LoginScreen(lastServer: String?, reason: SignOutReason?) {
    val container = LocalContainer.current
    val vm: LoginViewModel = viewModel { LoginViewModel(container.session, lastServer) }
    val state by vm.state.collectAsStateWithLifecycle()
    val c = Archive.colors
    val focus = LocalFocusManager.current
    var showPassword by rememberSaveable { mutableStateOf(false) }
    val today = remember { LocalDate.now() }

    Column(
        Modifier
            .fillMaxSize()
            .background(c.paper)
            .safeDrawingPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(56.dp))
        BrandStamp(today)
        Spacer(Modifier.height(20.dp))
        Text(
            stringResource(R.string.login_tagline),
            style = MaterialTheme.typography.bodyLarge,
            color = c.inkSoft,
        )
        Spacer(Modifier.height(40.dp))

        Column(Modifier.widthIn(max = 440.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            if (reason == SignOutReason.Expired && state.error == null) {
                Notice(stringResource(R.string.error_expired))
            }

            if (state.serverLocked) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.login_server), style = MaterialTheme.typography.labelMedium, color = c.inkSoft)
                        Text(state.server, style = MaterialTheme.typography.bodyLarge, color = c.ink)
                    }
                    TextButton(onClick = vm::unlockServer) {
                        Text(stringResource(R.string.login_server_change), color = c.timbro)
                    }
                }
            } else {
                LinedField(
                    value = state.server,
                    onValueChange = vm::setServer,
                    label = stringResource(R.string.login_server),
                    placeholder = stringResource(R.string.login_server_hint),
                    supporting = if (state.cleartext) stringResource(R.string.login_cleartext_warning) else stringResource(R.string.login_server_help),
                    isError = state.cleartext,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next, autoCorrectEnabled = false),
                    keyboardActions = KeyboardActions(onNext = { focus.moveFocus(FocusDirection.Down) }),
                )
            }

            LinedField(
                value = state.email,
                onValueChange = vm::setEmail,
                label = stringResource(R.string.login_email),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next, autoCorrectEnabled = false),
                keyboardActions = KeyboardActions(onNext = { focus.moveFocus(FocusDirection.Down) }),
            )

            LinedField(
                value = state.password,
                onValueChange = vm::setPassword,
                label = stringResource(R.string.login_password),
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Go, autoCorrectEnabled = false),
                keyboardActions = KeyboardActions(onGo = { focus.clearFocus(); vm.signIn() }),
                trailing = {
                    IconButton(onClick = { showPassword = !showPassword }) {
                        Icon(
                            if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                            contentDescription = stringResource(if (showPassword) R.string.login_hide_password else R.string.login_show_password),
                            tint = c.inkSoft,
                        )
                    }
                },
            )

            state.error?.let { Notice(it.resolve(), error = true) }

            PrimaryButton(
                text = stringResource(if (state.busy) R.string.login_submitting else R.string.login_submit),
                onClick = { focus.clearFocus(); vm.signIn() },
                enabled = state.canSubmit,
                busy = state.busy,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(32.dp))
    }
}
