package com.easyiptv.player

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 36], qualifiers = "w960dp-h540dp-land-television-notouch")
@OptIn(ExperimentalTestApi::class)
class ConnectionDiagnosticsDialogTest {
    @get:Rule val ui = createComposeRule()

    @Test fun remoteNeedsExplicitConfirmationBeforeEditingServer() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("diagnostic-remote", Context.MODE_PRIVATE)
        prefs.edit().putString("diagnostic_custom_origin", "https://example.org:443").commit()
        ui.setContent {
            MaterialTheme { ConnectionDiagnosticsDialog(prefs) {} }
        }
        val start = ui.onNodeWithText("Start full test")
        val server = ui.onNodeWithText("Custom server (optional)")
        val keyboard = ui.onNodeWithTag("ryzod-keyboard")
        start.assertIsDisplayed().assertIsFocused()
        ui.onNode(hasSetTextAction()).assertDoesNotExist()
        keyboard.assertDoesNotExist()
        start.performKeyInput { pressKey(Key.DirectionDown) }
        server.assertIsFocused()
        keyboard.assertDoesNotExist()
        server.performKeyInput { pressKey(Key.DirectionCenter) }
        keyboard.assertIsDisplayed()
        ui.onNodeWithText("DONE").performClick()
        keyboard.assertDoesNotExist()
        server.assertIsFocused()
        server.performKeyInput { pressKey(Key.DirectionUp) }
        start.assertIsFocused()
    }
}
