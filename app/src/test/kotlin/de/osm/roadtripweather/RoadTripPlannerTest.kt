package de.osm.roadtripweather

import de.osm.roadtripweather.data.RoadTripApiClient
import de.osm.roadtripweather.domain.AppLanguage
import de.osm.roadtripweather.domain.BERLIN_ZONE
import de.osm.roadtripweather.domain.GeometryUtils
import de.osm.roadtripweather.domain.LatLon
import de.osm.roadtripweather.domain.RouteGeometry
import de.osm.roadtripweather.domain.SampledRoutePoint
import de.osm.roadtripweather.domain.Severity
import de.osm.roadtripweather.domain.WeatherClassifier
import de.osm.roadtripweather.ui.FormattingUtils
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZonedDateTime

class RoadTripPlannerTest {

  @Test
  fun wmoDescriptions_matchGermanAndEnglishLabels() {
    // German prototype labels
    assertEquals("Klar/Sonnig", WeatherClassifier.describeWmoCode(0, AppLanguage.DE))
    assertEquals("Überwiegend klar", WeatherClassifier.describeWmoCode(1, AppLanguage.DE))
    assertEquals("Teilweise bewölkt", WeatherClassifier.describeWmoCode(2, AppLanguage.DE))
    assertEquals("Bedeckt", WeatherClassifier.describeWmoCode(3, AppLanguage.DE))
    assertEquals("Nebel", WeatherClassifier.describeWmoCode(45, AppLanguage.DE))
    assertEquals("Reifnebel", WeatherClassifier.describeWmoCode(48, AppLanguage.DE))
    assertEquals("Leichter Regen", WeatherClassifier.describeWmoCode(61, AppLanguage.DE))
    assertEquals("Schneekorner", WeatherClassifier.describeWmoCode(77, AppLanguage.DE))
    assertEquals("Starkes Gewitter mit Hagel", WeatherClassifier.describeWmoCode(99, AppLanguage.DE))
    assertEquals("Unbekannt", WeatherClassifier.describeWmoCode(123, AppLanguage.DE))
    assertEquals("keine Daten", WeatherClassifier.describeWmoCode(null, AppLanguage.DE))

    // English labels
    assertEquals("Clear/Sunny", WeatherClassifier.describeWmoCode(0, AppLanguage.EN))
    assertEquals("Mainly clear", WeatherClassifier.describeWmoCode(1, AppLanguage.EN))
    assertEquals("Partly cloudy", WeatherClassifier.describeWmoCode(2, AppLanguage.EN))
    assertEquals("Overcast", WeatherClassifier.describeWmoCode(3, AppLanguage.EN))
    assertEquals("Fog", WeatherClassifier.describeWmoCode(45, AppLanguage.EN))
    assertEquals("Depositing rime fog", WeatherClassifier.describeWmoCode(48, AppLanguage.EN))
    assertEquals("Slight rain", WeatherClassifier.describeWmoCode(61, AppLanguage.EN))
    assertEquals("Snow grains", WeatherClassifier.describeWmoCode(77, AppLanguage.EN))
    assertEquals("Heavy thunderstorm with hail", WeatherClassifier.describeWmoCode(99, AppLanguage.EN))
    assertEquals("Unknown", WeatherClassifier.describeWmoCode(123, AppLanguage.EN))
    assertEquals("no data", WeatherClassifier.describeWmoCode(null, AppLanguage.EN))

    // Severity bilingual labels
    assertEquals("Gut", Severity.GOOD.label(AppLanguage.DE))
    assertEquals("Good", Severity.GOOD.label(AppLanguage.EN))
    assertEquals("Vorsicht", Severity.CAUTION.label(AppLanguage.DE))
    assertEquals("Caution", Severity.CAUTION.label(AppLanguage.EN))
    assertEquals("Schlecht", Severity.BAD.label(AppLanguage.DE))
    assertEquals("Bad", Severity.BAD.label(AppLanguage.EN))

    // Route km bilingual formatting
    assertEquals("km 125,4 der Strecke", FormattingUtils.formatPopupRouteKm(125.4, AppLanguage.DE))
    assertEquals("km 125.4 of route", FormattingUtils.formatPopupRouteKm(125.4, AppLanguage.EN))
  }

