package de.osm.roadtripweather

import de.osm.roadtripweather.data.RoadTripApiClient
import de.osm.roadtripweather.domain.AppLanguage
import de.osm.roadtripweather.domain.DistanceUnit
import de.osm.roadtripweather.domain.DistanceUnitMode
import de.osm.roadtripweather.domain.EuropeanPlacesCatalog
import de.osm.roadtripweather.domain.GeocodedPlace
import de.osm.roadtripweather.domain.GeometryUtils
import de.osm.roadtripweather.domain.LatLon
import de.osm.roadtripweather.domain.RouteGeometry
import de.osm.roadtripweather.domain.RoadTypeProfile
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
import java.time.ZoneId
import java.time.ZonedDateTime

class RoadTripPlannerTest {

  private val berlinZone: ZoneId = ZoneId.of("Europe/Berlin")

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

    assertEquals(DistanceUnit.KM, DistanceUnitMode.fromLocale(java.util.Locale.GERMANY))
    assertEquals(DistanceUnit.MILES, DistanceUnitMode.fromLocale(java.util.Locale.US))
    assertEquals(DistanceUnit.MILES, DistanceUnitMode.fromLocale(java.util.Locale.UK))
    assertEquals("62.1 mi", FormattingUtils.formatKm(100.0, AppLanguage.EN, DistanceUnit.MILES))
    assertEquals("mi 62.1 of route", FormattingUtils.formatPopupRouteKm(100.0, AppLanguage.EN, DistanceUnit.MILES))
    assertEquals("Meile 62,1 der Strecke", FormattingUtils.formatPopupRouteKm(100.0, AppLanguage.DE, DistanceUnit.MILES))
  }

  @Test
  fun severityRules_matchPrototypeThresholdsExactly() {
    assertEquals(Severity.CAUTION, WeatherClassifier.evaluateSeverity(51, 0.4, 19.4))
    assertEquals(Severity.CAUTION, WeatherClassifier.evaluateSeverity(61, 0.4, 15.0))
    assertEquals(Severity.BAD, WeatherClassifier.evaluateSeverity(51, 0.6, 5.0))
    assertEquals(Severity.BAD, WeatherClassifier.evaluateSeverity(53, 0.0, 5.0))
    assertEquals(Severity.BAD, WeatherClassifier.evaluateSeverity(56, 0.0, 5.0))
    assertEquals(Severity.BAD, WeatherClassifier.evaluateSeverity(99, 0.0, 5.0))
    assertEquals(Severity.BAD, WeatherClassifier.evaluateSeverity(0, 0.51, 5.0))
    assertEquals(Severity.GOOD, WeatherClassifier.evaluateSeverity(0, 0.50, 30.0))

    for (cautionCode in listOf(1, 2, 3, 45, 48, 51, 61)) {
      assertEquals(Severity.CAUTION, WeatherClassifier.evaluateSeverity(cautionCode, 0.0, 10.0))
    }
    assertEquals(Severity.CAUTION, WeatherClassifier.evaluateSeverity(0, 0.0, 30.1))

    assertEquals(Severity.GOOD, WeatherClassifier.evaluateSeverity(0, 0.0, 12.0))
    assertEquals(Severity.GOOD, WeatherClassifier.evaluateSeverity(null, null, null))
  }

  @Test
  fun nearestEuropeanPlaceCatalog_resolvesCitiesAcrossEurope() {
    val centralParis = EuropeanPlacesCatalog.findNearest(LatLon(48.858, 2.350), AppLanguage.EN)
    assertEquals("Paris", centralParis.placeName)
    assertFalse(centralParis.isApproximate)

    val centralMilan = EuropeanPlacesCatalog.findNearest(LatLon(45.465, 9.190), AppLanguage.DE)
    assertEquals("Mailand", centralMilan.placeName)
    assertFalse(centralMilan.isApproximate)

    val ruralA9 = EuropeanPlacesCatalog.findNearest(LatLon(48.920, 11.430), AppLanguage.EN)
    assertEquals("Ingolstadt", ruralA9.placeName)
    assertTrue(ruralA9.isApproximate)
    assertEquals(
      "near Ingolstadt",
      EuropeanPlacesCatalog.formatPlaceWithProximity(ruralA9.placeName, ruralA9.isApproximate, AppLanguage.EN),
    )
    assertEquals(
      "bei Ingolstadt",
      EuropeanPlacesCatalog.formatPlaceWithProximity(ruralA9.placeName, ruralA9.isApproximate, AppLanguage.DE),
    )
  }

  @Test
  fun literalCoordinates_parsedAndValidatedCorrectly() {
    val berlin = GeometryUtils.parseLiteralCoordinates("52.52, 13.405")
    assertNotNull(berlin)
    assertEquals(52.52, berlin!!.lat, 1e-6)
    assertEquals(13.405, berlin.lon, 1e-6)

    assertNull(GeometryUtils.parseLiteralCoordinates("Champ de Mars 5, Paris"))
    assertNull(GeometryUtils.parseLiteralCoordinates("95.0, 13.4"))
  }

  @Test
  fun haversineAndEvenSampling_projectDistancesAndArrivalTimes() {
    val paris = LatLon(48.8566, 2.3522)
    val brussels = LatLon(50.8503, 4.3517)
    val amsterdam = LatLon(52.3676, 4.9041)

    val route = RouteGeometry(
      points = listOf(paris, brussels, amsterdam),
      totalDistanceMeters = 510_000.0,
      totalDurationSeconds = 5 * 3600.0,
      providerLabel = "OSRM",
    )
    val departure = ZonedDateTime.of(2026, 12, 7, 8, 0, 0, 0, berlinZone)
    val samples = GeometryUtils.sampleRouteEvenly(route, sampleCount = 6, departureTime = departure)

    assertEquals(6, samples.size)
    assertEquals(departure, samples[0].arrivalTime)
    assertEquals(departure.plusHours(3), samples[3].arrivalTime)
    assertEquals(departure.plusHours(5), samples[5].arrivalTime)
  }

  @Test
  fun apiClient_europeanGeocodingReversePlaceNamesAndUtcWeather() = runTest {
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

      // 1. Nominatim European street address (Paris) with countrycodes including fr, gb, de, etc.
      server.enqueue(
        MockResponse().setResponseCode(200).setBody(
          """
          [
            {
              "lat": "48.85661",
              "lon": "2.35222",
              "name": "",
              "display_name": "5, Avenue Anatole France, Paris, 75007, France",
              "address": {
                "house_number": "5",
                "road": "Avenue Anatole France",
                "postcode": "75007",
                "city": "Paris"
              }
            }
          ]
          """.trimIndent()
        )
      )

      val streetResolved = client.geocode("Avenue Anatole France 5, Paris", AppLanguage.EN)
      assertEquals("Avenue Anatole France 5, Paris", streetResolved.displayName)
      assertEquals(48.85661, streetResolved.location.lat, 1e-4)
      val nominatimReq = server.takeRequest()
      val countryCodes = nominatimReq.requestUrl?.queryParameter("countrycodes").orEmpty()
      assertTrue(countryCodes.contains("fr"))
      assertTrue(countryCodes.contains("de"))
      assertTrue(countryCodes.contains("gb"))

      // 2. Checkpoint place-name resolution (Start Paris, Midpoint Brussels via Photon Reverse, End Amsterdam)
      val t0 = ZonedDateTime.of(2026, 12, 7, 10, 20, 0, 0, berlinZone) // 09:20 UTC
      val pts = listOf(
        SampledRoutePoint(0, LatLon(48.8566, 2.3522), 0.0, 0.0, t0),
        SampledRoutePoint(1, LatLon(50.8503, 4.3517), 300.0, 0.5, t0.plusHours(3)), // 12:20 UTC
        SampledRoutePoint(2, LatLon(52.3676, 4.9041), 510.0, 1.0, t0.plusHours(5)), // 14:20 UTC
      )

      server.enqueue(
        MockResponse().setResponseCode(200).setBody(
          """
          {
            "features": [
              {
                "geometry": { "coordinates": [4.3517, 50.8503] },
                "properties": { "city": "Brussels", "countrycode": "BE" }
              }
            ]
          }
          """.trimIndent()
        )
      )

      val originPlace = GeocodedPlace("Start", "Avenue Anatole France 5, Paris", pts[0].location, "OSM")
      val destPlace = GeocodedPlace("End", "Dam 1, Amsterdam", pts[2].location, "OSM")
      val resolvedPlaces = client.resolveRoutePlaceNames(pts, originPlace, destPlace, AppLanguage.EN)

      assertEquals("Avenue Anatole France 5, Paris", resolvedPlaces[0].formatted(AppLanguage.EN))
      assertEquals("Brussels", resolvedPlaces[1].formatted(AppLanguage.EN))
      assertEquals("Dam 1, Amsterdam", resolvedPlaces[2].formatted(AppLanguage.EN))
      server.takeRequest()

      // 3. Single batched Open-Meteo request in GMT (UTC) matched against CET (UTC+1) arrival times
      server.enqueue(
        MockResponse().setResponseCode(200).setBody(
          """
          [
            {"hourly":{"time":["2026-12-07T09:00","2026-12-07T10:00"],"temperature_2m":[4.5,5.0],"precipitation":[0.0,0.0],"wind_speed_10m":[12.0,14.0],"weather_code":[0,1]}},
            {"hourly":{"time":["2026-12-07T12:00","2026-12-07T13:00"],"temperature_2m":[3.2,3.5],"precipitation":[1.4,0.2],"wind_speed_10m":[22.0,18.0],"weather_code":[61,3]}},
            {"hourly":{"time":["2026-12-07T14:00","2026-12-07T15:00"],"temperature_2m":[5.8,6.0],"precipitation":[0.0,0.0],"wind_speed_10m":[10.0,9.0],"weather_code":[2,0]}}
          ]
          """.trimIndent()
        )
      )

      val forecasts = client.fetchBatchedWeather(pts, AppLanguage.EN)
      val weatherReq = server.takeRequest()
      assertEquals("GMT", weatherReq.requestUrl?.queryParameter("timezone"))

      assertEquals(3, forecasts.size)
      assertEquals("Clear/Sunny", forecasts[0].localizedCondition(AppLanguage.EN))
      assertEquals("Slight rain", forecasts[1].localizedCondition(AppLanguage.EN))
      assertEquals(Severity.BAD, forecasts[1].severity)
      assertEquals("Partly cloudy", forecasts[2].localizedCondition(AppLanguage.EN))
    } finally {
      server.shutdown()
    }
  }

  // --- Road types & average speeds ---

  private val roadTypeDefaults = de.osm.roadtripweather.domain.RoadType.defaultProfile()

  @Test
  fun roadTypeCodec_jsonRoundTrip_preservesProfile() {
    val encoded = de.osm.roadtripweather.domain.RoadTypeCodec.encode(roadTypeDefaults)
    val decoded = de.osm.roadtripweather.domain.RoadTypeCodec.decode(encoded)

    assertEquals(roadTypeDefaults, decoded)
    // Invalid JSON decodes to null so the store can fall back to the default profile
    assertNull(de.osm.roadtripweather.domain.RoadTypeCodec.decode("not json"))
    // Unknown fields (from newer app versions) are ignored
    val withExtra = """[{"id":"x","nameDe":"A","nameEn":"A","averageSpeedKmh":80.0,
      "minSpeedKmh":50.0,"futureField":1}]"""
    assertEquals(1, de.osm.roadtripweather.domain.RoadTypeCodec.decode(withExtra)?.size)
  }

  @Test
  fun roadTypeClassification_matchesByMinSpeedDescending() {
    // 120 km/h segment → Autobahn (min 100)
    assertEquals("autobahn", RoadTypeProfile.classifySpeed(120.0, roadTypeDefaults)?.id)
    // 75 km/h segment → Landstraße (min 50)
    assertEquals("landstrasse", RoadTypeProfile.classifySpeed(75.0, roadTypeDefaults)?.id)
    // 30 km/h segment → falls through to the lowest threshold (Innerorts, min 0)
    assertEquals("innerorts", RoadTypeProfile.classifySpeed(30.0, roadTypeDefaults)?.id)
    // Exactly at the boundary belongs to the higher type
    assertEquals("autobahn", RoadTypeProfile.classifySpeed(100.0, roadTypeDefaults)?.id)
    // Empty profile → no classification (router-duration fallback)
    assertNull(RoadTypeProfile.classifySpeed(120.0, emptyList()))
  }

  @Test
  fun segmentDurations_useEditableAverageSpeeds() {
    // Two straight segments along the equator, ~100 km each
    val points = listOf(
      LatLon(0.0, 0.0),
      LatLon(0.0, 0.8993204),
      LatLon(0.0, 1.7986408),
    )
    val segmentMeters = GeometryUtils.haversineMeters(points[0], points[1])
    val route = RouteGeometry(
      points = points,
      totalDistanceMeters = 200_000.0,
      totalDurationSeconds = 3 * 3600.0,
      providerLabel = "OSRM (OpenStreetMap)",
      segmentSpeedsKmh = listOf(120.0, 30.0), // OSRM router speeds: Autobahn, City
    )

    val durations = RoadTypeProfile.segmentDurationsSeconds(route, roadTypeDefaults)
    assertNotNull(durations)
    // Segment 1: ~100 km at user's Autobahn average 110 km/h
    assertEquals(segmentMeters / (110.0 / 3.6), durations!![0], 0.5)
    // Segment 2: ~100 km at user's City average 35 km/h
    assertEquals(segmentMeters / (35.0 / 3.6), durations[1], 0.5)

    // No segment speeds (e.g. Google routing) → fallback (null)
    assertNull(
      RoadTypeProfile.segmentDurationsSeconds(
        route.copy(segmentSpeedsKmh = null),
        roadTypeDefaults,
      )
    )
    // Empty profile → fallback (null)
    assertNull(RoadTypeProfile.segmentDurationsSeconds(route, emptyList()))
    // Mismatched segment count → fallback (null)
    assertNull(
      RoadTypeProfile.segmentDurationsSeconds(
        route.copy(segmentSpeedsKmh = listOf(120.0)),
        roadTypeDefaults,
      )
    )
  }

  @Test
  fun sampleRouteEvenly_usesRoadTypeSpeedsForArrivalTimes() {
    val departure = ZonedDateTime.of(2026, 12, 7, 9, 0, 0, 0, berlinZone)
    val points = listOf(
      LatLon(0.0, 0.0),
      LatLon(0.0, 0.8993204),
      LatLon(0.0, 1.7986408),
    )
    val segmentMeters = GeometryUtils.haversineMeters(points[0], points[1])
    val route = RouteGeometry(
      points = points,
      totalDistanceMeters = 200_000.0,
      totalDurationSeconds = 3 * 3600.0, // router estimate, ignored when profile applies
      providerLabel = "OSRM (OpenStreetMap)",
      segmentSpeedsKmh = listOf(120.0, 30.0),
    )

    val samples = GeometryUtils.sampleRouteEvenly(
      route = route,
      sampleCount = 3,
      departureTime = departure,
      roadTypes = roadTypeDefaults,
    )

    // Midpoint arrives after the first segment: ~100 km at 110 km/h
    val expectedMidpointSeconds = Math.round(segmentMeters / (110.0 / 3.6))
    assertEquals(
      departure.plusSeconds(expectedMidpointSeconds).toInstant(),
      samples[1].arrivalTime.toInstant(),
    )
    // End arrives after both segments (implementation rounds the summed seconds)
    val expectedEndSeconds = Math.round(
      segmentMeters / (110.0 / 3.6) + segmentMeters / (35.0 / 3.6)
    )
    assertEquals(
      departure.plusSeconds(expectedEndSeconds).toInstant(),
      samples[2].arrivalTime.toInstant(),
    )
    // Start is the departure time
    assertEquals(departure.toInstant(), samples[0].arrivalTime.toInstant())
  }

  @Test
  fun sampleRouteEvenly_fallsBackToRouterDurationWithoutRoadTypes() {
    val departure = ZonedDateTime.of(2026, 12, 7, 9, 0, 0, 0, berlinZone)
    val points = listOf(
      LatLon(0.0, 0.0),
      LatLon(0.0, 0.8993204),
      LatLon(0.0, 1.7986408),
    )
    val route = RouteGeometry(
      points = points,
      totalDistanceMeters = 200_000.0,
      totalDurationSeconds = 3 * 3600.0,
      providerLabel = "OSRM (OpenStreetMap)",
      segmentSpeedsKmh = listOf(120.0, 30.0),
    )

    val samples = GeometryUtils.sampleRouteEvenly(
      route = route,
      sampleCount = 3,
      departureTime = departure,
      roadTypes = emptyList(), // profile deleted → proportional router duration
    )

    assertEquals(departure.plusSeconds(5400L).toInstant(), samples[1].arrivalTime.toInstant())
    assertEquals(departure.plusSeconds(3 * 3600L).toInstant(), samples[2].arrivalTime.toInstant())
  }
}
