package cz.foxel.cleanos

import android.content.pm.ApplicationInfo
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels

class MainActivity : ComponentActivity() {
    private val model: Model by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val debuggable = applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        if (debuggable && savedInstanceState == null) intent.getIntExtra("port", 0).takeIf { it > 0 }?.let(model::connectPort)
        val start = Tab.entries.getOrElse(intent.getIntExtra("tab", 0)) { Tab.HOME }
        setContent { CleanTheme { CleanApp(model, start) } }
    }

    override fun onResume() {
        super.onResume()
        model.refreshGoogle()
        if (model.link == Link.OFF) model.connect()
    }
}
