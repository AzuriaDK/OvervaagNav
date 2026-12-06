package dk.blitzen.overvaagnav.domain.repository

/** Giver appens anonyme `device_uuid` (UUID v4). Oprettes ved første kald og bliver på enheden. */
interface DeviceIdRepository {
    suspend fun getDeviceId(): String
}
