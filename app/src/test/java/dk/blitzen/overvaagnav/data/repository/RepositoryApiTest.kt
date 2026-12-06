package dk.blitzen.overvaagnav.data.repository

import dk.blitzen.overvaagnav.data.remote.ApiConfig
import dk.blitzen.overvaagnav.data.remote.ApiJson
import dk.blitzen.overvaagnav.data.remote.OvervaagNavApi
import dk.blitzen.overvaagnav.domain.model.AppError
import dk.blitzen.overvaagnav.domain.model.AppResult
import dk.blitzen.overvaagnav.domain.model.BoundingBox
import dk.blitzen.overvaagnav.domain.model.Category
import dk.blitzen.overvaagnav.domain.model.LatLng
import dk.blitzen.overvaagnav.domain.model.NewPointReport
import dk.blitzen.overvaagnav.domain.model.PointStatus
import dk.blitzen.overvaagnav.domain.model.VoteType
import dk.blitzen.overvaagnav.domain.repository.DeviceIdRepository
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.Locale
import java.util.concurrent.TimeUnit

/** Kører repositories mod en lokal MockWebServer med svar i samme format som produktions-API'et. */
class RepositoryApiTest {

    private lateinit var server: MockWebServer
    private lateinit var api: OvervaagNavApi
    private lateinit var config: ApiConfig
    private val deviceId = object : DeviceIdRepository {
        override suspend fun getDeviceId() = UUID
    }

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
        config = ApiConfig(server.url("/"))
        val client = OkHttpClient.Builder().readTimeout(5, TimeUnit.SECONDS).build()
        api = Retrofit.Builder()
            .baseUrl(config.baseUrl)
            .client(client)
            .addConverterFactory(ApiJson.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(OvervaagNavApi::class.java)
    }

    @After
    fun tearDown() {
        runCatching { server.shutdown() } // kan allerede være lukket af netværksfejl-testen
    }

    private fun points() = PointsRepositoryImpl(api, deviceId, config)
    private fun json(body: String, code: Int = 200) =
        MockResponse().setResponseCode(code).setHeader("Content-Type", "application/json").setBody(body)

    // --- Punkter ---

    @Test
    fun `getPoints parses production GeoJSON and sends correct query`() = runTest {
        server.enqueue(json(POINTS_FIXTURE))

        val result = points().getPoints(BoundingBox.DENMARK, setOf(Category.CCTV, Category.ANPR))

        val list = (result as AppResult.Success).value
        assertEquals(3, list.size) // det ukendte "DRONE"-punkt springes over
        val first = list[0]
        assertEquals("472d6bc3-39fc-4a70-9b57-3cd85ea2c41c", first.id)
        assertEquals(Category.ANPR, first.category)
        assertEquals(PointStatus.VERIFIED, first.status)
        assertEquals(55.679, first.location.latitude, 1e-9) // GeoJSON [lon, lat] vendt korrekt
        assertEquals(12.569, first.location.longitude, 1e-9)
        assertEquals(90, first.direction)
        assertNull("tom photo_url skal blive null", first.photoUrl)
        assertEquals(2, first.verifiedCount)

        assertNull(list[1].direction)
        assertEquals(server.url("/uploads/abc.jpg").toString(), list[2].photoUrl)
        assertTrue(list[2].isOwn)

        val request = server.takeRequest()
        val url = request.requestUrl!!
        assertEquals("/api/v1/points", url.encodedPath)
        assertEquals("ANPR,CCTV", url.queryParameter("categories"))
        assertEquals("ALL", url.queryParameter("status_filter"))
        assertEquals(UUID, url.queryParameter("device_uuid"))
        assertEquals("54.5", url.queryParameter("min_lat"))
    }

