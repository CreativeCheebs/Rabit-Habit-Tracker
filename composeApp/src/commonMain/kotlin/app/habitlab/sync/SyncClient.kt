package app.habitlab.sync

import app.habitlab.db.HabitDatabase
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.long
import kotlin.coroutines.cancellation.CancellationException

const val SYNC_MODE_KEY = "sync_mode"
const val SYNC_MODE_SERVER = "server"
const val SYNC_MODE_OFFLINE = "offline"
const val SYNC_URL_KEY = "sync_url"
const val SYNC_ACCOUNT_KEY = "sync_account"
const val SYNC_TOKEN_KEY = "sync_token"

private val syncJson = Json { ignoreUnknownKeys = true }

/** True for a plain http:// address that is not a home/local network one, where traffic would cross the internet unencrypted. */
fun isUnencryptedRemote(url: String): Boolean {
    val text = url.trim().lowercase()
    if (!text.startsWith("http://")) return false
    val host = text.removePrefix("http://").substringBefore('/').substringBefore(':')
    if (host.isEmpty() || host == "localhost" || host.endsWith(".local") || !host.contains('.')) return false
    val parts = host.split('.').map { it.toIntOrNull() }
    if (parts.size == 4 && parts.all { it != null }) {
        val a = parts[0]!!
        val b = parts[1]!!
        return !(a == 10 || a == 127 || (a == 192 && b == 168) || (a == 172 && b in 16..31) || (a == 169 && b == 254))
    }
    return true
}

sealed interface SyncOutcome {
    data class Success(
        val received: Int,
        val sent: Int,
    ) : SyncOutcome

    data object NotConfigured : SyncOutcome

    data class LocalProblem(
        val message: String,
    ) : SyncOutcome

    data class Unreachable(
        val message: String,
    ) : SyncOutcome

    data class ServerRefused(
        val status: Int,
        val message: String,
    ) : SyncOutcome
}

sealed class SignInProblem(
    message: String,
) : Exception(message) {
    class Rejected : SignInProblem("The server did not accept that username or password.")

    class Unreachable(
        val url: String,
    ) : SignInProblem("Can't reach the sync server at $url.")

    class ServerError(
        val status: Int,
    ) : SignInProblem("The server answered $status.")

    /** The server explained itself, e.g. "That username is taken." */
    class Refused(
        message: String,
    ) : SignInProblem(message)

    /** Signing in elsewhere would replace the data this phone holds for [account]; the user must agree first. */
    class SwitchNeedsConfirmation(
        val account: String,
        val url: String,
    ) : SignInProblem("This phone is connected to $account at $url. Switching replaces its habits with the new account's.")
}

/** A claimed QR session that still needs the user's switch confirmation before it replaces this phone's data. */
class QrSwitchNeedsConfirmation(
    val account: String,
    val url: String,
    val newBase: String,
    val newAccount: String,
    val newToken: String,
) : SignInProblem("This phone is connected to $account at $url. Switching replaces its habits with the new account's.")

private val QrLoginCodeFormat = Regex("hlq_[A-Za-z0-9_-]{43}")

/** True for a single-use QR login code minted by the signed-in desktop web app. */
internal fun isValidQrLoginCode(code: String): Boolean = code.trim().matches(QrLoginCodeFormat)

/**
 * Device side of the guide's one-call sync: export own changes, POST them,
 * apply the answer, then advance token and pushed only on success so a failed
 * sync simply repeats next time.
 */
