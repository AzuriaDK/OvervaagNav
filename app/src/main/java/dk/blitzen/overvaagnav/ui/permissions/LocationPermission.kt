package dk.blitzen.overvaagnav.ui.permissions

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.LocationOff
import androidx.compose.material.icons.filled.LocationSearching
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import dk.blitzen.overvaagnav.R
import dk.blitzen.overvaagnav.ui.theme.ErrorRed
import dk.blitzen.overvaagnav.ui.theme.SafeGreen
import dk.blitzen.overvaagnav.ui.theme.StatusPending

enum class LocationAccess { PRECISE, APPROXIMATE, DENIED }

fun Context.locationAccess(): LocationAccess = when {
    hasPermission(Manifest.permission.ACCESS_FINE_LOCATION) -> LocationAccess.PRECISE
    hasPermission(Manifest.permission.ACCESS_COARSE_LOCATION) -> LocationAccess.APPROXIMATE
    else -> LocationAccess.DENIED
}

private fun Context.hasPermission(permission: String) =
    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun Context.openAppSettings() {
    startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}

/**
 * Viser status for positionstilladelse og en knap til at anmode om den. Status genlæses, når skærmen
 * vises igen (fx efter brugeren har været i systemindstillingerne). Er tilladelsen afvist permanent,
 * åbner knappen appens systemside i stedet.
 */
@Composable
fun LocationPermissionCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var access by remember { mutableStateOf(context.locationAccess()) }
    var requestedOnce by rememberSaveable { mutableStateOf(false) }

    LifecycleResumeEffect(Unit) {
        access = context.locationAccess()
        onPauseOrDispose { }
    }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        requestedOnce = true
        access = context.locationAccess()
    }

    // Efter en afvisning uden "spørg igen"-mulighed viser Android ikke dialogen mere.
    val permanentlyDenied = access != LocationAccess.PRECISE && requestedOnce &&
        context.findActivity()?.let {
            !ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.ACCESS_FINE_LOCATION)
        } == true

    val (icon, tint, statusText) = when (access) {
        LocationAccess.PRECISE -> Triple(Icons.Filled.CheckCircle, SafeGreen, R.string.location_status_precise)
        LocationAccess.APPROXIMATE -> Triple(Icons.Filled.LocationSearching, StatusPending, R.string.location_status_approximate)
        LocationAccess.DENIED -> Triple(Icons.Filled.LocationOff, ErrorRed, R.string.location_status_denied)
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(Modifier.padding(16.dp)) {
            StatusLine(icon, tint, stringResource(statusText))
            if (access != LocationAccess.PRECISE) {
                Spacer(Modifier.height(12.dp))
                if (permanentlyDenied) {
                    OutlinedButton(onClick = { context.openAppSettings() }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.location_open_settings))
                    }
                } else {
                    Button(
                        onClick = {
                            // Android 12+ kræver, at grov og præcis position anmodes sammen.
                            launcher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION,
                                ),
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.location_grant))
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusLine(icon: ImageVector, tint: androidx.compose.ui.graphics.Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = tint)
        Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}
