package com.easyiptv.player

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import android.net.wifi.WifiManager
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private const val CUSTOM_SERVER = "diagnostic_custom_origin"

@Composable
internal fun ConnectionDiagnosticsDialog(prefs: SharedPreferences, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var custom by remember { mutableStateOf(prefs.getString(CUSTOM_SERVER, "").orEmpty()) }
    var error by remember { mutableStateOf("") }
    var running by remember { mutableStateOf<Job?>(null) }
    var seconds by remember { mutableIntStateOf(0) }
    var report by remember { mutableStateOf("") }
    val actionFocus = remember { FocusRequester() }
    val configuration = LocalConfiguration.current
    val useRemote = BuildConfig.TV_ARTWORK ||
        (configuration.uiMode and Configuration.UI_MODE_TYPE_MASK) == Configuration.UI_MODE_TYPE_TELEVISION ||
        configuration.touchscreen == Configuration.TOUCHSCREEN_NOTOUCH
    val playlist = remember { PlaylistStore.load(prefs).getOrNull(PlaylistStore.activeIndex(prefs)) }
    val provider = remember(playlist) {
        playlist?.let { diagnosticTarget(if (it.type == "m3u") it.url else it.host, "http") }
    }
    fun wifi(): String = try {
        val manager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val rssi = manager?.connectionInfo?.rssi
        if (manager?.isWifiEnabled == true && rssi != null && rssi in -126..-1) "$rssi dBm" else "Unavailable"
    } catch (_: Exception) { "Unavailable" }

    fun start(onlyCustom: Boolean) {
        val target = diagnosticTarget(custom)
        if ((custom.isNotBlank() || onlyCustom) && target == null) {
            error = "Enter a valid IP address, domain or HTTP(S) URL (optional port)."
            return
        }
        error = ""
        if (target != null) {
            custom = target.origin
            prefs.edit().putString(CUSTOM_SERVER, target.origin).apply()
        }
        val targets = buildList {
            if (!onlyCustom) {
                add("Google" to DiagnosticTarget("https", "www.google.com", 443))
                add("Cloudflare" to DiagnosticTarget("https", "www.cloudflare.com", 443))
                provider?.let { add("Configured provider" to it) }
            }
            target?.let { add("Custom server" to it) }
        }
        report = ""
        seconds = 0
        val initialWifi = wifi()
        running = scope.launch {
            try {
                val results = runConnectionDiagnostics(targets) { seconds = it }
                report = "RYZOD connection diagnostics\nWi-Fi signal: $initialWifi (start), ${wifi()} (end)\n" +
                    (if (!onlyCustom && provider == null) "Configured provider: not available\n" else "") +
                    results.joinToString("\n\n") { it.report() } +
                    "\n\nICMP may be blocked by a host or device; no reply is not proof of network loss. TCP measures connection setup, not stream quality. HTTP HEAD tests only the server origin (three checks); any HTTP response, including 403 or 404, means an HTTP server answered. No playlist or login data was requested."
            } finally {
                running = null
            }
        }
    }
    AlertDialog(
        onDismissRequest = { running?.cancel(); onClose() },
        title = { Text("60-second connection test") },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Tests Google, Cloudflare, your configured provider and an optional custom server. No TV stream is opened.")
                if (running != null) {
                    Text("Testing… $seconds / 60 seconds")
                    LinearProgressIndicator(progress = { seconds / 60f }, modifier = Modifier.fillMaxWidth())
                    FocusButton(
                        onClick = { running?.cancel(); report = "Test cancelled." },
                        modifier = Modifier.focusRequester(actionFocus).focusProperties { canFocus = true }
                    ) { Text("Cancel test") }
                } else {
                    FocusButton(onClick = { start(false) }, modifier = Modifier.focusRequester(actionFocus).focusProperties { canFocus = true }) {
                        Text("Start full test")
                    }
                    val updateCustom: (String) -> Unit = { custom = it; error = "" }
                    // A native editor can launch the Fire TV IME as soon as focus moves onto it.
                    if (useRemote) {
                        TvTextField(custom, updateCustom, "Custom server (optional)",
                            modifier = Modifier.fillMaxWidth(), placeholder = "Press OK to enter an address")
                    } else {
                        OutlinedTextField(value = custom, onValueChange = updateCustom,
                            singleLine = true, label = { Text("Custom server (optional)") },
                            placeholder = { Text("IP, domain or URL") }, modifier = Modifier.fillMaxWidth())
                    }
                    if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error)
                    FocusButton(onClick = { start(true) }, enabled = custom.isNotBlank()) {
                        Text("Test custom server only")
                    }
                    TextButton(enabled = custom.isNotEmpty(), onClick = {
                        custom = ""
                        error = ""
                        prefs.edit().remove(CUSTOM_SERVER).apply()
                        actionFocus.requestFocus()
                    }) { Text("Clear saved custom server") }
                }
                LaunchedEffect(running != null) {
                    withFrameNanos {}
                    actionFocus.requestFocus()
                }
                if (report.isNotEmpty()) {
                    Text(report)
                    TextButton(onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("RYZOD diagnostics", report))
                    }) { Text("Copy diagnostic report") }
                }
            }
        },
        confirmButton = { TextButton(onClick = { running?.cancel(); onClose() }) { Text("Close") } }
    )
}
