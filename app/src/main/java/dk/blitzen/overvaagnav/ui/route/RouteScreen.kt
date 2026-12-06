package dk.blitzen.overvaagnav.ui.route

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dk.blitzen.overvaagnav.R
import dk.blitzen.overvaagnav.domain.model.AppError
import dk.blitzen.overvaagnav.domain.model.BoundingBox
import dk.blitzen.overvaagnav.domain.model.LatLng
import dk.blitzen.overvaagnav.domain.model.SurveillancePoint
import dk.blitzen.overvaagnav.domain.model.toCoordinateString
import dk.blitzen.overvaagnav.ui.map.RouteLine
import dk.blitzen.overvaagnav.ui.map.SurveillanceMap
import dk.blitzen.overvaagnav.ui.theme.ErrorRed
import dk.blitzen.overvaagnav.ui.theme.RouteAvoided
import dk.blitzen.overvaagnav.ui.theme.RouteNormal

@Composable
fun RouteScreen(
    onBack: () -> Unit,
    viewModel: RouteViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val userLocation by viewModel.userLocation.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        viewModel.messages.collect { snackbar.showSnackbar(context.getString(it.text)) }
    }
    LaunchedEffect(userLocation) {
        userLocation?.let(viewModel::onLocationFix)
    }

    BackHandler(enabled = state.stage != RouteStage.PICK) {
        when (state.stage) {
            RouteStage.NAVIGATING -> viewModel.stopNavigation()
            else -> viewModel.backToPick()
        }
    }

    // Startudsnit for kortet: omkring brugeren, ellers Danmark.
    val initialBounds = remember { userLocation?.location?.boundsAround(3_000.0) ?: BoundingBox.DENMARK }
    var mapCenter by remember { mutableStateOf<LatLng?>(null) }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize()) {
            if (state.stage == RouteStage.PICK) {
                DestinationPicker(state, viewModel, onBack)
            } else {
                val plan = state.plan
                val routes = when {
                    state.stage == RouteStage.NAVIGATING -> state.navigation?.let {
                        listOf(RouteLine(it.route.coordinates, routeColor(state.choice), highlighted = true))
                    }.orEmpty()
                    plan != null -> listOf(
                        RouteLine(plan.normalRoute.coordinates, RouteNormal, highlighted = state.choice == RouteChoice.NORMAL),
                        RouteLine(plan.avoidedRoute.coordinates, RouteAvoided, highlighted = state.choice == RouteChoice.AVOIDED),
                    )
                    else -> emptyList()
                }
                val points = plan?.encountered?.map {
                    SurveillancePoint(it.id, it.category, it.status, it.location, null, it.comment, null, false, 0, 0, null)
                }.orEmpty()

                SurveillanceMap(
                    points = points,
                    userLocation = userLocation,
                    initialBounds = initialBounds,
                    followUser = state.stage == RouteStage.NAVIGATING,
                    followZoom = 16.0,
                    cameraCommands = viewModel.cameraCommands,
                    onViewportIdle = { b, _ ->
                        mapCenter = LatLng((b.minLat + b.maxLat) / 2, (b.minLon + b.maxLon) / 2)
                    },
                    onPointClick = {},
                    onUserGesture = {},
                    routes = routes,
                    destination = state.destination?.location?.takeIf { state.stage != RouteStage.MAP_PICK },
                    modifier = Modifier.fillMaxSize(),
                )

                when (state.stage) {
                    RouteStage.MAP_PICK -> MapPickOverlay(
                        onConfirm = { mapCenter?.let { c -> viewModel.confirmMapPick(c, c.toCoordinateString()) } },
                        onCancel = viewModel::backToPick,
                    )
                    RouteStage.PLANNING -> PlanningOverlay(state.destination?.label, onCancel = viewModel::backToPick)
                    RouteStage.RESULT -> ResultOverlay(state, viewModel)
                    RouteStage.NAVIGATING -> state.navigation?.let { NavigationOverlay(it, viewModel) }
                    RouteStage.PICK -> Unit
                }
            }

            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(bottom = 180.dp))
        }
    }
}

private fun routeColor(choice: RouteChoice): Color = if (choice == RouteChoice.AVOIDED) RouteAvoided else RouteNormal

