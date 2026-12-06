package dk.blitzen.overvaagnav.ui.map

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.LocationSearching
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dk.blitzen.overvaagnav.R
import dk.blitzen.overvaagnav.domain.model.AlertMode
import dk.blitzen.overvaagnav.service.ProximityService

@Composable
fun MapScreen(
    onOpenSettings: () -> Unit,
    onOpenRoute: () -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenReport: () -> Unit,
    pointReported: Boolean,
    onPointReportedHandled: () -> Unit,
    viewModel: MapViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val userLocation by viewModel.userLocation.collectAsStateWithLifecycle()
    val proximity by viewModel.proximity.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current

    LaunchedEffect(pointReported) {
        if (pointReported) {
            viewModel.onPointReported()
            onPointReportedHandled()
        }
    }

    LaunchedEffect(userLocation) {
        userLocation?.let(viewModel::onLocationFix)
    }

    LifecycleResumeEffect(Unit) {
        viewModel.refreshPermission()
        onPauseOrDispose { }
    }

    // Nærhedsadvarsler kører, mens kortet er synligt.
    LifecycleStartEffect(Unit) {
        viewModel.startMonitoring()
        onStopOrDispose { viewModel.stopMonitoring() }
    }

    // Baggrundstjenesten startes kun herfra, dvs. mens appen er synlig (krav for location-services).
    LaunchedEffect(state.alertMode, state.hasLocationPermission) {
        if (state.alertMode == AlertMode.BACKGROUND && state.hasLocationPermission) {
            ProximityService.start(context)
        } else {
            ProximityService.stop(context)
        }
    }

    val openSettingsLabel = stringResource(R.string.location_open_settings)
    val messages = viewModel.messages
    LaunchedEffect(messages) {
        messages.collect { msg ->
            val result = snackbar.showSnackbar(
                message = context.getString(msg.text),
                actionLabel = if (msg.openSettings) openSettingsLabel else null,
            )
            if (result == SnackbarResult.ActionPerformed && msg.openSettings) {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
    }

    // Ingen Scaffold: kortet skal fylde hele skærmen bag system- og navigationsbjælker.
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize()) {
            // Kortet tegnes først, når startområdet er kendt, så det ikke springer fra Danmark til fx Europa.
            state.initialRegion?.let { region ->
                SurveillanceMap(
                    points = state.points,
                    userLocation = userLocation,
                    initialBounds = region.bounds,
                    followUser = state.followUser,
                    cameraCommands = viewModel.cameraCommands,
                    onViewportIdle = viewModel::onViewportIdle,
                    onPointClick = viewModel::selectPoint,
                    onUserGesture = viewModel::onUserGesture,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            Column(
                Modifier.align(Alignment.TopCenter).safeDrawingPadding().padding(top = 12.dp, start = 16.dp, end = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AnimatedVisibility(visible = proximity.current != null, enter = fadeIn(), exit = fadeOut()) {
                    proximity.current?.let { alert ->
                        ProximityBanner(alert = alert, onClick = { viewModel.openAlert(alert.point) })
                    }
                }
                StatusBanner(state = state, onRetry = viewModel::retry)
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .safeDrawingPadding()
                    .padding(end = 16.dp, bottom = 24.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MapButton(Icons.Filled.Settings, R.string.nav_settings, onOpenSettings)
                MapButton(Icons.Filled.Star, R.string.map_favorites, onOpenFavorites)
                MapButton(Icons.Filled.Directions, R.string.map_route, onOpenRoute)
                MapButton(
                    icon = if (state.followUser) Icons.Filled.MyLocation else Icons.Outlined.LocationSearching,
                    label = R.string.map_center_me,
                    onClick = viewModel::centerOnMe,
                    highlighted = state.followUser,
                )
                ExtendedFloatingActionButton(
                    onClick = onOpenReport,
                    icon = { Icon(Icons.Filled.AddLocationAlt, contentDescription = null) },
                    text = { Text(stringResource(R.string.map_report)) },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                )
            }

            SnackbarHost(
                snackbar,
                modifier = Modifier.align(Alignment.BottomStart).safeDrawingPadding().padding(start = 8.dp, end = 88.dp, bottom = 16.dp),
            )
        }
    }

    state.selectedPoint?.let { point ->
        PointDetailsSheet(
            point = point,
            actionInProgress = state.actionInProgress,
            onVote = viewModel::vote,
            onDelete = viewModel::deleteOwn,
            onDismiss = viewModel::dismissPoint,
        )
    }
}

@Composable
private fun MapButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: Int,
    onClick: () -> Unit,
    highlighted: Boolean = false,
) {
    SmallFloatingActionButton(
        onClick = onClick,
        containerColor = if (highlighted) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        elevation = FloatingActionButtonDefaults.elevation(),
        modifier = Modifier.size(52.dp),
    ) {
        Icon(icon, contentDescription = stringResource(label))
    }
}

@Composable
private fun StatusBanner(state: MapUiState, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val content: (@Composable () -> Unit)? = when {
        state.loadError != null -> {
            {
                Text(stringResource(R.string.map_points_error), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.width(4.dp))
                TextButton(onClick = onRetry) { Text(stringResource(R.string.map_retry)) }
            }
        }
        state.zoomTooLow -> {
            { Text(stringResource(R.string.map_zoom_in), style = MaterialTheme.typography.bodyMedium) }
        }
        state.loading -> {
            {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.map_loading_points), style = MaterialTheme.typography.bodyMedium)
            }
        }
        else -> null
    }
    if (content != null) {
        Surface(
            modifier = modifier,
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.95f),
            tonalElevation = 3.dp,
        ) {
            Row(
                Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) { content() }
        }
    }
}
