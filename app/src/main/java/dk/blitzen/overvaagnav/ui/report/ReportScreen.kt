package dk.blitzen.overvaagnav.ui.report

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import dk.blitzen.overvaagnav.R
import dk.blitzen.overvaagnav.data.local.PhotoStore
import dk.blitzen.overvaagnav.domain.model.BoundingBox
import dk.blitzen.overvaagnav.domain.model.Category
import dk.blitzen.overvaagnav.domain.model.PhotoCheck
import dk.blitzen.overvaagnav.domain.model.toCoordinateString
import dk.blitzen.overvaagnav.ui.components.CategoryBadge
import dk.blitzen.overvaagnav.ui.map.SurveillanceMap
import dk.blitzen.overvaagnav.ui.model.labelRes
import dk.blitzen.overvaagnav.ui.theme.SafeGreen
import dk.blitzen.overvaagnav.ui.theme.StatusPending
import kotlin.math.roundToInt

/**
 * Indberetning af nyt udstyr. Placeringen er kortets midte (sigtekornet), så punktet kan sættes
 * præcist, og eksisterende punkter i nærheden ses, så det samme udstyr ikke indberettes to gange.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReportScreen(
    onBack: () -> Unit,
    onSubmitted: () -> Unit,
    viewModel: ReportViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val userLocation by viewModel.userLocation.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        viewModel.onCameraResult(ok)
    }
    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        viewModel.onGalleryResult(uri)
    }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { msg ->
            val base = context.getString(msg.text)
            snackbar.showSnackbar(if (msg.detail.isNullOrBlank()) base else "$base ${msg.detail}")
        }
    }
    LaunchedEffect(userLocation) { userLocation?.let(viewModel::onLocationFix) }
    LaunchedEffect(state.submitted) { if (state.submitted) onSubmitted() }

    val initialBounds = remember { userLocation?.location?.boundsAround(300.0) ?: BoundingBox.DENMARK }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
                TopAppBar(
                    windowInsets = WindowInsets(0, 0, 0, 0),
                    title = { Text(stringResource(R.string.report_title)) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.nav_back))
                        }
                    },
                )

                // Kort med sigtekorn: punktets placering.
                Box(Modifier.fillMaxWidth().height(260.dp)) {
                    SurveillanceMap(
                        points = state.nearbyPoints,
                        userLocation = userLocation,
                        initialBounds = initialBounds,
                        followUser = false,
                        cameraCommands = viewModel.cameraCommands,
                        onViewportIdle = viewModel::onViewportIdle,
                        onPointClick = {},
                        onUserGesture = {},
                        modifier = Modifier.fillMaxSize(),
                    )
                    Icon(
                        Icons.Filled.Add,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.align(Alignment.Center).size(44.dp),
                    )
                    SmallFloatingActionButton(
                        onClick = viewModel::centerOnMe,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp),
                    ) {
                        Icon(Icons.Filled.MyLocation, contentDescription = stringResource(R.string.map_center_me))
                    }
                }

                Column(
                    Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                ) {
                    Spacer(Modifier.height(8.dp))
                    Hint(stringResource(R.string.report_location_hint))
                    state.location?.let {
                        Text(it.toCoordinateString(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }

                    // Kategori
                    SectionTitle(stringResource(R.string.report_category))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Category.entries.forEach { category ->
                            FilterChip(
                                selected = state.category == category,
                                onClick = { viewModel.selectCategory(category) },
                                label = { Text(stringResource(category.labelRes)) },
                                leadingIcon = { CategoryBadge(category, size = 24.dp) },
                                modifier = Modifier.height(48.dp),
                            )
                        }
                    }

                    // Retning
                    SectionTitle(stringResource(R.string.report_direction))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.report_direction_toggle),
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(checked = state.directionEnabled, onCheckedChange = viewModel::setDirectionEnabled)
                    }
                    if (state.directionEnabled) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Filled.Navigation,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(32.dp).rotate(state.direction.toFloat()),
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                stringResource(R.string.point_direction, state.direction),
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.weight(1f),
                            )
                            if (state.compassAvailable) {
                                OutlinedButton(onClick = viewModel::readCompass, enabled = !state.readingCompass) {
                                    if (state.readingCompass) {
                                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                                    } else {
                                        Icon(Icons.Filled.Explore, contentDescription = null)
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(R.string.report_use_compass))
                                }
                            }
                        }
                        Slider(
                            value = state.direction.toFloat(),
                            onValueChange = { viewModel.setDirection(it.roundToInt()) },
                            valueRange = 0f..359f,
                        )
                        Hint(stringResource(R.string.report_compass_hint))
                    }

                    // Kommentar
                    SectionTitle(stringResource(R.string.report_comment))
                    OutlinedTextField(
                        value = state.comment,
                        onValueChange = viewModel::setComment,
                        placeholder = { Text(stringResource(R.string.report_comment_hint)) },
                        supportingText = { Text("${state.comment.length}/${ReportViewModel.MAX_COMMENT}") },
                        minLines = 2,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    // Foto
                    SectionTitle(stringResource(R.string.report_photo))
                    PhotoSection(
                        state = state,
                        onCamera = { cameraLauncher.launch(viewModel.cameraTarget()) },
                        onGallery = { galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        onRemove = viewModel::removePhoto,
                    )

                    Spacer(Modifier.height(16.dp))
                    HorizontalDivider()
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = viewModel::submit,
                        enabled = state.canSubmit,
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                    ) {
                        if (state.submitting) {
                            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        } else {
                            Text(stringResource(R.string.report_submit))
                        }
                    }
                    if (state.category == null) {
                        Hint(stringResource(R.string.report_choose_category))
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(bottom = 80.dp))
        }
    }
}

@Composable
private fun PhotoSection(state: ReportUiState, onCamera: () -> Unit, onGallery: () -> Unit, onRemove: () -> Unit) {
    val photo = state.photo
    if (state.processingPhoto) {
        CircularProgressIndicator(Modifier.padding(8.dp))
        return
    }
    if (photo == null) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = onCamera, modifier = Modifier.weight(1f).height(52.dp)) {
                Icon(Icons.Filled.PhotoCamera, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.report_take_photo))
            }
            OutlinedButton(onClick = onGallery, modifier = Modifier.weight(1f).height(52.dp)) {
                Icon(Icons.Filled.PhotoLibrary, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.report_pick_photo))
            }
        }
        Spacer(Modifier.height(8.dp))
        Hint(stringResource(R.string.report_photo_hint))
        return
    }

    Box {
        AsyncImage(
            model = photo.file,
            contentDescription = stringResource(R.string.point_photo),
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(12.dp)),
        )
        SmallFloatingActionButton(onClick = onRemove, modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)) {
            Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.report_remove_photo))
        }
    }
    Spacer(Modifier.height(8.dp))

    val (icon, color, text) = when (val check = state.photoCheck) {
        is PhotoCheck.Within -> Triple(Icons.Filled.CheckCircle, SafeGreen, stringResource(R.string.report_photo_within, check.distanceMeters.roundToInt()))
        is PhotoCheck.TooFar -> Triple(Icons.Filled.WarningAmber, StatusPending, stringResource(R.string.report_photo_too_far, check.distanceMeters.roundToInt()))
        PhotoCheck.NoLocation -> Triple(Icons.Filled.Info, StatusPending, stringResource(R.string.report_photo_no_gps))
        null -> Triple(Icons.Filled.Info, StatusPending, stringResource(R.string.report_photo_no_gps))
    }
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, color),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = color)
                Spacer(Modifier.width(8.dp))
                Text(text, style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(if (PhotoStore.STRIP_EXIF_ON_DEVICE) R.string.report_exif_stripped_device else R.string.report_exif_stripped_server),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 20.dp, bottom = 8.dp),
    )
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
