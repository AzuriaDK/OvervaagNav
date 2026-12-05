package dk.blitzen.overvaagnav.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainModelTest {

    @Test
    fun `category parses all backend enum strings`() {
        listOf("ANPR", "CCTV", "WIFI_BT", "BIOMETRIC", "ACOUSTIC").forEach {
            assertEquals(it, Category.fromApi(it)?.apiValue)
        }
    }

    @Test
    fun `unknown category returns null instead of crashing`() {
        assertNull(Category.fromApi("DRONE"))
        assertNull(Category.fromApi(null))
    }

    @Test
    fun `unknown status falls back to pending`() {
        assertEquals(PointStatus.VERIFIED, PointStatus.fromApi("VERIFIED"))
        assertEquals(PointStatus.PENDING, PointStatus.fromApi("SOMETHING_NEW"))
    }

    @Test
    fun `rule semantics`() {
        assertFalse(Rule.SHOW_ONLY.alerts)
        assertTrue(Rule.ALERT.alerts)
        assertTrue(Rule.AVOID.alerts)
        assertFalse(Rule.ALERT.avoids)
        assertTrue(Rule.AVOID.avoids)
    }

    @Test
    fun `language tags resolve including regional and legacy norwegian`() {
        assertEquals(AppLanguage.DA, AppLanguage.fromTag("da-DK"))
        assertEquals(AppLanguage.NB, AppLanguage.fromTag("nb"))
        assertEquals(AppLanguage.NB, AppLanguage.fromTag("no-NO"))
        assertEquals(AppLanguage.ES, AppLanguage.fromTag("es_ES"))
        assertNull(AppLanguage.fromTag("pl"))
        assertNull(AppLanguage.fromTag(""))
    }

    @Test
    fun `exactly eight languages with english first`() {
        assertEquals(8, AppLanguage.entries.size)
        assertEquals(AppLanguage.EN, AppLanguage.entries.first())
    }
}