  @Test
  fun severityRules_matchPrototypeThresholdsExactly() {
    assertEquals(Severity.BAD, WeatherClassifier.evaluateSeverity(51, 0.0, 5.0))
    assertEquals(Severity.BAD, WeatherClassifier.evaluateSeverity(99, 0.0, 5.0))
    assertEquals(Severity.BAD, WeatherClassifier.evaluateSeverity(0, 0.51, 5.0))
    assertEquals(Severity.GOOD, WeatherClassifier.evaluateSeverity(0, 0.50, 30.0))

    for (cautionCode in listOf(1, 2, 3, 45, 48)) {
      assertEquals(Severity.CAUTION, WeatherClassifier.evaluateSeverity(cautionCode, 0.0, 10.0))
    }
    assertEquals(Severity.CAUTION, WeatherClassifier.evaluateSeverity(0, 0.0, 30.1))

    assertEquals(Severity.GOOD, WeatherClassifier.evaluateSeverity(0, 0.0, 12.0))
    assertEquals(Severity.GOOD, WeatherClassifier.evaluateSeverity(null, null, null))
  }

  @Test
  fun literalCoordinates_parsedAndValidatedCorrectly() {
    val berlin = GeometryUtils.parseLiteralCoordinates("52.52, 13.405")
    assertNotNull(berlin)
    assertEquals(52.52, berlin!!.lat, 1e-6)
    assertEquals(13.405, berlin.lon, 1e-6)

    assertNull(GeometryUtils.parseLiteralCoordinates("Berlin"))
    assertNull(GeometryUtils.parseLiteralCoordinates("95.0, 13.4"))
    assertNull(GeometryUtils.parseLiteralCoordinates("52.5, 190.0"))
  }

  @Test
  fun haversineAndEvenSampling_projectDistancesAndArrivalTimes() {
    val berlin = LatLon(52.5200, 13.4050)
    val hannover = LatLon(52.3759, 9.7320)
    val koeln = LatLon(50.9375, 6.9603)

    val distBerlinMunichKm = GeometryUtils.haversineMeters(berlin, LatLon(48.1351, 11.5820)) / 1000.0
    assertTrue("Expected ~504 km, got $distBerlinMunichKm", distBerlinMunichKm in 495.0..515.0)

    val route = RouteGeometry(
      points = listOf(berlin, hannover, koeln),
      totalDistanceMeters = 480_000.0,
      totalDurationSeconds = 4 * 3600.0,
      providerLabel = "OSRM",
    )
    val departure = ZonedDateTime.of(2026, 12, 7, 8, 0, 0, 0, BERLIN_ZONE)
    val samples = GeometryUtils.sampleRouteEvenly(route, sampleCount = 5, departureTime = departure)

    assertEquals(5, samples.size)
    assertEquals(berlin.lat, samples.first().location.lat, 1e-6)
    assertEquals(koeln.lat, samples.last().location.lat, 1e-6)
    assertEquals(0.0, samples.first().distanceKm, 1e-6)
    assertEquals(departure, samples[0].arrivalTime)
    assertEquals(departure.plusHours(1), samples[1].arrivalTime)
    assertEquals(departure.plusHours(2), samples[2].arrivalTime)
    assertEquals(departure.plusHours(4), samples[4].arrivalTime)

    val expectedStep = samples.last().distanceKm / 4.0
    for (i in 1 until samples.size) {
      val delta = samples[i].distanceKm - samples[i - 1].distanceKm
      assertEquals(expectedStep, delta, 1e-4)
    }
  }

  @Test
  fun googlePolylineDecoder_matchesStandardReferenceVector() {
    val decoded = GeometryUtils.decodeGooglePolyline("_p~iF~ps|U_ulLnnqC_mqNvxq`@")
    assertEquals(3, decoded.size)
    assertEquals(38.5, decoded[0].lat, 1e-4)
    assertEquals(-120.2, decoded[0].lon, 1e-4)
    assertEquals(40.7, decoded[1].lat, 1e-4)
    assertEquals(-120.95, decoded[1].lon, 1e-4)
    assertEquals(43.252, decoded[2].lat, 1e-4)
    assertEquals(-126.453, decoded[2].lon, 1e-4)
  }

