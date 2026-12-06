package dk.blitzen.overvaagnav.data.local

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import dk.blitzen.overvaagnav.domain.repository.DeviceIdRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Gemmer `device_uuid` krypteret i DataStore. Kan værdien ikke dekrypteres (fx hvis Keystore-nøglen
 * er væk efter en gendannelse), oprettes et nyt ID. Det svarer til en ny, anonym enhed.
 */
@Singleton
class DeviceIdStore @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    private val cipher: KeystoreCipher,
) : DeviceIdRepository {

    private val mutex = Mutex()

    @Volatile
    private var cached: String? = null

    override suspend fun getDeviceId(): String {
        cached?.let { return it }
        return mutex.withLock {
            cached ?: withContext(Dispatchers.IO) { loadOrCreate() }.also { cached = it }
        }
    }

    private suspend fun loadOrCreate(): String {
        val stored = dataStore.data.first()[KEY_DEVICE_ID]
        if (stored != null) {
            val decrypted = runCatching { cipher.decrypt(stored) }.getOrNull()
            if (decrypted != null && isValidUuidV4(decrypted)) return decrypted
        }
        val newId = UUID.randomUUID().toString()
        dataStore.edit { it[KEY_DEVICE_ID] = cipher.encrypt(newId) }
        return newId
    }

    companion object {
        private val KEY_DEVICE_ID = stringPreferencesKey("device_id_encrypted")

        private val UUID_V4_REGEX =
            Regex("^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$")

        fun isValidUuidV4(value: String): Boolean = UUID_V4_REGEX.matches(value)
    }
}
