package app.tonlage

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.tonlage.ui.TonlageApp

class MainActivity : ComponentActivity() {
    private val core: AppCore by viewModels {
        viewModelFactory { initializer { AppCore(application) } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { TonlageApp(core) }
    }

    override fun onStop() {
        super.onStop()
        core.verlassen()
    }
}