  @Test
  fun apiClient_nominatimFallbackOsrmAndBatchedWeather_workEndToEnd() = runTest {
    val server = MockWebServer()
    server.start()
    try {
      val baseUrl = server.url("").toString().trimEnd('/')
      val client = RoadTripApiClient(
        nominatimBaseUrl = baseUrl,
        openMeteoGeocodingBaseUrl = baseUrl,
        osrmBaseUrl = baseUrl,
        openMeteoForecastBaseUrl = baseUrl,
        nominatimMinIntervalMs = 0L,
      )

      server.enqueue(MockResponse().setResponseCode(200).setBody("[]"))
      server.enqueue(
        MockResponse().setResponseCode(200).setBody(
          """{"results":[{"name":"Berlin","latitude":52.52,"longitude":13.405,"admin1":"Berlin","country_code":"DE"}]}"""
        )
      )

      val geocoded = client.geocode("Berlin", AppLanguage.EN)
      assertEquals("Berlin", geocoded.displayName)
      assertEquals(52.52, geocoded.location.lat, 1e-4)

      val nominatimReq = server.takeRequest()
      assertEquals("de", nominatimReq.requestUrl?.queryParameter("countrycodes"))
      assertEquals("en", nominatimReq.requestUrl?.queryParameter("accept-language"))
      assertTrue(nominatimReq.getHeader("User-Agent")!!.contains("RoadTripWeatherPlanner"))
      server.takeRequest()

      server.enqueue(
        MockResponse().setResponseCode(200).setBody(
          """{"code":"Ok","routes":[{"distance":100000.0,"duration":3600.0,"geometry":{"coordinates":[[13.405,52.52],[11.576,48.137]]}}]}"""
        )
      )
      val route = client.fetchRouteOsrm(LatLon(52.52, 13.405), LatLon(48.137, 11.576), AppLanguage.EN)
      assertEquals(2, route.points.size)
      assertEquals(52.52, route.points[0].lat, 1e-4)
      assertEquals(13.405, route.points[0].lon, 1e-4)
      server.takeRequest()

      val t0 = ZonedDateTime.of(2026, 12, 7, 10, 20, 0, 0, BERLIN_ZONE)
      val tOutOfRange = t0.plusDays(25)
      val pts = listOf(
        SampledRoutePoint(0, LatLon(52.52, 13.405), 0.0, 0.0, t0),
        SampledRoutePoint(1, LatLon(48.137, 11.576), 500.0, 1.0, tOutOfRange),
      )

      server.enqueue(
        MockResponse().setResponseCode(200).setBody(
          """
          [
            {
              "hourly": {
                "time": ["2026-12-07T09:00", "2026-12-07T10:00", "2026-12-07T11:00"],
                "temperature_2m": [3.0, 4.5, 5.2],
                "precipitation": [0.0, 1.2, 0.0],
                "wind_speed_10m": [12.0, 18.0, 15.0],
                "weather_code": [2, 61, 3]
              }
            },
            {
              "hourly": {
                "time": ["2026-12-07T09:00", "2026-12-07T10:00", "2026-12-07T11:00"],
                "temperature_2m": [1.0, 2.0, 2.5],
                "precipitation": [0.0, 0.0, 0.0],
                "wind_speed_10m": [8.0, 9.0, 10.0],
                "weather_code": [0, 0, 0]
              }
            }
          ]
          """.trimIndent()
        )
      )

      val forecasts = client.fetchBatchedWeather(pts, AppLanguage.EN)
      val weatherReq = server.takeRequest()
      assertEquals("52.52000,48.13700", weatherReq.requestUrl?.queryParameter("latitude"))
      assertEquals("13.40500,11.57600", weatherReq.requestUrl?.queryParameter("longitude"))

      assertEquals(2, forecasts.size)
      assertFalse(forecasts[0].isOutOfRange)
      assertEquals("Slight rain", forecasts[0].localizedCondition(AppLanguage.EN))
      assertEquals("Leichter Regen", forecasts[0].localizedCondition(AppLanguage.DE))
      assertEquals(Severity.BAD, forecasts[0].severity)
      assertEquals(4.5, forecasts[0].temperatureC!!, 1e-4)

      assertTrue(forecasts[1].isOutOfRange)
      assertEquals("no data", forecasts[1].localizedCondition(AppLanguage.EN))
      assertEquals("keine Daten", forecasts[1].localizedCondition(AppLanguage.DE))
    } finally {
      server.shutdown()
    }
  }
}
