package app.docarchive.android.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

private val Context.sessionDataStore: DataStore<Preferences> by preferencesDataStore("session")

/** What survives an app restart: the server, the sealed token, and who it belongs to. */
class SessionStore(context: Context, private val cipher: TokenCipher) {
    private val store = context.applicationContext.sessionDataStore

    data class Saved(val apiBase: HttpUrl?, val token: String?, val user: User?)

    suspend fun read(): Saved {
        val prefs = store.data.first()
        return Saved(
            apiBase = prefs[API_BASE]?.toHttpUrlOrNull(),
            token = prefs[TOKEN]?.let(cipher::decrypt),
            user = prefs[USER]?.let { runCatching { ApiJson.decodeFromString(User.serializer(), it) }.getOrNull() },
        )
    }

    suspend fun saveSignIn(creds: Credentials, user: User) {
        store.edit {
            it[API_BASE] = creds.apiBase.toString()
            it[TOKEN] = cipher.encrypt(creds.token)
            it[USER] = ApiJson.encodeToString(User.serializer(), user)
        }
    }

    suspend fun saveUser(user: User) {
        store.edit { it[USER] = ApiJson.encodeToString(User.serializer(), user) }
    }

    /** Forget who was signed in, but keep the server address to pre-fill the next sign-in. */
    suspend fun clearSignIn() {
        store.edit {
            it.remove(TOKEN)
            it.remove(USER)
        }
    }

    private companion object {
        val API_BASE = stringPreferencesKey("api_base")
        val TOKEN = stringPreferencesKey("token_sealed")
        val USER = stringPreferencesKey("user")
    }
}
