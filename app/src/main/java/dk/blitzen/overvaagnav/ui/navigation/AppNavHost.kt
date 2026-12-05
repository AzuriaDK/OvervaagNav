package dk.blitzen.overvaagnav.ui.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import dk.blitzen.overvaagnav.ui.map.MapScreen
import dk.blitzen.overvaagnav.ui.settings.SettingsScreen
import kotlinx.serialization.Serializable

@Serializable
object MapRoute

@Serializable
object SettingsRoute

// Onboarding (1.3), indberetning (1.7), rute (1.6) og favoritter (1.6) tilføjes her i de kommende trin.

@Composable
fun AppNavHost() {
    val navController = rememberNavController()
    NavHost(navController = navController, startDestination = MapRoute) {
        composable<MapRoute> {
            MapScreen(onOpenSettings = { navController.navigate(SettingsRoute) })
        }
        composable<SettingsRoute> {
            SettingsScreen(onBack = { navController.popBackStack() })
        }
    }
}
