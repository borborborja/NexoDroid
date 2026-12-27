package org.fweardroid.receiver

import android.os.Bundle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch
import org.fweardroid.core.Issue
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent

class MainActivity : ComponentActivity() {
    private val engine get() = (application as ReceiverApp).engine
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        engine.catalog.selectLanguage(resources.configuration.locales[0])
        setContent { ReceiverScreen(engine) }
        // Only a resumed, visible Activity may launch Android's package confirmation UI.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                engine.confirmation.collect { confirm ->
                    if (confirm != null && engine.confirmation.compareAndSet(confirm, null)) {
                        runCatching { startActivity(confirm) }.onFailure { engine.finishInstall(false, Issue.NO_INSTALLER) }
                    }
                }
            }
        }
    }
    override fun onResume() { super.onResume(); engine.refreshInventory() }
    override fun onStart() { super.onStart(); engine.foreground(true) }
    override fun onStop() { engine.foreground(false); super.onStop() }
}
