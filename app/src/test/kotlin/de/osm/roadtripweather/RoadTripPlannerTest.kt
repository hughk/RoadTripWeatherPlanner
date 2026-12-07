package de.osm.roadtripweather

import de.osm.roadtripweather.data.RoadTripApiClient
import de.osm.roadtripweather.domain.AppLanguage
import de.osm.roadtripweather.domain.BERLIN_ZONE
import de.osm.roadtripweather.domain.DistanceUnit
import de.osm.roadtripweather.domain.DistanceUnitMode
import de.osm.roadtripweather.domain.GeocodedPlace
import de.osm.roadtripweather.domain.GermanPlacesCatalog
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
    assertEquals("Klar/Sonnig", WeatherClassifier.describeWmoCode(0, AppLanguage.DE))
    assertEquals("Teilweise bewölkt", WeatherClassifier.describeWmoCode(2, AppLanguage.DE))
    assertEquals("Leichter Regen", WeatherClassifier.describeWmoCode(61, AppLanguage.DE))
    assertEquals("Schneekorner", WeatherClassifier.describeWmoCode(77, AppLanguage.DE))
    assertEquals("Starkes Gewitter mit Hagel", WeatherClassifier.describeWmoCode(99, AppLanguage.DE))
    assertEquals("Unbekannt", WeatherClassifier.describeWmoCode(123, AppLanguage.DE))
    assertEquals("keine Daten", WeatherClassifier.describeWmoCode(null, AppLanguage.DE))

    assertEquals("Clear/Sunny", WeatherClassifier.describeWmoCode(0, AppLanguage.EN))
    assertEquals("Partly cloudy", WeatherClassifier.describeWmoCode(2, AppLanguage.EN))
    assertEquals("Slight rain", WeatherClassifier.describeWmoCode(61, AppLanguage.EN))
    assertEquals("Snow grains", WeatherClassifier.describeWmoCode(77, AppLanguage.EN))
    assertEquals("Heavy thunderstorm with hail", WeatherClassifier.describeWmoCode(99, AppLanguage.EN))
    assertEquals("Unknown", WeatherClassifier.describeWmoCode(123, AppLanguage.EN))
    assertEquals("no data", WeatherClassifier.describeWmoCode(null, AppLanguage.EN))

    assertEquals("km 125,4 der Strecke", FormattingUtils.formatPopupRouteKm(125.4, AppLanguage.DE))
    assertEquals("km 125.4 of route", FormattingUtils.formatPopupRouteKm(125.4, AppLanguage.EN))

    // Distance units (system locale resolution + km/mi formatting)
    assertEquals(DistanceUnit.KM, DistanceUnitMode.fromLocale(java.util.Locale.GERMANY))
    assertEquals(DistanceUnit.MILES, DistanceUnitMode.fromLocale(java.util.Locale.US))
    assertEquals(DistanceUnit.MILES, DistanceUnitMode.fromLocale(java.util.Locale.UK))
    assertEquals("62.1 mi", FormattingUtils.formatKm(100.0, AppLanguage.EN, DistanceUnit.MILES))
    assertEquals("mi 62.1 of route", FormattingUtils.formatPopupRouteKm(100.0, AppLanguage.EN, DistanceUnit.MILES))
    assertEquals("Meile 62,1 der Strecke", FormattingUtils.formatPopupRouteKm(100.0, AppLanguage.DE, DistanceUnit.MILES))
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
  fun nearestGermanPlaceCatalog_resolvesExactAndApproximateLabels() {
    // Inside central Munich (< 6 km) -> exact name
    val centralMunich = GermanPlacesCatalog.findNearest(LatLon(48.137, 11.576), AppLanguage.EN)
    assertEquals("Munich", centralMunich.placeName)
    assertFalse(centralMunich.isApproximate)

    // Rural highway stretch ~18 km north of Ingolstadt -> approximate ("near Ingolstadt" / "bei Ingolstadt")
    val ruralA9 = GermanPlacesCatalog.findNearest(LatLon(48.920, 11.430), AppLanguage.EN)
    assertEquals("Ingolstadt", ruralA9.placeName)
    assertTrue(ruralA9.isApproximate)
    assertEquals(
      "near Ingolstadt",
      GermanPlacesCatalog.formatPlaceWithProximity(ruralA9.placeName, ruralA9.isApproximate, AppLanguage.EN),
    )
    assertEquals(
      "bei Ingolstadt",
      GermanPlacesCatalog.formatPlaceWithProximity(ruralA9.placeName, ruralA9.isApproximate, AppLanguage.DE),
    )
  }

  @Test
  fun literalCoordinates_parsedAndValidatedCorrectly() {
    val berlin = GeometryUtils.parseLiteralCoordinates("52.52, 13.405")
    assertNotNull(berlin)
    assertEquals(52.52, berlin!!.lat, 1e-6)
    assertEquals(13.405, berlin.lon, 1e-6)

    assertNull(GeometryUtils.parseLiteralCoordinates("Pariser Platz 1, Berlin"))
    assertNull(GeometryUtils.parseLiteralCoordinates("95.0, 13.4"))
  }

  @Test
  fun haversineAndEvenSampling_projectDistancesAndArrivalTimes() {
    val berlin = LatLon(52.5200, 13.4050)
    val hannover = LatLon(52.3759, 9.7320)
    val koeln = LatLon(50.9375, 6.9603)

    val route = RouteGeometry(
      points = listOf(berlin, hannover, koeln),
      totalDistanceMeters = 480_000.0,
      totalDurationSeconds = 4 * 3600.0,
      providerLabel = "OSRM",
    )
    val departure = ZonedDateTime.of(2026, 12, 7, 8, 0, 0, 0, BERLIN_ZONE)
    val samples = GeometryUtils.sampleRouteEvenly(route, sampleCount = 5, departureTime = departure)

    assertEquals(5, samples.size)
    assertEquals(departure, samples[0].arrivalTime)
    assertEquals(departure.plusHours(2), samples[2].arrivalTime)
    assertEquals(departure.plusHours(4), samples[4].arrivalTime)
  }

  @Test
  fun apiClient_streetAddressGeocodingReversePlaceNamesAndBatchedWeather() = runTest {
    val server = MockWebServer()
    server.start()
    try {
      val baseUrl = server.url("").toString().trimEnd('/')
      val client = RoadTripApiClient(
        nominatimBaseUrl = baseUrl,
        photonBaseUrl = baseUrl,
        openMeteoGeocodingBaseUrl = baseUrl,
        osrmBaseUrl = baseUrl,
        openMeteoForecastBaseUrl = baseUrl,
        nominatimMinIntervalMs = 0L,
      )

      // 1. Nominatim street address with house_number + road + city -> formatted "Pariser Platz 1, Berlin"
      server.enqueue(
        MockResponse().setResponseCode(200).setBody(
          """
          [
            {
              "lat": "52.51627",
              "lon": "13.37770",
              "name": "",
              "display_name": "1, Pariser Platz, Mitte, Berlin, 10117, Deutschland",
              "address": {
                "house_number": "1",
                "road": "Pariser Platz",
                "postcode": "10117",
                "city": "Berlin"
              }
            }
          ]
          """.trimIndent()
        )
      )

      val streetResolved = client.geocode("Pariser Platz 1, 10117 Berlin", AppLanguage.EN)
      assertEquals("Pariser Platz 1, Berlin", streetResolved.displayName)
      assertEquals(52.51627, streetResolved.location.lat, 1e-4)
      val nominatimReq = server.takeRequest()
      assertEquals("1", nominatimReq.requestUrl?.queryParameter("addressdetails"))

      // 2. Checkpoint place-name resolution (3 points: Start, Midpoint via Photon Reverse, End)
      val t0 = ZonedDateTime.of(2026, 12, 7, 10, 20, 0, 0, BERLIN_ZONE)
      val pts = listOf(
        SampledRoutePoint(0, LatLon(52.5163, 13.3777), 0.0, 0.0, t0),
        SampledRoutePoint(1, LatLon(51.3400, 12.3750), 190.0, 0.5, t0.plusHours(2)),
        SampledRoutePoint(2, LatLon(48.1371, 11.5754), 580.0, 1.0, t0.plusHours(5)),
      )

      server.enqueue(
        MockResponse().setResponseCode(200).setBody(
          """
          {
            "features": [
              {
                "geometry": { "coordinates": [12.3731, 51.3397] },
                "properties": { "city": "Leipzig", "countrycode": "DE" }
              }
            ]
          }
          """.trimIndent()
        )
      )

      val originPlace = GeocodedPlace("Start", "Pariser Platz 1, Berlin", pts[0].location, "OSM")
      val destPlace = GeocodedPlace("End", "Marienplatz 1, Munich", pts[2].location, "OSM")
      val resolvedPlaces = client.resolveRoutePlaceNames(pts, originPlace, destPlace, AppLanguage.EN)

      assertEquals("Pariser Platz 1, Berlin", resolvedPlaces[0].formatted(AppLanguage.EN))
      assertEquals("Leipzig", resolvedPlaces[1].formatted(AppLanguage.EN))
      assertEquals("Marienplatz 1, Munich", resolvedPlaces[2].formatted(AppLanguage.EN))
      server.takeRequest() // Photon reverse request for midpoint

      // 3. Single batched Open-Meteo request for those 3 points
      server.enqueue(
        MockResponse().setResponseCode(200).setBody(
          """
          [
            {"hourly":{"time":["2026-12-07T10:00"],"temperature_2m":[4.5],"precipitation":[0.0],"wind_speed_10m":[12.0],"weather_code":[0]}},
            {"hourly":{"time":["2026-12-07T12:00"],"temperature_2m":[3.2],"precipitation":[1.4],"wind_speed_10m":[22.0],"weather_code":[61]}},
            {"hourly":{"time":["2026-12-07T15:00"],"temperature_2m":[5.8],"precipitation":[0.0],"wind_speed_10m":[10.0],"weather_code":[2]}}
          ]
          """.trimIndent()
        )
      )

      val forecasts = client.fetchBatchedWeather(pts, AppLanguage.EN)
      assertEquals(3, forecasts.size)
      assertEquals("Clear/Sunny", forecasts[0].localizedCondition(AppLanguage.EN))
      assertEquals("Slight rain", forecasts[1].localizedCondition(AppLanguage.EN))
      assertEquals(Severity.BAD, forecasts[1].severity)
    } finally {
      server.shutdown()
    }
  }
}
