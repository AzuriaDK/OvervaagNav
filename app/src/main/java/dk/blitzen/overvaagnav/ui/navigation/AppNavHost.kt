package dk.blitzen.overvaagnav.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import dk.blitzen.overvaagnav.ui.map.MapScreen
import dk.blitzen.overvaagnav.ui.onboarding.OnboardingScreen
import dk.blitzen.overvaagnav.ui.settings.SettingsScreen
import kotlinx.serialization.Serializable

@Serializable
object OnboardingRoute

@Serializable
object MapRoute

@Serializable
object SettingsRoute

// Indberetning (1.7), rute og favoritter (1.6) tilføjes her i de kommende trin.

@Composable
fun AppNavHost(rootViewModel: RootViewModel = hiltViewModel()) {
    val startInOnboarding by rootViewModel.startInOnboarding.collectAsStateWithLifecycle()

    // Indtil indstillingerne er læst (få millisekunder): tom mørk baggrund i stedet for et forkert skærmbillede.
    val start = startInOnboarding
    if (start == null) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
        return
    }

    val navController = rememberNavController()
    NavHost(navController = navController, startDestination = if (start) OnboardingRoute else MapRoute) {
        composable<OnboardingRoute> {
            OnboardingScreen(
                onFinished = {
                    navController.navigate(MapRoute) {
                        popUpTo(navController.graph.id) { inclusive = true }
                    }
                },
            )
        }
        composable<MapRoute> {
            MapScreen(onOpenSettings = { navController.navigate(SettingsRoute) })
        }
        composable<SettingsRoute> {
            SettingsScreen(
                onBack = { navController.popBackStack() },
                onRerunOnboarding = { navController.navigate(OnboardingRoute) },
            )
        }
    }
}
