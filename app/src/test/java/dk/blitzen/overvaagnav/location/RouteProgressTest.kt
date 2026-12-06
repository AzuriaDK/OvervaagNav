package dk.blitzen.overvaagnav.location

import dk.blitzen.overvaagnav.domain.model.LatLng
import dk.blitzen.overvaagnav.domain.model.Maneuver
import dk.blitzen.overvaagnav.domain.model.Route
import dk.blitzen.overvaagnav.domain.model.parseCoordinates
import dk.blitzen.overvaagnav.domain.model.toCoordinateString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteProgressTest {

    // L-formet rute: 1000 m mod nord, derefter 500 m mod øst.
    private val start = LatLng(55.0, 12.0)
    private val corner = LatLng(55.0 + 1000 / 111_320.0, 12.0)
    private val end = LatLng(corner.latitude, 12.0 + 500 / (111_320.0 * Math.cos(Math.toRadians(corner.latitude))))

    private val route = Route(
        distanceKm = 1.5,
        timeSeconds = 150.0,
        coordinates = listOf(start, corner, end),
        maneuvers = listOf(
            Maneuver("Kør mod nord.", lengthKm = 1.0, timeSeconds = 100.0, type = 1),
            Maneuver("Drej til højre.", lengthKm = 0.5, timeSeconds = 50.0, type = 10),
            Maneuver("Du er ankommet.", lengthKm = 0.0, timeSeconds = 0.0, type = 4),
        ),
    )

    private fun alongNorth(m: Double) = LatLng(start.latitude + m / 111_320.0, start.longitude)

    @Test
    fun `progress on first leg shows the turn as next instruction`() {
        val s = RouteProgress(route).update(alongNorth(300.0))
        assertEquals(0, s.currentManeuver)
        assertEquals(1, s.nextManeuver)
        assertEquals(700.0, s.distanceToNextMeters, 5.0)
        assertEquals(1200.0, s.remainingMeters, 5.0)
        assertEquals(120.0, s.remainingSeconds, 1.0)
        assertTrue(s.distanceFromRouteMeters < 1.0)
        assertFalse(s.arrived)
    }

    @Test
    fun `after the corner the arrival is next`() {
        val p = RouteProgress(route)
        val afterCorner = LatLng(corner.latitude, corner.longitude + 100 / (111_320.0 * Math.cos(Math.toRadians(corner.latitude))))
        val s = p.update(afterCorner)
        assertEquals(1, s.currentManeuver)
        assertEquals(2, s.nextManeuver)
        assertEquals(400.0, s.distanceToNextMeters, 5.0)
    }

    @Test
    fun `off route distance and arrival`() {
        val p = RouteProgress(route)
        val offset = LatLng(alongNorth(500.0).latitude, 12.0 + 100 / (111_320.0 * Math.cos(Math.toRadians(55.0))))
        assertEquals(100.0, p.update(offset).distanceFromRouteMeters, 2.0)
        assertTrue(p.update(end).arrived)
    }

    @Test
    fun `degenerate route counts as arrived`() {
        val s = RouteProgress(route.copy(coordinates = listOf(start))).update(start)
        assertTrue(s.arrived)
        assertNull(s.nextManeuver)
    }

    @Test
    fun `coordinate parsing`() {
        assertEquals(LatLng(55.6761, 12.5683), parseCoordinates("55.6761, 12.5683"))
        assertEquals(LatLng(55.6761, 12.5683), parseCoordinates(" 55.6761 12.5683 "))
        assertEquals(LatLng(55.6761, 12.5683), parseCoordinates("55,6761; 12,5683"))
        assertEquals(LatLng(-33.9, -70.1), parseCoordinates("-33.9,-70.1"))
        assertNull(parseCoordinates("Vesterbrogade 1"))
        assertNull(parseCoordinates("95.0, 12.0"))
        assertNull(parseCoordinates("55.6"))
        assertEquals("55.67610, 12.56830", LatLng(55.6761, 12.5683).toCoordinateString())
    }
}
