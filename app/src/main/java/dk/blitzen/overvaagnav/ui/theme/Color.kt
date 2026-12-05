package dk.blitzen.overvaagnav.ui.theme

import androidx.compose.ui.graphics.Color

// Basispalet (mørk først, høj kontrast til brug i bilholder).
val Background = Color(0xFF0E1116)
val Surface = Color(0xFF161B22)
val SurfaceVariant = Color(0xFF1F2630)
val SurfaceBright = Color(0xFF2A3340)
val OnSurface = Color(0xFFE6EDF3)
val OnSurfaceVariant = Color(0xFF9AA7B4)
val Outline = Color(0xFF3A4554)

val SafeGreen = Color(0xFF3DDC97)
val OnSafeGreen = Color(0xFF00281A)
val SafeGreenContainer = Color(0xFF0F3D2C)
val InfoBlue = Color(0xFF4DABF7)
val ErrorRed = Color(0xFFFF6B6B)

// Kategorifarver. Valgt så de kan skelnes fra hinanden på mørk baggrund.
val CategoryAnpr = Color(0xFFFF5C5C)
val CategoryCctv = Color(0xFFFFA94D)
val CategoryWifiBt = Color(0xFF4DABF7)
val CategoryBiometric = Color(0xFFB197FC)
val CategoryAcoustic = Color(0xFFFFD43B)

// Statusfarver for punkter.
val StatusPending = Color(0xFFADB5BD)
val StatusVerified = SafeGreen
val StatusDisputed = Color(0xFF868E96)

// Ruter (bruges i trin 1.6).
val RouteNormal = Color(0xFFFF6B6B)
val RouteAvoided = SafeGreen
