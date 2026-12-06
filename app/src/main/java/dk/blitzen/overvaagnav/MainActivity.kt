package dk.blitzen.overvaagnav

import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import dagger.hilt.android.AndroidEntryPoint
import dk.blitzen.overvaagnav.ui.navigation.AppNavHost
import dk.blitzen.overvaagnav.ui.theme.OvervaagNavTheme

/** AppCompatActivity (ikke blot ComponentActivity), så per-app-sprog virker på Android 8–12. */
@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        setContent {
            OvervaagNavTheme {
                AppNavHost()
            }
        }
    }
}