class SyncClient(
    private val db: HabitDatabase,
    private val http: HttpClient,
) {
    fun mode(): String? = db.metaValue(SYNC_MODE_KEY)

    fun setMode(mode: String) = db.setMetaValue(SYNC_MODE_KEY, mode)

    fun serverUrl(): String? = db.metaValue(SYNC_URL_KEY)

    fun account(): String? = db.metaValue(SYNC_ACCOUNT_KEY)

    /** Signs in, or with [create] first creates the account on the server (which also signs in). */
    suspend fun signIn(
        url: String,
        username: String,
        password: String,
        create: Boolean = false,
        replaceLocalData: Boolean = false,
    ): String {
        val base = url.trim().trimEnd('/')
        require(base.startsWith("http://") || base.startsWith("https://")) {
            "The server address must start with http:// or https://."
        }
        val previousAccount = account()
        val previousUrl = serverUrl()
        val switching = previousAccount != null && (previousUrl != base || previousAccount != username)
        if (switching && !replaceLocalData) throw SignInProblem.SwitchNeedsConfirmation(previousAccount!!, previousUrl ?: "")
        val body =
            JsonObject(
                mapOf("username" to JsonPrimitive(username), "password" to JsonPrimitive(password)),
            )
        val (account, token) =
            postSession(
                path = "$base/api/${if (create) "register" else "sign-in"}",
                base = base,
                body = body,
                unauthorized = { SignInProblem.Rejected() },
                refuseWithDetail = create,
            )
        storeSession(base, account, token, switching, previousUrl, previousAccount)
        return account
    }

    /**
     * Signs in with a single-use QR login code shown on the signed-in desktop
     * web app. The code burns on first use and expires after 5 minutes.
     */
    suspend fun signInWithLoginCode(
        url: String,
        code: String,
        replaceLocalData: Boolean = false,
    ): String {
        val base = url.trim().trimEnd('/')
        require(base.startsWith("http://") || base.startsWith("https://")) {
            "The server address must start with http:// or https://."
        }
        val trimmed = code.trim()
        require(isValidQrLoginCode(trimmed)) {
            "That QR code was not recognized. Show a new one on the web app and try again."
        }
        val (account, token) =
            postSession(
                path = "$base/api/login-code/claim",
                base = base,
                body = JsonObject(mapOf("code" to JsonPrimitive(trimmed))),
                unauthorized = { SignInProblem.Refused("That QR code has expired or was already used. Show a new one and try again.") },
                refuseWithDetail = true,
            )
        val previousAccount = account()
        val previousUrl = serverUrl()
        val switching = previousAccount != null && (previousUrl != base || previousAccount != account)
        if (switching && !replaceLocalData) throw QrSwitchNeedsConfirmation(previousAccount!!, previousUrl ?: "", base, account, token)
        storeSession(base, account, token, switching, previousUrl, previousAccount)
        return account
    }

    /**
     * Completes a QR sign-in after the user confirmed replacing this phone's
     * data. Call only with a session freshly returned by [signInWithLoginCode].
     */
    fun completeQrSignIn(
        base: String,
        account: String,
        token: String,
    ) {
        clearLocalData()
        db.setMetaValue(SYNC_URL_KEY, base)
        db.setMetaValue(SYNC_ACCOUNT_KEY, account)
        db.setMetaValue(SYNC_TOKEN_KEY, token)
        db.setMetaValue(SYNC_MODE_KEY, SYNC_MODE_SERVER)
    }

    private suspend fun postSession(
        path: String,
        base: String,
        body: JsonObject,
        unauthorized: () -> SignInProblem,
        refuseWithDetail: Boolean,
    ): Pair<String, String> {
        val response =
            try {
                http.post(path) {
                    contentType(ContentType.Application.Json)
                    setBody(body.toString())
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                throw SignInProblem.Unreachable(base)
            }
        if (!response.status.isSuccess()) {
            if (response.status.value == 401) throw unauthorized()
            val detail =
                try {
                    ((syncJson.parseToJsonElement(response.bodyAsText()) as? JsonObject)?.get("error") as? JsonPrimitive)?.content
                } catch (
                    e: Exception,
                ) {
                    null
                }
            if ((refuseWithDetail || response.status.value == 429) && detail != null) throw SignInProblem.Refused(detail)
            throw SignInProblem.ServerError(response.status.value)
        }
        try {
            val parsed = syncJson.parseToJsonElement(response.bodyAsText()) as JsonObject
            val account = parsed["account"] as JsonPrimitive
            val token = parsed["accessToken"] as JsonPrimitive
            require(account.isString && account.content.isNotBlank() && token.isString && token.content.isNotBlank())
            return account.content to token.content
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw SignInProblem.Refused("The server's answer was not understood. Check the address.")
        }
    }

    private fun storeSession(
        base: String,
        account: String,
        token: String,
        switching: Boolean,
        previousUrl: String?,
        previousAccount: String?,
    ) {
        // Sync positions belong to one server+account. Keeping the old token
        // would ask a different server for "changes after N" and get nothing.
        if (switching) {
            clearLocalData()
        } else if (previousUrl != base || previousAccount != account) {
            db.setMetaValue("token", "0")
            db.setMetaValue("pushed", "0")
        }
        db.setMetaValue(SYNC_URL_KEY, base)
        db.setMetaValue(SYNC_ACCOUNT_KEY, account)
        db.setMetaValue(SYNC_TOKEN_KEY, token)
        db.setMetaValue(SYNC_MODE_KEY, SYNC_MODE_SERVER)
    }

    /**
     * Drops every synced row and stamp with the change triggers muted, so the
     * removal is not recorded as deletes to push, then restarts the sync position.
     */
    private fun clearLocalData() {
        db.transaction {
            db.setMetaValue("applying", "1")
            try {
                db.schemaQueries.deleteAllTrackerEntries()
                db.schemaQueries.deleteAllTrackers()
                db.schemaQueries.deleteAllCheckIns()
                db.schemaQueries.deleteAllRunHabits()
                db.schemaQueries.deleteAllGoals()
                db.schemaQueries.deleteAllRuns()
                db.schemaQueries.deleteAllHabits()
                db.schemaQueries.deleteAllFieldStamps()
                db.setMetaValue("token", "0")
                db.setMetaValue("pushed", "0")
            } finally {
                db.setMetaValue("applying", "0")
            }
        }
    }

    suspend fun syncOnce(onProgress: (downloaded: Long, total: Long?) -> Unit = { _, _ -> }): SyncOutcome {
        val base = serverUrl() ?: return SyncOutcome.NotConfigured
        val account = account() ?: return SyncOutcome.NotConfigured
        val authToken = db.metaValue(SYNC_TOKEN_KEY) ?: return SyncOutcome.NotConfigured
        val device: String
        val token: Long
        val changes: List<SyncChange>
        val upto: Long
        try {
            device = db.metaValue("device") ?: error("sync_meta.device is missing")
            token = db.metaValue("token")?.toLongOrNull() ?: 0L
            val exported = exportChanges(db)
            changes = exported.changes
            upto = exported.upto
        } catch (e: Exception) {
            return SyncOutcome.LocalProblem("This phone's data could not be read: ${e.message}")
        }
        val request =
            JsonObject(
                mapOf(
                    "device" to JsonPrimitive(device),
                    "token" to JsonPrimitive(token),
                    "changes" to kotlinx.serialization.json.JsonArray(changes.map { it.toWire() }),
                ),
            )
        val response =
            try {
                http.post("$base/api/sync") {
                    header("X-Account-Id", account)
                    header("Authorization", "Bearer $authToken")
                    contentType(ContentType.Application.Json)
                    setBody(request.toString())
                }
            } catch (e: Exception) {
                return SyncOutcome.Unreachable("Can't reach the sync server at $base.")
            }
        if (!response.status.isSuccess()) {
            return SyncOutcome.ServerRefused(response.status.value, "The server answered ${response.status.value}.")
        }
        val total = response.headers["X-Sync-Byte-Size"]?.toLongOrNull()
        onProgress(0, total)
        val text =
            try {
                response.bodyAsText()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return SyncOutcome.Unreachable("The download was interrupted. Try syncing again.")
            }
        onProgress(text.length.toLong(), total)
        if (serverUrl() != base || account() != account || db.metaValue(SYNC_TOKEN_KEY) != authToken) {
            return SyncOutcome.NotConfigured
        }
        return try {
            val parsed = syncJson.parseToJsonElement(text) as JsonObject
            val serverToken = (parsed["token"] as JsonPrimitive).long
            val incoming =
                (parsed["changes"] as kotlinx.serialization.json.JsonArray).map {
                    syncChangeFromWire(it as JsonObject)
                }
            applyChanges(db, incoming)
            db.setMetaValue("token", serverToken.toString())
            markExported(db, upto)
            SyncOutcome.Success(received = incoming.size, sent = changes.size)
        } catch (e: Exception) {
            SyncOutcome.LocalProblem("This phone's data could not be updated: ${e.message}")
        }
    }

    private fun HabitDatabase.metaValue(key: String): String? = schemaQueries.selectMetaValue(key).executeAsOneOrNull()

    private fun HabitDatabase.setMetaValue(
        key: String,
        value: String,
    ) {
        schemaQueries.upsertMetaValue(key, value)
    }
}
