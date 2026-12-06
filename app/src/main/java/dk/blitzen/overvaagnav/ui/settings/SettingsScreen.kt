package dk.blitzen.overvaagnav.ui.settings

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dk.blitzen.overvaagnav.R
import dk.blitzen.overvaagnav.domain.model.AlertMode
import dk.blitzen.overvaagnav.domain.model.AppLanguage
import dk.blitzen.overvaagnav.domain.model.Category
import dk.blitzen.overvaagnav.domain.model.MapRegion
import dk.blitzen.overvaagnav.domain.model.UserSettings
import dk.blitzen.overvaagnav.ui.components.CategoryRuleRow
import dk.blitzen.overvaagnav.ui.components.RadioRow
import dk.blitzen.overvaagnav.ui.components.SectionHeader
import dk.blitzen.overvaagnav.ui.components.SwitchRow
import dk.blitzen.overvaagnav.ui.model.descriptionRes
import dk.blitzen.overvaagnav.ui.model.labelRes
import dk.blitzen.overvaagnav.ui.permissions.LocationPermissionCard
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onRerunOnboarding: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val settings = state.settings
    val context = LocalContext.current
    var notificationsEnabled by remember { mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled()) }
    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        notificationsEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
    }
    LifecycleResumeEffect(Unit) {
        notificationsEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
        onPauseOrDispose { }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.nav_back))
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(Modifier.padding(padding)) {
            // Sprog
            item { SectionHeader(stringResource(R.string.settings_language)) }
            item {
                RadioRow(
                    label = stringResource(R.string.settings_language_system),
                    selected = state.selectedLanguage == null,
                    onClick = { viewModel.selectLanguage(null) },
                )
            }
            items(AppLanguage.entries, key = { "lang-${it.tag}" }) { language ->
                RadioRow(
                    label = language.nativeName,
                    selected = state.selectedLanguage == language,
                    onClick = { viewModel.selectLanguage(language) },
                )
            }

            // Regler
            item { Divider() }
            item { SectionHeader(stringResource(R.string.settings_categories)) }
            items(Category.entries, key = { "rule-${it.apiValue}" }) { category ->
                CategoryRuleRow(
                    category = category,
                    rule = settings.ruleFor(category),
                    onRuleChange = { viewModel.setRule(category, it) },
                )
            }

            // Advarsler
            item { Divider() }
            item { SectionHeader(stringResource(R.string.settings_alerts)) }
            item(key = "distance-${state.loaded}") {
                AlertDistanceSlider(settings.alertDistanceMeters, viewModel::setAlertDistance)
            }
            item {
                SwitchRow(
                    label = stringResource(R.string.settings_sound),
                    description = stringResource(R.string.settings_sound_desc),
                    checked = settings.soundEnabled,
                    onCheckedChange = viewModel::setSoundEnabled,
                )
            }
            item {
                Text(
                    stringResource(R.string.settings_alert_mode),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
                )
            }
            items(AlertMode.entries, key = { "mode-${it.name}" }) { mode ->
                RadioRow(
                    label = stringResource(mode.labelRes),
                    description = stringResource(mode.descriptionRes),
                    selected = settings.alertMode == mode,
                    onClick = {
                        // Baggrundsadvarsler vises som notifikationer: spørg om lov på Android 13+.
                        if (mode == AlertMode.BACKGROUND && needsNotificationPermission(context)) {
                            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        viewModel.setAlertMode(mode)
                    },
                )
            }
            if (settings.alertMode == AlertMode.BACKGROUND && !notificationsEnabled) {
                item {
                    Text(
                        stringResource(R.string.notifications_denied),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
            }

            // Kortområde
            item { Divider() }
            item { SectionHeader(stringResource(R.string.settings_map_region)) }
            items(MapRegion.entries, key = { "region-${it.name}" }) { region ->
                RadioRow(
                    label = stringResource(region.labelRes),
                    selected = settings.mapRegion == region,
                    onClick = { viewModel.setMapRegion(region) },
                )
            }

            // Position
            item { Divider() }
            item { SectionHeader(stringResource(R.string.settings_location)) }
            item { LocationPermissionCard(Modifier.padding(horizontal = 16.dp)) }

            // Privatliv
            item { Divider() }
            item { SectionHeader(stringResource(R.string.settings_about)) }
            item {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    Text(stringResource(R.string.privacy_note), style = MaterialTheme.typography.bodyLarge)
                    state.deviceIdPreview?.let {
                        Text(
                            "${stringResource(R.string.device_id_label)}: $it",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
            item {
                OutlinedButton(
                    onClick = onRerunOnboarding,
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                ) {
                    Text(stringResource(R.string.settings_rerun_onboarding))
                }
            }
        }
    }
}

private fun needsNotificationPermission(context: Context): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

@Composable
private fun Divider() = HorizontalDivider(Modifier.padding(top = 12.dp))

/** Slideren holder sin egen værdi under træk og gemmer først, når brugeren slipper. */
@Composable
private fun AlertDistanceSlider(savedMeters: Int, onSave: (Int) -> Unit) {
    val range = UserSettings.ALERT_DISTANCE_RANGE_M
    val step = UserSettings.ALERT_DISTANCE_STEP_M
    var value by remember(savedMeters) { mutableFloatStateOf(savedMeters.toFloat()) }

    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(
            stringResource(R.string.settings_alert_distance, value.roundToInt()),
            style = MaterialTheme.typography.bodyLarge,
        )
        Slider(
            value = value,
            onValueChange = { value = it },
            onValueChangeFinished = { onSave(value.roundToInt()) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = (range.last - range.first) / step - 1,
        )
    }
}
