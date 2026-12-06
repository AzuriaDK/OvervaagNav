package dk.blitzen.overvaagnav.data.local

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class DeviceIdValidationTest {

    @Test
    fun `random UUIDs are valid v4`() {
        repeat(100) { assertTrue(DeviceIdStore.isValidUuidV4(UUID.randomUUID().toString())) }
    }

    @Test
    fun `rejects garbage and non-v4 UUIDs`() {
        assertFalse(DeviceIdStore.isValidUuidV4(""))
        assertFalse(DeviceIdStore.isValidUuidV4("not-a-uuid"))
        // Version 1-UUID (tidsbaseret, indeholder MAC-adresse) må ikke accepteres.
        assertFalse(DeviceIdStore.isValidUuidV4("6ba7b810-9dad-11d1-80b4-00c04fd430c8"))
    }
}
