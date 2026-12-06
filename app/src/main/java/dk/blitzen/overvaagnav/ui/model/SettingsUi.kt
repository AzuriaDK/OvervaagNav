package dk.blitzen.overvaagnav.ui.model

import androidx.annotation.StringRes
import dk.blitzen.overvaagnav.R
import dk.blitzen.overvaagnav.domain.model.AlertMode
import dk.blitzen.overvaagnav.domain.model.MapRegion
import dk.blitzen.overvaagnav.domain.model.Rule

@get:StringRes
val MapRegion.labelRes: Int
    get() = when (this) {
        MapRegion.DENMARK -> R.string.region_denmark
        MapRegion.NORDIC -> R.string.region_nordic
        MapRegion.EUROPE -> R.string.region_europe
    }

@get:StringRes
val Rule.descriptionRes: Int
    get() = when (this) {
        Rule.SHOW_ONLY -> R.string.rule_show_only_desc
        Rule.ALERT -> R.string.rule_alert_desc
        Rule.AVOID -> R.string.rule_avoid_desc
    }

@get:StringRes
val AlertMode.labelRes: Int
    get() = when (this) {
        AlertMode.FOREGROUND_ONLY -> R.string.alert_mode_foreground
        AlertMode.BACKGROUND -> R.string.alert_mode_background
    }

@get:StringRes
val AlertMode.descriptionRes: Int
    get() = when (this) {
        AlertMode.FOREGROUND_ONLY -> R.string.alert_mode_foreground_desc
        AlertMode.BACKGROUND -> R.string.alert_mode_background_desc
    }