    @Test
    fun `getPoints with no categories makes no request`() = runTest {
        val result = points().getPoints(BoundingBox.DENMARK, emptySet())
        assertEquals(emptyList<Any>(), (result as AppResult.Success).value)
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `vote sends form fields and maps 409 to Conflict`() = runTest {
        server.enqueue(json("""{"detail":"Already voted"}""", code = 409))

        val result = points().vote("abc-123", VoteType.VERIFY)

        assertEquals(AppResult.Failure(AppError.Conflict), result)
        val request = server.takeRequest()
        assertEquals("/api/v1/points/abc-123/verify", request.path)
        val body = request.body.readUtf8()
        assertTrue(body, body.contains("vote_type=VERIFY"))
        assertTrue(body, body.contains("device_uuid=$UUID"))
    }

    @Test
    fun `422 exposes FastAPI validation message`() = runTest {
        server.enqueue(
            json(
                """{"detail":[{"loc":["body","vote_type"],"msg":"Input should be 'VERIFY' or 'DISPUTE'","type":"enum"}]}""",
                code = 422,
            ),
        )
        val result = points().vote("x", VoteType.DISPUTE)
        assertEquals(AppResult.Failure(AppError.Invalid("Input should be 'VERIFY' or 'DISPUTE'")), result)
    }

    @Test
    fun `report sends multipart with dot decimals even on Danish locale`() = runTest {
        val previous = Locale.getDefault()
        Locale.setDefault(Locale("da", "DK"))
        try {
            server.enqueue(json("""{"id":"new"}""", code = 201))
            val result = points().report(
                NewPointReport(
                    category = Category.WIFI_BT,
                    location = LatLng(55.6761, 12.5683),
                    direction = 45,
                    comment = "  Ved lyskrydset  ",
                ),
            )
            assertEquals(AppResult.Success(Unit), result)
            val request = server.takeRequest()
            assertTrue(request.getHeader("Content-Type")!!.startsWith("multipart/form-data"))
            val body = request.body.readUtf8()
            assertTrue(body, body.contains("55.6761"))
            assertTrue(body, body.contains("12.5683"))
            assertFalse(body, body.contains("55,6761"))
            assertTrue(body, body.contains("WIFI_BT"))
            assertTrue(body, body.contains("Ved lyskrydset"))
            assertFalse("ingen photo-del uden foto", body.contains("name=\"photo\""))
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test
    fun `getMyPoints handles both flat objects and features`() = runTest {
        server.enqueue(
            json(
                """[
                  {"id":"p1","category":"CCTV","status":"PENDING","latitude":55.1,"longitude":10.2,"is_own":true},
                  {"type":"Feature","geometry":{"type":"Point","coordinates":[12.0,56.0]},
                   "properties":{"id":"p2","category":"ACOUSTIC","status":"VERIFIED"}},
                  {"id":"p3","category":"CCTV"}
                ]""",
            ),
        )
        val list = (points().getMyPoints() as AppResult.Success).value
        assertEquals(listOf("p1", "p2"), list.map { it.id }) // p3 mangler koordinater
        assertEquals(56.0, list[1].location.latitude, 1e-9)
    }

    @Test
    fun `network failure maps to Network`() = runTest {
        server.shutdown()
        val result = points().getPoints(BoundingBox.DENMARK)
        assertEquals(AppResult.Failure(AppError.Network), result)
    }

    @Test
    fun `server error maps to Server with code`() = runTest {
        server.enqueue(MockResponse().setResponseCode(502))
        assertEquals(AppResult.Failure(AppError.Server(502)), points().getPoints(BoundingBox.DENMARK))
    }

    @Test
    fun `malformed body maps to Parse`() = runTest {
        server.enqueue(json("""{"features": "nope"}"""))
        assertEquals(AppResult.Failure(AppError.Parse), points().getPoints(BoundingBox.DENMARK))
    }

    // --- Rute ---

    @Test
    fun `planRoute sends lat-lon order and explicit avoid list`() = runTest {
        server.enqueue(json(ROUTE_FIXTURE))

        val result = RouteRepositoryImpl(api, deviceId).planRoute(
            origin = LatLng(55.6761, 12.5683),
            destination = LatLng(56.1629, 10.2039),
            avoidCategories = setOf(Category.CCTV, Category.ANPR),
        )

        val plan = (result as AppResult.Success).value
        assertEquals(162.4, plan.normalRoute.distanceKm, 1e-9)
        assertEquals(2, plan.avoidedRoute.coordinates.size)
        assertEquals(55.6761, plan.avoidedRoute.coordinates[0].latitude, 1e-9)
        assertEquals(10, plan.normalRoute.maneuvers[1].type)
        assertEquals(1, plan.encountered.size)
        assertEquals(Category.ANPR, plan.encountered[0].category)
        assertEquals(4.2, plan.distanceDifferenceKm, 1e-9)

        val sent = ApiJson.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject
        assertEquals("55.6761", sent["origin"]!!.jsonArray[0].jsonPrimitive.content)
        assertEquals(listOf("ANPR", "CCTV"), sent["avoid_categories"]!!.jsonArray.map { it.jsonPrimitive.content })
        assertEquals(UUID, sent["device_uuid"]!!.jsonPrimitive.content)
    }

    @Test
    fun `planRoute with nothing to avoid still sends empty list`() = runTest {
        server.enqueue(json(ROUTE_FIXTURE))
        RouteRepositoryImpl(api, deviceId).planRoute(LatLng(55.0, 12.0), LatLng(56.0, 10.0), emptySet())
        val sent = ApiJson.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject
        assertEquals(0, sent["avoid_categories"]!!.jsonArray.size)
    }

    // --- Adressesøgning ---

    @Test
    fun `geocode sends trimmed query, rounded bias and no device id`() = runTest {
        server.enqueue(
            json(
                """[
                  {"label":"Vesterbrogade 1, 1620 København V","street":"Vesterbrogade","housenumber":"1","postcode":"1620","city":"København V","latitude":55.675,"longitude":12.567},
                  {"label":"","street":"Vesterbrogade","housenumber":"2","postcode":"1620","city":"København V","latitude":55.6751,"longitude":12.5665},
                  {"label":"Uden koordinater"}
                ]""",
            ),
        )

        val result = GeocodingRepositoryImpl(api).search("  vesterbrogade   1  ", near = LatLng(55.676123, 12.568765))

        val list = (result as AppResult.Success).value
        assertEquals(2, list.size)
        assertEquals("Vesterbrogade 1, 1620 København V", list[0].label)
        assertEquals("Vesterbrogade 2, 1620 København V", list[1].label) // label bygget fra felterne
        val url = server.takeRequest().requestUrl!!
        assertEquals("/api/v1/geocode", url.encodedPath)
        assertEquals("vesterbrogade 1", url.queryParameter("q"))
        assertEquals("55.68", url.queryParameter("lat"))
        assertEquals("12.57", url.queryParameter("lon"))
        assertNull(url.queryParameter("device_uuid"))
    }

    @Test
    fun `geocode skips short queries and omits bias when unknown`() = runTest {
        assertEquals(AppResult.Success(emptyList<Any>()), GeocodingRepositoryImpl(api).search("ve"))
        assertEquals(0, server.requestCount)

        server.enqueue(json("[]"))
        GeocodingRepositoryImpl(api).search("Odense")
        val url = server.takeRequest().requestUrl!!
        assertNull(url.queryParameter("lat"))
    }

    @Test
    fun `geocode endpoint missing on backend maps to NotFound`() = runTest {
        server.enqueue(json("""{"detail":"Not Found"}""", code = 404))
        assertEquals(AppResult.Failure(AppError.NotFound), GeocodingRepositoryImpl(api).search("Aarhus C"))
    }

    // --- Favoritter ---

    @Test
    fun `favorites refresh, add and delete keep the flow in sync`() = runTest {
        val repo = FavoritesRepositoryImpl(api, deviceId)

        server.enqueue(json("""[{"id":7,"name":"Arbejde","latitude":55.7,"longitude":12.5},{"id":"a","name":"hjem","latitude":55.6,"longitude":12.4}]"""))
        repo.refresh()
        assertEquals(listOf("Arbejde", "hjem"), repo.favorites.value.map { it.name })
        assertEquals("7", repo.favorites.value[0].id) // numerisk id tåles

        server.enqueue(json("""{"id":8}""", code = 201))
        server.enqueue(json("""[{"id":7,"name":"Arbejde","latitude":55.7,"longitude":12.5},{"id":8,"name":"Sommerhus","latitude":56.0,"longitude":11.0},{"id":"a","name":"hjem","latitude":55.6,"longitude":12.4}]"""))
        assertEquals(AppResult.Success(Unit), repo.add(" Sommerhus ", LatLng(56.0, 11.0)))
        server.takeRequest() // første GET
        val addBody = ApiJson.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject
        assertEquals("Sommerhus", addBody["name"]!!.jsonPrimitive.content)
        assertEquals("AVOID_SURVEILLANCE", addBody["avoid_preference"]!!.jsonPrimitive.content)
        assertEquals(3, repo.favorites.value.size)

        server.takeRequest() // GET efter add
        server.enqueue(MockResponse().setResponseCode(204))
        assertEquals(AppResult.Success(Unit), repo.delete("8"))
        assertEquals("/api/v1/favorites/8?device_uuid=$UUID", server.takeRequest().path)
        assertEquals(listOf("7", "a"), repo.favorites.value.map { it.id })
    }

    @Test
    fun `blank favorite name is rejected locally`() = runTest {
        val result = FavoritesRepositoryImpl(api, deviceId).add("   ", LatLng(55.0, 12.0))
        assertEquals(AppResult.Failure(AppError.Invalid(null)), result)
        assertEquals(0, server.requestCount)
    }

    private companion object {
        const val UUID = "3f2b8c1e-9d4a-4e6f-8b2a-1c3d5e7f9a0b"

        // De to første features er kopieret fra produktions-API'et 2026-12-06.
        val POINTS_FIXTURE = """
        {"type":"FeatureCollection","features":[
          {"type":"Feature","geometry":{"type":"Point","coordinates":[12.569,55.679]},"properties":{"id":"472d6bc3-39fc-4a70-9b57-3cd85ea2c41c","category":"ANPR","status":"VERIFIED","direction":90,"comment":"Test ANPR camera at Rådhuspladsen","photo_url":"","is_own":false,"verified_count":2,"disputed_count":0,"created_at":"2026-11-30T19:18:30.808563+00:00"}},
          {"type":"Feature","geometry":{"type":"Point","coordinates":[10.388,55.396]},"properties":{"id":"a0000001-0000-0000-0000-000000000005","category":"CCTV","status":"PENDING","direction":null,"comment":null,"photo_url":null,"is_own":false,"verified_count":0,"disputed_count":0,"created_at":null}},
          {"type":"Feature","geometry":{"type":"Point","coordinates":[12.0,55.5]},"properties":{"id":"x1","category":"DRONE","status":"VERIFIED"}},
          {"type":"Feature","geometry":{"type":"Point","coordinates":[12.55,55.69]},"properties":{"id":"own1","category":"CCTV","status":"PENDING","photo_url":"/uploads/abc.jpg","is_own":true,"some_new_field":"ignored"}}
        ]}
        """.trimIndent()

        val ROUTE_FIXTURE = """
        {
          "normal_route":{"distance_km":162.4,"time_seconds":6120,"coordinates":[[55.6761,12.5683],[56.1629,10.2039]],
            "maneuvers":[{"instruction":"Kør mod vest.","length":0.4,"time":38,"type":1},{"instruction":"Drej til højre.","length":1.2,"time":90,"type":10}]},
          "avoided_route":{"distance_km":166.6,"time_seconds":6600.5,"coordinates":[[55.6761,12.5683],[56.1629,10.2039]],"maneuvers":[]},
          "encountered_surveillance_count":1,
          "encountered_surveillance":[{"id":"472d6bc3-39fc-4a70-9b57-3cd85ea2c41c","category":"ANPR","lat":55.679,"lon":12.569,"comment":"Rådhuspladsen","status":"VERIFIED"}],
          "distance_difference_km":4.2,
          "time_difference_seconds":480.5
        }
        """.trimIndent()
    }
}
