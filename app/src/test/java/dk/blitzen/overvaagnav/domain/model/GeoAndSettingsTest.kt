package dk.blitzen.overvaagnav.domain.model

import dk.blitzen.overvaagnav.data.remote.extractFastApiDetail
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeoAndSettingsTest {

    @Test
    fun `haversine distance Copenhagen to Aarhus is about 157 km`() {
        val cph = LatLng(55.6761, 12.5683)
        val aarhus = LatLng(56.1629, 10.2039)
        assertEquals(157_000.0, cph.distanceTo(aarhus), 2_000.0)
    }

    @Test
    fun `haversine is precise at short range for the 50 m EXIF check`() {
        val a = LatLng(55.6761, 12.5683)
        val b = LatLng(55.6761 + 0.00045, 12.5683) // ca. 50 m nordpå
        assertEquals(50.0, a.distanceTo(b), 1.0)
    }

    @Test
    fun `denmark bounding box contains Bornholm and Skagen`() {
        assertTrue(LatLng(55.10, 14.90) in BoundingBox.DENMARK)
        assertTrue(LatLng(57.72, 10.58) in BoundingBox.DENMARK)
        assertFalse(LatLng(59.33, 18.07) in BoundingBox.DENMARK) // Stockholm
    }

    @Test
    fun `default settings alert on everything and avoid nothing`() {
        val s = UserSettings()
        assertEquals(Category.entries.toSet(), s.alertCategories)
        assertEquals(emptySet<Category>(), s.avoidCategories)
        assertEquals(AlertMode.FOREGROUND_ONLY, s.alertMode)
        assertEquals(300, s.alertDistanceMeters)
    }

    @Test
    fun `avoid categories follow rules`() {
        val s = UserSettings(rules = mapOf(Category.ANPR to Rule.AVOID, Category.CCTV to Rule.SHOW_ONLY))
        assertEquals(setOf(Category.ANPR), s.avoidCategories)
        assertFalse(Category.CCTV in s.alertCategories)
        assertTrue(Category.BIOMETRIC in s.alertCategories) // mangler i map → standard (ALERT)
    }

    @Test
    fun `fastapi detail extraction`() {
        assertEquals("Already voted", extractFastApiDetail("""{"detail":"Already voted"}"""))
        assertEquals("a; b", extractFastApiDetail("""{"detail":[{"msg":"a"},{"msg":"b"}]}"""))
        assertNull(extractFastApiDetail("<html>502</html>"))
        assertNull(extractFastApiDetail(null))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `report rejects direction outside 0-359`() {
        NewPointReport(Category.CCTV, LatLng(55.0, 12.0), direction = 360)
    }
}