// --- Valg af destination ---

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DestinationPicker(state: RouteUiState, viewModel: RouteViewModel, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        TopAppBar(
            windowInsets = WindowInsets(0, 0, 0, 0),
            title = { Text(stringResource(R.string.route_title)) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.nav_back))
                }
            },
        )
        OutlinedTextField(
            value = state.query,
            onValueChange = viewModel::onQueryChange,
            placeholder = { Text(stringResource(R.string.route_search_hint)) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (state.searching) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                } else if (state.query.isNotEmpty()) {
                    IconButton(onClick = { viewModel.onQueryChange("") }) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.route_cancel))
                    }
                }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        )
        LazyColumn(Modifier.fillMaxSize().padding(top = 8.dp)) {
            state.coordinateSuggestion?.let { coords ->
                item {
                    PickRow(Icons.Filled.Place, stringResource(R.string.route_use_coordinates, coords.toCoordinateString())) {
                        viewModel.selectCoordinates(coords)
                    }
                }
            }
            items(state.suggestions, key = { "s-${it.label}-${it.location}" }) { s ->
                PickRow(Icons.Filled.Place, s.label) { viewModel.selectSuggestion(s) }
            }
            state.searchError?.let { error ->
                item {
                    val text = when (error) {
                        AppError.NotFound -> R.string.route_search_unavailable
                        AppError.Network -> R.string.error_network
                        else -> R.string.error_generic
                    }
                    InfoText(stringResource(text))
                }
            }
            if (!state.searching && state.searchError == null && state.suggestions.isEmpty() &&
                state.coordinateSuggestion == null && state.query.trim().length >= 3
            ) {
                item { InfoText(stringResource(R.string.route_no_results)) }
            }
            item { PickRow(Icons.Filled.Map, stringResource(R.string.route_pick_on_map), onClick = viewModel::startMapPick) }
            if (state.favorites.isNotEmpty()) {
                item {
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    Text(
                        stringResource(R.string.map_favorites),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
                items(state.favorites, key = { "f-${it.id}" }) { fav ->
                    PickRow(Icons.Filled.Star, fav.name) { viewModel.selectFavorite(fav) }
                }
            }
        }
    }
}

@Composable
private fun PickRow(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(16.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun InfoText(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
    )
}

// --- Overlays på kortet ---

@Composable
private fun MapPickOverlay(onConfirm: () -> Unit, onCancel: () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        // Sigtekorn i midten af kortet.
        Icon(
            Icons.Filled.Add,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.align(Alignment.Center).size(48.dp),
        )
        BottomCard {
            Text(stringResource(R.string.route_map_pick_hint), style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f).height(56.dp)) {
                    Text(stringResource(R.string.route_cancel))
                }
                Button(onClick = onConfirm, modifier = Modifier.weight(1f).height(56.dp)) {
                    Text(stringResource(R.string.route_map_pick_confirm))
                }
            }
        }
    }
}

@Composable
private fun PlanningOverlay(destination: String?, onCancel: () -> Unit) {
    BottomCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.route_planning), style = MaterialTheme.typography.titleMedium)
                destination?.let { Text(it, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
            TextButton(onClick = onCancel) { Text(stringResource(R.string.route_cancel)) }
        }
    }
}

