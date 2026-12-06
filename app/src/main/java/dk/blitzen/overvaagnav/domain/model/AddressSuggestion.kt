package dk.blitzen.overvaagnav.domain.model

/** Et forslag fra adressesøgningen, fx "Vesterbrogade 1, 1620 København V". */
data class AddressSuggestion(
    val label: String,
    val street: String?,
    val houseNumber: String?,
    val postcode: String?,
    val city: String?,
    val location: LatLng,
)
