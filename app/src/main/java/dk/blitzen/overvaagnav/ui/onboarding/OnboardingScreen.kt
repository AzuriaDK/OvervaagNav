package dk.blitzen.overvaagnav.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dk.blitzen.overvaagnav.R
import dk.blitzen.overvaagnav.domain.model.AppLanguage
import dk.blitzen.overvaagnav.domain.model.Category
import dk.blitzen.overvaagnav.domain.model.MapRegion
import dk.blitzen.overvaagnav.ui.components.CategoryRuleRow
import dk.blitzen.overvaagnav.ui.components.RadioRow
import dk.blitzen.overvaagnav.ui.model.labelRes
import dk.blitzen.overvaagnav.ui.permissions.LocationPermissionCard

@Composable
fun OnboardingScreen(
    onFinished: () -> Unit,
    viewModel: OnboardingViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(state.finished) {
        if (state.finished) onFinished()
    }
    BackHandler(enabled = !state.isFirst) { viewModel.back() }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Column(Modifier.padding(horizontal = 24.dp, vertical = 16.dp)) {
                Text(
                    stringResource(R.string.onboarding_step, state.pageNumber, state.pageCount),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { state.pageNumber / state.pageCount.toFloat() },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            AnimatedContent(
                targetState = state.page,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                modifier = Modifier.weight(1f),
                label = "onboarding-page",
            ) { page ->
                when (page) {
                    OnboardingPage.LANGUAGE -> LanguagePage(state.language, viewModel::selectLanguage)
                    OnboardingPage.REGION -> RegionPage(state.region, viewModel::selectRegion)
                    OnboardingPage.RULES -> RulesPage(state, viewModel)
                    OnboardingPage.LOCATION -> LocationPage()
                }
            }

            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!state.isFirst) {
                    TextButton(onClick = viewModel::back) { Text(stringResource(R.string.nav_back)) }
                } else {
                    Spacer(Modifier.size(1.dp))
                }
                Button(
                    onClick = { if (state.isLast) viewModel.finish() else viewModel.next() },
                    enabled = !state.saving,
                    modifier = Modifier.height(56.dp),
                ) {
                    Text(stringResource(if (state.isLast) R.string.onboarding_finish else R.string.onboarding_next))
                }
            }
        }
    }
}

@Composable
private fun PageHeader(title: String, body: String) {
    Column(Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
        Text(title, style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text(body, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun LanguagePage(selected: AppLanguage?, onSelect: (AppLanguage?) -> Unit) {
    LazyColumn(Modifier.fillMaxSize().selectableGroup()) {
        item {
            Column(Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
                Icon(
                    Icons.Filled.Shield,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(56.dp),
                )
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.onboarding_welcome_title), style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.onboarding_welcome_body),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(24.dp))
                Text(
                    stringResource(R.string.onboarding_choose_language),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        item {
            RadioRow(
                label = stringResource(R.string.settings_language_system),
                selected = selected == null,
                onClick = { onSelect(null) },
            )
        }
        items(AppLanguage.entries, key = { it.tag }) { language ->
            RadioRow(label = language.nativeName, selected = selected == language, onClick = { onSelect(language) })
        }
    }
}

@Composable
private fun RegionPage(selected: MapRegion, onSelect: (MapRegion) -> Unit) {
    LazyColumn(Modifier.fillMaxSize().selectableGroup()) {
        item { PageHeader(stringResource(R.string.onboarding_region_title), stringResource(R.string.onboarding_region_body)) }
        items(MapRegion.entries) { region ->
            RadioRow(label = stringResource(region.labelRes), selected = selected == region, onClick = { onSelect(region) })
        }
        item {
            Text(
                stringResource(R.string.onboarding_region_note),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
            )
        }
    }
}

@Composable
private fun RulesPage(state: OnboardingUiState, viewModel: OnboardingViewModel) {
    LazyColumn(Modifier.fillMaxSize()) {
        item { PageHeader(stringResource(R.string.onboarding_rules_title), stringResource(R.string.onboarding_rules_body)) }
        items(Category.entries, key = { it.apiValue }) { category ->
            CategoryRuleRow(
                category = category,
                rule = state.rules[category] ?: dk.blitzen.overvaagnav.domain.model.Rule.DEFAULT,
                onRuleChange = { viewModel.setRule(category, it) },
            )
        }
    }
}

@Composable
private fun LocationPage() {
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Column(Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
                Icon(
                    Icons.Filled.MyLocation,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(56.dp),
                )
            }
        }
        item {
            PageHeader(
                stringResource(R.string.onboarding_location_title),
                stringResource(R.string.onboarding_location_body),
            )
        }
        item { LocationPermissionCard(Modifier.padding(horizontal = 24.dp, vertical = 16.dp)) }
    }
}
