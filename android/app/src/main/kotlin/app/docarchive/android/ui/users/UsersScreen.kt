@file:OptIn(ExperimentalMaterial3Api::class)

package app.docarchive.android.ui.users

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.docarchive.android.R
import app.docarchive.android.ui.LocalContainer
import app.docarchive.android.ui.LocalSnackbar
import app.docarchive.android.ui.components.LinedField
import app.docarchive.android.ui.components.Notice
import app.docarchive.android.ui.components.PrimaryButton
import app.docarchive.android.ui.components.SecondaryButton
import app.docarchive.android.ui.theme.Archive
import app.docarchive.android.util.ItalianDates
import java.time.ZoneId

@Composable
fun UsersScreen(onBack: () -> Unit) {
    val container = LocalContainer.current
    val vm: UsersViewModel = viewModel { UsersViewModel(container.repository) }
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = LocalSnackbar.current
    val context = LocalContext.current
    val c = Archive.colors
    var adding by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(vm) {
        vm.created.collect { user ->
            adding = false
            snackbar.showSnackbar(context.getString(R.string.users_created, user.email))
        }
    }

    Scaffold(
        containerColor = c.paper,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.users_title), style = MaterialTheme.typography.headlineSmall) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = c.paper,
                    titleContentColor = c.ink,
                    navigationIconContentColor = c.ink,
                ),
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { vm.resetDraft(); adding = true },
                containerColor = c.timbro,
                contentColor = c.onTimbro,
                shape = RoundedCornerShape(8.dp),
                icon = { Icon(Icons.Outlined.PersonAdd, contentDescription = null) },
                text = { Text(stringResource(R.string.users_add), style = MaterialTheme.typography.labelLarge) },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(top = padding.calculateTopPadding()),
            contentPadding = PaddingValues(bottom = padding.calculateBottomPadding() + 96.dp),
        ) {
            item {
                Text(
                    stringResource(R.string.users_privacy),
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.inkSoft,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
                Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 8.dp).height(2.dp).background(c.ink))
            }
            when {
                state.loading && state.users.isEmpty() -> item {
                    Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = c.timbro)
                    }
                }
                state.error != null -> item {
                    Column(Modifier.padding(16.dp)) {
                        Notice(state.error!!.resolve(), error = true)
                        Spacer(Modifier.height(12.dp))
                        SecondaryButton(stringResource(R.string.action_retry), vm::load)
                    }
                }
            }
            itemsIndexed(state.users, key = { _, u -> u.id }) { i, user ->
                val since = ItalianDates.short(user.createdAt.atZoneSameInstant(ZoneId.systemDefault()).toLocalDate())
                val role = stringResource(if (user.isAdmin) R.string.users_role_admin else R.string.users_role_user)
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(if (i % 2 == 1) c.band else c.paper)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    Text(user.email, style = MaterialTheme.typography.titleMedium, color = c.ink)
                    Text(stringResource(R.string.users_since, role, since), style = MaterialTheme.typography.bodySmall, color = c.inkSoft)
                }
            }
        }
    }

    if (adding) {
        NewUserSheet(
            draft = state.draft,
            onEmail = vm::setEmail,
            onPassword = vm::setPassword,
            onAdmin = vm::setAdmin,
            onCreate = vm::create,
            onDismiss = { adding = false },
        )
    }
}

@Composable
private fun NewUserSheet(
    draft: UsersViewModel.Draft,
    onEmail: (String) -> Unit,
    onPassword: (String) -> Unit,
    onAdmin: (Boolean) -> Unit,
    onCreate: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = Archive.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.paper,
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Text(stringResource(R.string.users_new_title), style = MaterialTheme.typography.headlineSmall, color = c.ink)
            LinedField(
                value = draft.email,
                onValueChange = onEmail,
                label = stringResource(R.string.users_email),
                isError = draft.emailError != null,
                supporting = draft.emailError?.resolve(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next, autoCorrectEnabled = false),
            )
            LinedField(
                value = draft.password,
                onValueChange = onPassword,
                label = stringResource(R.string.users_password),
                isError = draft.passwordError != null,
                supporting = draft.passwordError?.resolve() ?: stringResource(R.string.users_password_hint),
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done, autoCorrectEnabled = false),
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .toggleable(value = draft.isAdmin, role = Role.Switch, onValueChange = onAdmin),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.users_admin), style = MaterialTheme.typography.titleMedium, color = c.ink)
                    Text(stringResource(R.string.users_admin_hint), style = MaterialTheme.typography.bodySmall, color = c.inkSoft)
                }
                Switch(
                    checked = draft.isAdmin,
                    onCheckedChange = null,
                    colors = SwitchDefaults.colors(
                        checkedTrackColor = c.timbro,
                        checkedThumbColor = c.onTimbro,
                        uncheckedTrackColor = c.band,
                        uncheckedBorderColor = c.inkSoft,
                        uncheckedThumbColor = c.inkSoft,
                    ),
                )
            }
            draft.error?.let { Notice(it.resolve(), error = true) }
            PrimaryButton(
                text = stringResource(if (draft.creating) R.string.users_creating else R.string.users_create),
                onClick = onCreate,
                busy = draft.creating,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
