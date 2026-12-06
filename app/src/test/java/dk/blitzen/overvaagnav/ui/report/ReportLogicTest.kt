package dk.blitzen.overvaagnav.ui.report

import dk.blitzen.overvaagnav.R
import dk.blitzen.overvaagnav.data.local.PhotoStore
import dk.blitzen.overvaagnav.domain.model.AppError
import dk.blitzen.overvaagnav.domain.model.LatLng
import dk.blitzen.overvaagnav.domain.model.PhotoCheck
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportLogicTest {

    private val point = LatLng(55.6761, 12.5683)
    private fun north(m: Double) = LatLng(point.latitude + m / 111_320.0, point.longitude)

    @Test
    fun `photo within 50 m confirms, beyond does not, missing gps is reported`() {
        val near = PhotoCheck.of(north(30.0), point)
        assertTrue(near is PhotoCheck.Within)
        assertEquals(30.0, (near as PhotoCheck.Within).distanceMeters, 1.0)

        val edge = PhotoCheck.of(north(50.0), point)
        assertTrue("50 m er inden for grænsen", edge is PhotoCheck.Within)

        val far = PhotoCheck.of(north(120.0), point)
        assertTrue(far is PhotoCheck.TooFar)

        assertEquals(PhotoCheck.NoLocation, PhotoCheck.of(null, point))
    }

    @Test
    fun `report form requires location and category`() {
        assertFalse(ReportUiState().canSubmit)
        assertFalse(ReportUiState(location = point).canSubmit)
        assertTrue(ReportUiState(location = point, category = dk.blitzen.overvaagnav.domain.model.Category.CCTV).canSubmit)
        assertFalse(ReportUiState(location = point, category = dk.blitzen.overvaagnav.domain.model.Category.CCTV, submitting = true).canSubmit)
    }

    @Test
    fun `server errors map to helpful messages`() {
        assertEquals(R.string.error_network, ReportViewModel.errorMessage(AppError.Network).text)
        val invalid = ReportViewModel.errorMessage(AppError.Invalid("direction must be 0-359"))
        assertEquals(R.string.report_rejected, invalid.text)
        assertEquals("direction must be 0-359", invalid.detail)
        assertEquals(R.string.error_generic, ReportViewModel.errorMessage(AppError.Server(500)).text)
    }

    @Test
    fun `photo upload keeps exif for the server by default`() {
        // Briefen: backenden laver 50 m-tjekket og fjerner EXIF. Ændres bevidst, hvis telefonen skal fjerne dem.
        assertFalse(PhotoStore.STRIP_EXIF_ON_DEVICE)
    }
}
