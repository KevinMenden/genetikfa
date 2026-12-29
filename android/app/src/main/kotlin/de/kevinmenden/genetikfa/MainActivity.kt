package de.kevinmenden.genetikfa

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import de.kevinmenden.genetikfa.ui.RootScreen
import de.kevinmenden.genetikfa.ui.Tab
import de.kevinmenden.genetikfa.ui.theme.GenetikTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as GenetikApp).container
        // Start-Tab für Tests: adb shell am start -n …/.MainActivity --es tab visuals
        val tab = Tab.entries.firstOrNull { it.key == intent.getStringExtra("tab") } ?: Tab.TODAY
        setContent {
            GenetikTheme { RootScreen(container, initialTab = tab) }
        }
    }
}
