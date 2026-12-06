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
import dk.blitzen.overvaagnav.ui.favorites.FavoritesScreen
import dk.blitzen.overvaagnav.ui.map.MapScreen
import dk.blitzen.overvaagnav.ui.route.RouteScreen
import dk.blitzen.overvaagnav.ui.onboarding.OnboardingScreen
import dk.blitzen.overvaagnav.ui.settings.SettingsScreen
import kotlinx.serialization.Serializable

@Serializable
object OnboardingRoute

@Serializable
object MapRoute

@Serializable
object SettingsRoute

/** Ruteplanlægning. Med koordinater (fra en favorit) planlægges der straks. */
@Serializable
data class PlanRouteRoute(val lat: Double? = null, val lon: Double? = null, val name: String? = null)

@Serializable
object FavoritesRoute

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
            MapScreen(
                onOpenSettings = { navController.navigate(SettingsRoute) },
                onOpenRoute = { navController.navigate(PlanRouteRoute()) },
                onOpenFavorites = { navController.navigate(FavoritesRoute) },
            )
        }
        composable<PlanRouteRoute> {
            RouteScreen(onBack = { navController.popBackStack() })
        }
        composable<FavoritesRoute> {
            FavoritesScreen(
                onBack = { navController.popBackStack() },
                onNavigateTo = { fav ->
                    navController.navigate(PlanRouteRoute(fav.location.latitude, fav.location.longitude, fav.name)) {
                        popUpTo(MapRoute)
                    }
                },
            )
        }
        composable<SettingsRoute> {
            SettingsScreen(
                onBack = { navController.popBackStack() },
                onRerunOnboarding = { navController.navigate(OnboardingRoute) },
            )
        }
    }
}
