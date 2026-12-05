package dk.blitzen.overvaagnav.ui.model

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import dk.blitzen.overvaagnav.R
import dk.blitzen.overvaagnav.domain.model.Category
import dk.blitzen.overvaagnav.domain.model.PointStatus
import dk.blitzen.overvaagnav.domain.model.Rule
import dk.blitzen.overvaagnav.ui.theme.CategoryAcoustic
import dk.blitzen.overvaagnav.ui.theme.CategoryAnpr
import dk.blitzen.overvaagnav.ui.theme.CategoryBiometric
import dk.blitzen.overvaagnav.ui.theme.CategoryCctv
import dk.blitzen.overvaagnav.ui.theme.CategoryWifiBt
import dk.blitzen.overvaagnav.ui.theme.StatusDisputed
import dk.blitzen.overvaagnav.ui.theme.StatusPending
import dk.blitzen.overvaagnav.ui.theme.StatusVerified

// Visuel repræsentation af domænemodellerne. Holdes i ui-laget, så domain/ ikke kender til Compose.

val Category.color: Color
    get() = when (this) {
        Category.ANPR -> CategoryAnpr
        Category.CCTV -> CategoryCctv
        Category.WIFI_BT -> CategoryWifiBt
        Category.BIOMETRIC -> CategoryBiometric
        Category.ACOUSTIC -> CategoryAcoustic
    }

val Category.icon: ImageVector
    get() = when (this) {
        Category.ANPR -> Icons.Filled.DirectionsCar
        Category.CCTV -> Icons.Filled.Videocam
        Category.WIFI_BT -> Icons.Filled.Wifi
        Category.BIOMETRIC -> Icons.Filled.Face
        Category.ACOUSTIC -> Icons.Filled.GraphicEq
    }

@get:StringRes
val Category.labelRes: Int
    get() = when (this) {
        Category.ANPR -> R.string.category_anpr
        Category.CCTV -> R.string.category_cctv
        Category.WIFI_BT -> R.string.category_wifi_bt
        Category.BIOMETRIC -> R.string.category_biometric
        Category.ACOUSTIC -> R.string.category_acoustic
    }

@get:StringRes
val Rule.labelRes: Int
    get() = when (this) {
        Rule.SHOW_ONLY -> R.string.rule_show_only
        Rule.ALERT -> R.string.rule_alert
        Rule.AVOID -> R.string.rule_avoid
    }

val PointStatus.color: Color
    get() = when (this) {
        PointStatus.PENDING -> StatusPending
        PointStatus.VERIFIED -> StatusVerified
        PointStatus.DISPUTED -> StatusDisputed
    }

@get:StringRes
val PointStatus.labelRes: Int
    get() = when (this) {
        PointStatus.PENDING -> R.string.status_pending
        PointStatus.VERIFIED -> R.string.status_verified
        PointStatus.DISPUTED -> R.string.status_disputed
    }
