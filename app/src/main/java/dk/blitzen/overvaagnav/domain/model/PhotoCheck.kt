package dk.blitzen.overvaagnav.domain.model

/** Resultat af tjekket af fotoets EXIF-position mod det indberettede punkt. */
sealed interface PhotoCheck {
    /** Taget inden for [PHOTO_MAX_DISTANCE_M] af punktet: kan bruges til hurtig verificering. */
    data class Within(val distanceMeters: Double) : PhotoCheck

    /** Taget længere væk end grænsen. Kan stadig sendes, men verificerer ikke punktet. */
    data class TooFar(val distanceMeters: Double) : PhotoCheck

    /** Fotoet har ingen GPS-data (fx fra Androids billedvælger, der fjerner dem). */
    data object NoLocation : PhotoCheck

    companion object {
        const val PHOTO_MAX_DISTANCE_M = 50.0

        fun of(photoLocation: LatLng?, point: LatLng): PhotoCheck {
            val photo = photoLocation ?: return NoLocation
            val d = photo.distanceTo(point)
            return if (d <= PHOTO_MAX_DISTANCE_M) Within(d) else TooFar(d)
        }
    }
}
