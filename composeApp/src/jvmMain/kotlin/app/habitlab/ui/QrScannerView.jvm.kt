package app.habitlab.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

internal actual fun qrScanningAvailable(): Boolean = false

@Composable
internal actual fun QrScannerView(
    onScanned: (String) -> Boolean,
    modifier: Modifier,
) {
    Text(
        "Camera scanning is only on Android.",
        color = muted,
        style = MaterialTheme.typography.bodyMedium,
        modifier = modifier,
    )
}
