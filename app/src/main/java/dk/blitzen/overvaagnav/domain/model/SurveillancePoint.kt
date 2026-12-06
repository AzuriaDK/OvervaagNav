package dk.blitzen.overvaagnav.domain.model

import java.io.File

data class SurveillancePoint(
    val id: String,
    val category: Category,
    val status: PointStatus,
    val location: LatLng,
    /** Kompasretning 0–359°, som udstyret peger. */
    val direction: Int?,
    val comment: String?,
    /** Absolut URL eller null. Backendens tomme streng oversættes til null. */
    val photoUrl: String?,
    val isOwn: Boolean,
    val verifiedCount: Int,
    val disputedCount: Int,
    /** ISO 8601 fra serveren, fx `2026-11-30T19:18:30.808563+00:00`. */
    val createdAt: String?,
)

enum class StatusFilter { ALL, VERIFIED, PENDING, DISPUTED }

enum class VoteType { VERIFY, DISPUTE }

/** En ny indberetning. Fotoet er en lokal fil, som allerede er EXIF-tjekket og -strippet (trin 1.7). */
data class NewPointReport(
    val category: Category,
    val location: LatLng,
    val direction: Int? = null,
    val comment: String? = null,
    val photo: PhotoUpload? = null,
) {
    init {
        require(direction == null || direction in 0..359) { "direction must be 0–359" }
    }
}

data class PhotoUpload(val file: File, val mimeType: String = "image/jpeg")