@Composable
private fun ResultOverlay(state: RouteUiState, viewModel: RouteViewModel) {
    var showSaveDialog by rememberSaveable { mutableStateOf(false) }
    val plan = state.plan

    BottomCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Flag, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Text(
                state.destination?.label.orEmpty(),
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            val dest = state.destination
            val isFavorite = dest != null && state.favorites.any { it.location.distanceTo(dest.location) < 25 }
            IconButton(onClick = { showSaveDialog = true }, enabled = !isFavorite && !state.savingFavorite) {
                Icon(
                    if (isFavorite) Icons.Filled.Star else Icons.Filled.StarBorder,
                    contentDescription = stringResource(R.string.route_save_favorite),
                )
            }
            IconButton(onClick = viewModel::backToPick) {
                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.route_cancel))
            }
        }
        Spacer(Modifier.height(8.dp))

        if (state.planError != null || plan == null) {
            Text(stringResource(R.string.route_error), style = MaterialTheme.typography.bodyLarge, color = ErrorRed)
            Spacer(Modifier.height(8.dp))
            Button(onClick = viewModel::plan, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                Text(stringResource(R.string.map_retry))
            }
            return@BottomCard
        }

        RouteOption(
            selected = state.choice == RouteChoice.AVOIDED,
            color = RouteAvoided,
            title = stringResource(R.string.route_option_avoided),
            summary = "${formatDistance(plan.avoidedRoute.distanceKm * 1000)} · ${formatDuration(plan.avoidedRoute.timeSeconds)}",
            detail = if (plan.distanceDifferenceKm <= 0.05 && plan.timeDifferenceSeconds <= 30) {
                stringResource(R.string.route_same)
            } else {
                stringResource(
                    R.string.route_extra,
                    formatDistance(plan.distanceDifferenceKm.coerceAtLeast(0.0) * 1000),
                    formatDuration(plan.timeDifferenceSeconds.coerceAtLeast(0.0)),
                )
            },
            onClick = { viewModel.choose(RouteChoice.AVOIDED) },
        )
        Spacer(Modifier.height(8.dp))
        RouteOption(
            selected = state.choice == RouteChoice.NORMAL,
            color = RouteNormal,
            title = stringResource(R.string.route_option_normal),
            summary = "${formatDistance(plan.normalRoute.distanceKm * 1000)} · ${formatDuration(plan.normalRoute.timeSeconds)}",
            detail = stringResource(R.string.route_points_on_route, plan.encounteredCount),
            warn = plan.encounteredCount > 0,
            onClick = { viewModel.choose(RouteChoice.NORMAL) },
        )
        if (state.avoidCategories.isEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.route_no_avoid_categories),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(12.dp))
        Button(onClick = viewModel::startNavigation, modifier = Modifier.fillMaxWidth().height(56.dp)) {
            Icon(Icons.Filled.Navigation, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.route_start))
        }
    }

    if (showSaveDialog) {
        var name by rememberSaveable { mutableStateOf(state.destination?.label.orEmpty().take(40)) }
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text(stringResource(R.string.route_save_favorite)) },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(60) },
                    label = { Text(stringResource(R.string.route_favorite_name)) },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.saveFavorite(name.trim())
                    showSaveDialog = false
                }) { Text(stringResource(R.string.route_save)) }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) { Text(stringResource(R.string.route_cancel)) }
            },
        )
    }
}

@Composable
private fun RouteOption(
    selected: Boolean,
    color: Color,
    title: String,
    summary: String,
    detail: String,
    onClick: () -> Unit,
    warn: Boolean = false,
) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = if (selected) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(if (selected) 3.dp else 1.dp, if (selected) color else MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(width = 6.dp, height = 40.dp).padding(0.dp)) {
                Surface(color = color, shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxSize()) {}
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(detail, style = MaterialTheme.typography.bodyMedium, color = if (warn) ErrorRed else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(8.dp))
            Text(summary, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun NavigationOverlay(nav: NavigationState, viewModel: RouteViewModel) {
    Box(Modifier.fillMaxSize().safeDrawingPadding()) {
        // Øverst: næste instruktion, stort.
        Surface(
            modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(12.dp),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.primaryContainer,
            shadowElevation = 6.dp,
        ) {
            Column(Modifier.padding(16.dp)) {
                if (nav.arrived) {
                    Text(stringResource(R.string.nav_arrived), style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                } else {
                    Text(
                        formatDistance(nav.distanceToNextMeters),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Text(
                        nav.nextInstruction ?: nav.currentInstruction,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
            if (nav.offRoute && !nav.arrived) {
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(2.dp, ErrorRed),
                ) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = ErrorRed)
                        Spacer(Modifier.width(12.dp))
                        Text(stringResource(R.string.nav_off_route), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        Button(onClick = viewModel::recalculate) { Text(stringResource(R.string.nav_recalculate)) }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            Surface(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shadowElevation = 6.dp,
            ) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.nav_remaining, formatDistance(nav.remainingMeters), formatDuration(nav.remainingSeconds)),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedButton(
                        onClick = viewModel::stopNavigation,
                        border = BorderStroke(1.dp, ErrorRed),
                        modifier = Modifier.height(52.dp),
                    ) { Text(stringResource(R.string.nav_end), color = ErrorRed) }
                }
            }
        }
    }
}

@Composable
private fun BottomCard(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().safeDrawingPadding()) {
        Surface(
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(12.dp),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainer,
            shadowElevation = 8.dp,
        ) {
            Column(Modifier.padding(16.dp), content = content)
        }
    }
}
