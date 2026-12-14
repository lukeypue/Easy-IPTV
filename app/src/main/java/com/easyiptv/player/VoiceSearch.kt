package com.easyiptv.player

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import kotlinx.coroutines.delay

@Composable
internal fun VoiceSearchButton(onSearch: (String) -> Unit) {
    val fireTv = Build.MANUFACTURER.equals("Amazon", ignoreCase = true)
    var showInstructions by remember { mutableStateOf(false) }
    var dictating by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull { it.isNotBlank() }?.let { onSearch(it.trim()) }
        }
    }
    fun openVoiceSearch() {
        if (fireTv) {
            showInstructions = true
            return
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PROMPT, "Say a movie, show or channel")
        try {
            launcher.launch(intent)
        } catch (_: ActivityNotFoundException) {
            showInstructions = true
        } catch (_: SecurityException) {
            showInstructions = true
        }
    }
    FocusButton(onClick = ::openVoiceSearch) {
        Icon(Icons.Filled.Mic, contentDescription = "Voice search")
        if (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 600) {
            Text("Voice search")
        }
    }
    if (showInstructions) {
        val open = remember { FocusRequester() }
        AlertDialog(
            onDismissRequest = { showInstructions = false },
            title = { Text("Voice search") },
            text = {
                Text(if (fireTv)
                    "Select Open keyboard. If the keyboard offers dictation, hold the remote mic while you speak, then release it. RYZOD searches the words you enter. If Alexa opens, press Back and use the QWERTY keyboard."
                else "Open the device keyboard and select its microphone if available. Say a title or channel, then finish dictation to search.")
            },
            confirmButton = {
                FocusButton(onClick = { showInstructions = false; dictating = true },
                    modifier = Modifier.focusRequester(open).focusProperties { canFocus = true }) {
                    Text("Open keyboard")
                }
                LaunchedEffect(Unit) { withFrameNanos {}; open.requestFocus() }
            },
            dismissButton = { TextButton(onClick = { showInstructions = false }) { Text("Cancel") } }
        )
    }
    if (dictating) {
        val field = remember { FocusRequester() }
        var input by remember { mutableStateOf(TextFieldValue()) }
        fun submit() {
            if (!dictating || input.text.isBlank()) return
            dictating = false
            onSearch(input.text.trim())
        }
        AlertDialog(
            onDismissRequest = { dictating = false },
            title = { Text("Voice search") },
            text = {
                Column {
                    OutlinedTextField(value = input, onValueChange = { input = it }, singleLine = true,
                        label = { Text("Say a movie, show or channel") },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { submit() }),
                        modifier = Modifier.fillMaxWidth().focusRequester(field))
                    LaunchedEffect(Unit) { withFrameNanos {}; field.requestFocus() }
                    // Wait for the IME to commit the phrase. Partial dictation can change.
                    LaunchedEffect(input.text, input.composition) {
                        if (input.composition == null && input.text.isNotBlank()) {
                            delay(1_800L)
                            submit()
                        }
                    }
                }
            },
            confirmButton = { TextButton(enabled = input.text.isNotBlank(), onClick = ::submit) { Text("Search") } },
            dismissButton = { TextButton(onClick = { dictating = false }) { Text("Cancel") } }
        )
    }
}
