package dk.blitzen.overvaagnav.domain.model

data class Favorite(
    val id: String,
    val name: String,
    val location: LatLng,
    val avoidPreference: String = AVOID_SURVEILLANCE,
) {
    companion object {
        const val AVOID_SURVEILLANCE = "AVOID_SURVEILLANCE"
    }
}
