package app.docarchive.android.ui

import android.content.Context
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import app.docarchive.android.R
import app.docarchive.android.data.ApiError
import app.docarchive.android.data.InvalidServerAddress
import app.docarchive.android.data.UploadRejected

/** Text a ViewModel wants shown, resolved against resources only when it is drawn. */
sealed interface UiText {
    data class Res(@StringRes val id: Int, val args: List<Any> = emptyList()) : UiText
    data class Plural(@PluralsRes val id: Int, val count: Int, val args: List<Any> = listOf(count)) : UiText

    @Composable
    fun resolve(): String = when (this) {
        is Res -> stringResource(id, *args.toTypedArray())
        is Plural -> pluralStringResource(id, count, *args.toTypedArray())
    }

    fun resolve(context: Context): String = when (this) {
        is Res -> context.getString(id, *args.toTypedArray())
        is Plural -> context.resources.getQuantityString(id, count, *args.toTypedArray())
    }
}

/**
 * Every failure, said in the interface's voice: what happened and what to do next.
 * The backend's own `detail` strings are English and written for developers, so they
 * are mapped by status code rather than shown.
 */
fun Throwable.toUiText(): UiText = when (this) {
    is InvalidServerAddress -> UiText.Res(R.string.error_server_address)
    // A release build only speaks HTTPS (network_security_config); say so plainly
    // instead of claiming the server is down.
    // A TLS failure means something answered, just not over HTTPS (or with a certificate
    // the phone refuses): "the server isn't responding" would send people the wrong way.
    is ApiError.Network -> when (cause) {
        is java.net.UnknownServiceException -> UiText.Res(R.string.error_cleartext)
        is javax.net.ssl.SSLException -> UiText.Res(R.string.error_tls)
        else -> UiText.Res(R.string.error_network)
    }
    is ApiError.NotDocArchive -> UiText.Res(R.string.error_not_docarchive)
    is ApiError.InvalidCredentials -> UiText.Res(R.string.error_credentials)
    is ApiError.RateLimited -> UiText.Res(R.string.error_rate_limited)
    is ApiError.SessionExpired -> UiText.Res(R.string.error_expired)
    is ApiError.Http -> when (code) {
        404 -> UiText.Res(R.string.error_not_found)
        409 -> UiText.Res(R.string.error_user_exists)
        413 -> UiText.Res(R.string.error_too_large)
        415 -> UiText.Res(R.string.error_unsupported)
        400, 422 -> UiText.Res(R.string.error_rejected_input)
        in 500..599 -> UiText.Res(R.string.error_server, listOf(code))
        else -> UiText.Res(R.string.error_unexpected, listOf(code))
    }
    is UploadRejected -> when (reason) {
        UploadRejected.Reason.Unsupported -> UiText.Res(R.string.error_unsupported)
        UploadRejected.Reason.TooLarge -> UiText.Res(R.string.error_too_large)
        UploadRejected.Reason.Empty -> UiText.Res(R.string.error_empty_file)
        UploadRejected.Reason.Unreadable -> UiText.Res(R.string.error_unreadable)
    }
    else -> UiText.Res(R.string.error_unexpected_local)
}
