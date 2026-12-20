package app.habitlab.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.habitlab.sync.isUnencryptedRemote
import app.habitlab.sync.isValidQrLoginCode
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/** A desktop web app QR payload: which server to claim which one-time code on. */
internal data class QrLoginPayload(
    val url: String,
    val code: String,
)

/** Parses a scanned QR payload, or null when it is not one of our login codes. */
internal fun parseQrLoginPayload(raw: String): QrLoginPayload? {
    val obj =
        try {
            Json.parseToJsonElement(raw) as? JsonObject
        } catch (_: Exception) {
            return null
        } ?: return null
    val version = obj["v"] as? JsonPrimitive
    if (version == null || version.isString || version.intOrNull != 1) return null
    val url = (obj["url"] as? JsonPrimitive)?.contentOrNull ?: return null
    val code = (obj["code"] as? JsonPrimitive)?.contentOrNull ?: return null
    val base = url.trim().trimEnd('/')
    if (!base.startsWith("http://") && !base.startsWith("https://")) return null
    // The web app encodes location.origin. Never treat a path, credentials or a query as a server.
    val authority = base.substringAfter("://")
    if (authority.isBlank() || authority.any { it.isWhitespace() || it in "/\\@?#%" }) return null
    val parsed = runCatching { io.ktor.http.Url(base) }.getOrNull() ?: return null
    if (parsed.host.isBlank() || parsed.port !in 1..65535) return null
    if (!isValidQrLoginCode(code)) return null
    return QrLoginPayload(base, code.trim())
}

/** True on platforms with a camera scanner (Android); elsewhere only typed codes work. */
internal expect fun qrScanningAvailable(): Boolean

/**
 * Fills itself with the camera preview. Calls [onScanned] with the raw QR
 * text; returning true consumes the scan and pauses the preview, returning
 * false keeps scanning (for codes that are not ours).
 */
@Composable
internal expect fun QrScannerView(
    onScanned: (String) -> Boolean,
    modifier: Modifier,
)

internal fun qrSignInLabel(): String = if (qrScanningAvailable()) "Scan to sign in" else "Enter a sign-in code"

@Composable
internal fun QrLoginScreen(
    initialUrl: String,
    error: String?,
    busy: Boolean,
    formKey: Int,
    onClearError: () -> Unit,
    onSubmit: (String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    var manual by remember { mutableStateOf(!qrScanningAvailable()) }
    var awaitingNewCode by remember(formKey) { mutableStateOf(formKey > 0) }
    var scanned by remember(formKey) { mutableStateOf<QrLoginPayload?>(null) }
    var scanError by remember(formKey) { mutableStateOf(false) }
    var url by remember(formKey) { mutableStateOf(initialUrl) }
    var code by remember(formKey) { mutableStateOf("") }

    fun restart(typeCode: Boolean) {
        scanned = null
        awaitingNewCode = false
        scanError = false
        url = initialUrl
        code = ""
        manual = typeCode
        onClearError()
    }

    Dialog(
        onDismissRequest = { if (!busy) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false),
    ) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(
                Modifier
                    .fillMaxSize()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val result = if (manual) null else scanned
                Text(
                    if (manual) "Enter a sign-in code" else "Scan to sign in",
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.semantics { heading() },
                )
                if (result == null) {
                    Text(
                        "On your computer, open Rabit and go to Settings → Sign in on Android → Show QR code. " +
                            "Each code works once and expires in 5 minutes.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = muted,
                    )
                }
                if (manual) {
                    OutlinedTextField(
                        value = url,
                        onValueChange = {
                            url = it
                            onClearError()
                        },
                        label = { Text("Server address") },
                        singleLine = true,
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    val invalid = code.isNotEmpty() && !isValidQrLoginCode(code)
                    OutlinedTextField(
                        value = code,
                        onValueChange = {
                            code = it
                            onClearError()
                        },
                        label = { Text("Code") },
                        isError = invalid,
                        supportingText = {
                            Text(if (invalid) "Enter all 47 characters, starting with hlq_." else "Paste the code below the QR code.")
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else if (result == null && !awaitingNewCode) {
                    QrScannerView(
                        onScanned = { raw ->
                            val payload = parseQrLoginPayload(raw)
                            scanError = payload == null
                            if (payload != null) {
                                scanned = payload
                                onClearError()
                            }
                            payload != null
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else if (result != null) {
                    Text(
                        "Code scanned. Check that this address matches the Rabit website on your computer.",
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                    Text(result.url, style = MaterialTheme.typography.titleMedium, color = ink)
                }
                val address = result?.url ?: url.trim()
                val loginCode = result?.code ?: code.trim()
                if ((manual || result != null) && isUnencryptedRemote(address)) {
                    Text(
                        "This address is not encrypted. Use https:// unless the server is on your own home network.",
                        color = palette.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                val message = if (scanError) "That code is not a Rabit sign-in code. Try the one in web Settings." else error
                if (message != null) {
                    Text(
                        message,
                        color = palette.error,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
                    )
                }
                if (manual || result != null) {
                    Button(
                        onClick = { onSubmit(address, loginCode) },
                        enabled = address.isNotBlank() && isValidQrLoginCode(loginCode) && !busy,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(if (busy) "Signing in…" else "Sign in")
                    }
                }
                if (qrScanningAvailable()) {
                    val readyToScan = !manual && result == null && !awaitingNewCode
                    val action =
                        when {
                            manual -> "Use camera"
                            readyToScan -> "Enter code manually"
                            else -> "Scan again"
                        }
                    OutlinedButton(
                        onClick = { restart(typeCode = readyToScan) },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(action)
                    }
                }
                TextButton(onClick = onDismiss, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Cancel") }
            }
        }
    }
}
