package de.osm.roadtripweather

import de.osm.roadtripweather.data.RoadTripApiClient
import de.osm.roadtripweather.data.RoadTripPlannerRepository
import de.osm.roadtripweather.domain.AppLanguage
import de.osm.roadtripweather.domain.DistanceUnit
import de.osm.roadtripweather.domain.DistanceUnitMode
import de.osm.roadtripweather.domain.EuropeanPlacesCatalog
import de.osm.roadtripweather.domain.GeocodedPlace
import de.osm.roadtripweather.domain.GeometryUtils
import de.osm.roadtripweather.domain.GoogleMapsLinkDecoder
import de.osm.roadtripweather.domain.LatLon
import de.osm.roadtripweather.domain.PointWeatherForecast
import de.osm.roadtripweather.domain.ResolvedPlaceLabel
import de.osm.roadtripweather.domain.RouteGeometry
import de.osm.roadtripweather.domain.RouteWeatherStop
import de.osm.roadtripweather.domain.RoutingMode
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

    for (goodCloudCode in listOf(0, 1, 2, 3)) {
      assertEquals(Severity.GOOD, WeatherClassifier.evaluateSeverity(goodCloudCode, 0.0, 15.0))
    }
    for (cautionCode in listOf(45, 48, 51, 61)) {
      assertEquals(Severity.CAUTION, WeatherClassifier.evaluateSeverity(cautionCode, 0.0, 10.0))
    }
    assertEquals(Severity.CAUTION, WeatherClassifier.evaluateSeverity(3, 0.0, 30.1))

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

  @Test
  fun coloredRouteSegments_assignWorstEndpointSeverityAndPreserveOrder() {
    val route = RouteGeometry(
      points = listOf(
        LatLon(48.85, 2.35),
        LatLon(49.50, 2.60),
        LatLon(50.62, 3.05),
        LatLon(51.50, 4.00),
        LatLon(52.37, 4.89),
      ),
      totalDistanceMeters = 500_000.0,
      totalDurationSeconds = 18_000.0,
      providerLabel = "OSRM",
    )
    val t0 = ZonedDateTime.of(2026, 12, 11, 10, 0, 0, 0, ZoneId.of("Europe/Berlin"))
    val sampled = GeometryUtils.sampleRouteEvenly(route, sampleCount = 3, departureTime = t0)
    val severities = listOf(Severity.GOOD, Severity.CAUTION, Severity.BAD)
    val stops = sampled.mapIndexed { idx, pt ->
      RouteWeatherStop(
        point = pt,
        place = ResolvedPlaceLabel("Stop $idx", isApproximate = false),
        weather = PointWeatherForecast(
          weatherCode = 0,
          conditionDescription = "Test",
          temperatureC = 10.0,
          precipitationMm = 0.0,
          windSpeedKmh = 10.0,
          matchedSlotTime = pt.arrivalTime,
          isOutOfRange = false,
          severity = severities[idx],
        ),
      )
    }

    val segments = GeometryUtils.buildColoredRouteSegments(route.points, stops)
    assertEquals(2, segments.size)
    assertEquals(Severity.CAUTION, segments[0].severity)
    assertEquals(Severity.BAD, segments[1].severity)
    assertEquals(stops[0].point.location, segments[0].points.first())
    assertEquals(stops[1].point.location, segments[0].points.last())
    assertEquals(stops[1].point.location, segments[1].points.first())
    assertEquals(stops[2].point.location, segments[1].points.last())
  }

  @Test
  fun repository_cachesRouteAndRefreshesWeatherOnlyAfterThirtyMinutes() = runTest {
    val server = MockWebServer()
    var routeCalls = 0
    var reverseCalls = 0
    var weatherCalls = 0
    server.dispatcher = object : okhttp3.mockwebserver.Dispatcher() {
      override fun dispatch(request: okhttp3.mockwebserver.RecordedRequest): MockResponse {
        val path = request.path.orEmpty()
        return when {
          path.contains("/route/v1/") -> {
            routeCalls++
            MockResponse().setResponseCode(200).setBody(
              """
              {
                "code": "Ok",
                "routes": [
                  {
                    "distance": 500000.0,
                    "duration": 18000.0,
                    "geometry": {
                      "type": "LineString",
                      "coordinates": [[2.3522, 48.8566], [4.3517, 50.8503], [4.9041, 52.3676]]
                    }
                  }
                ]
              }
              """.trimIndent()
            )
          }
          path.contains("/reverse") -> {
            reverseCalls++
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
          }
          path.contains("/v1/forecast") -> {
            weatherCalls++
            val temp = if (weatherCalls == 1) 5.0 else 9.0
            MockResponse().setResponseCode(200).setBody(
              """
              [
                {"hourly":{"time":["2026-12-07T09:00","2026-12-07T10:00"],"temperature_2m":[$temp,$temp],"precipitation":[0.0,0.0],"wind_speed_10m":[10.0,10.0],"weather_code":[0,0]}},
                {"hourly":{"time":["2026-12-07T12:00","2026-12-07T13:00"],"temperature_2m":[$temp,$temp],"precipitation":[0.0,0.0],"wind_speed_10m":[10.0,10.0],"weather_code":[1,1]}},
                {"hourly":{"time":["2026-12-07T14:00","2026-12-07T15:00"],"temperature_2m":[$temp,$temp],"precipitation":[0.0,0.0],"wind_speed_10m":[10.0,10.0],"weather_code":[2,2]}}
              ]
              """.trimIndent()
            )
          }
          else -> MockResponse().setResponseCode(404)
        }
      }
    }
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
      var nowMs = 1_000_000L
      val repo = RoadTripPlannerRepository(apiClient = client, clockMs = { nowMs })
      val origin = GeocodedPlace("Paris", "Paris", LatLon(48.8566, 2.3522), "OSM")
      val dest = GeocodedPlace("Amsterdam", "Amsterdam", LatLon(52.3676, 4.9041), "OSM")
      val t0 = ZonedDateTime.of(2026, 12, 7, 10, 20, 0, 0, berlinZone)

      // 1. Initial call computes route, resolves places, and fetches weather
      val plan1 = repo.buildTripWeatherPlan(
        originInput = "Paris",
        destinationInput = "Amsterdam",
        preResolvedOrigin = origin,
        preResolvedDestination = dest,
        departureTime = t0,
        sampleCount = 3,
        routingMode = RoutingMode.OSRM,
        language = AppLanguage.EN,
      )
      assertEquals(1, routeCalls)
      assertEquals(1, reverseCalls)
      assertEquals(1, weatherCalls)
      assertEquals(5.0, plan1.stops.first().weather.temperatureC!!, 0.01)

      // 2. Within 30 minutes (10 min later): full cache hit, zero HTTP calls
      nowMs += 10L * 60L * 1000L
      val plan2 = repo.buildTripWeatherPlan(
        originInput = "Paris",
        destinationInput = "Amsterdam",
        preResolvedOrigin = origin,
        preResolvedDestination = dest,
        departureTime = t0,
        sampleCount = 3,
        routingMode = RoutingMode.OSRM,
        language = AppLanguage.EN,
      )
      assertEquals(1, routeCalls)
      assertEquals(1, reverseCalls)
      assertEquals(1, weatherCalls)
      assertEquals(5.0, plan2.stops.first().weather.temperatureC!!, 0.01)

      // 3. After > 30 minutes (31 min after initial): route & places cached, only weather refreshed
      nowMs += 21L * 60L * 1000L
      val plan3 = repo.buildTripWeatherPlan(
        originInput = "Paris",
        destinationInput = "Amsterdam",
        preResolvedOrigin = origin,
        preResolvedDestination = dest,
        departureTime = t0,
        sampleCount = 3,
        routingMode = RoutingMode.OSRM,
        language = AppLanguage.EN,
      )
      assertEquals(1, routeCalls)
      assertEquals(1, reverseCalls)
      assertEquals(2, weatherCalls)
      assertEquals(9.0, plan3.stops.first().weather.temperatureC!!, 0.01)
    } finally {
      server.shutdown()
    }
  }

  @Test
  fun googleMapsLinkDecoder_decodesGeoUrisFullUrlsAndShortLinks() {
    val geoUri = GoogleMapsLinkDecoder.parse("geo:48.137154,11.576124?q=Marienplatz+Munich")
    val geoCoords = requireNotNull(geoUri.coordinates)
    assertEquals(48.137154, geoCoords.lat, 1e-5)
    assertEquals(11.576124, geoCoords.lon, 1e-5)
    assertEquals("Marienplatz Munich", geoUri.placeNameOrQuery)
    assertNull(geoUri.shortUrlToExpand)

    val geoZero = GoogleMapsLinkDecoder.parse("geo:0,0?q=48.1371,11.5761(Marienplatz)")
    assertEquals(48.1371, requireNotNull(geoZero.coordinates).lat, 1e-4)
    assertEquals("Marienplatz", geoZero.placeNameOrQuery)

    val fullUrl = GoogleMapsLinkDecoder.parse(
      "https://www.google.com/maps/place/Neuschwanstein+Castle/@47.5500,10.7400,15z/data=!3m1!4b1!4m6!3d47.557574!4d10.7498004"
    )
    val fullCoords = requireNotNull(fullUrl.coordinates)
    assertEquals(47.557574, fullCoords.lat, 1e-5)
    assertEquals(10.7498004, fullCoords.lon, 1e-5)
    assertEquals("Neuschwanstein Castle", fullUrl.placeNameOrQuery)

    val shortShare = GoogleMapsLinkDecoder.parse(
      "Brandenburg Gate\nhttps://maps.app.goo.gl/AbCdEf12345"
    )
    assertEquals("https://maps.app.goo.gl/AbCdEf12345", shortShare.shortUrlToExpand)
    assertEquals("Brandenburg Gate", shortShare.placeNameOrQuery)
    assertNull(shortShare.coordinates)
  }

  @Test
  fun repository_resolveSharedDestination_expandsRedirectAndReverseGeocodes() = runTest {
    val server = MockWebServer()
    server.dispatcher = object : okhttp3.mockwebserver.Dispatcher() {
      override fun dispatch(request: okhttp3.mockwebserver.RecordedRequest): MockResponse {
        val path = request.path.orEmpty()
        return when {
          path == "/short" -> MockResponse()
            .setResponseCode(302)
            .addHeader("Location", "/maps/place/Heidelberg+Castle/@49.4106,8.7153,16z")
          path.startsWith("/maps/place/") -> MockResponse().setResponseCode(200).setBody("ok")
          path.contains("/reverse") -> MockResponse().setResponseCode(200).setBody(
            """
            {
              "features": [
                {
                  "geometry": { "coordinates": [8.7153, 49.4106] },
                  "properties": { "city": "Heidelberg", "countrycode": "DE" }
                }
              ]
            }
            """.trimIndent()
          )
          else -> MockResponse().setResponseCode(404)
        }
      }
    }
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
      val repo = RoadTripPlannerRepository(apiClient = client)

      // 1. Direct coordinate URL without label -> reverse-geocodes via Photon
      val resolvedNoLabel = repo.resolveSharedDestination(
        rawText = "https://www.google.com/maps/@49.4106,8.7153,15z",
        language = AppLanguage.EN,
      )
      assertNotNull(resolvedNoLabel)
      assertEquals("Heidelberg", resolvedNoLabel!!.inputText)
      assertEquals(49.4106, resolvedNoLabel.resolvedPlace!!.location.lat, 1e-4)

      // 2. HTTP 302 redirect expansion against MockWebServer /short endpoint
      val expandedUrl = client.resolveRedirectUrl("$baseUrl/short")
      assertTrue(expandedUrl.contains("/maps/place/Heidelberg+Castle/@49.4106,8.7153,16z"))
      val decodedExpanded = GoogleMapsLinkDecoder.parse(expandedUrl)
      assertEquals("Heidelberg Castle", decodedExpanded.placeNameOrQuery)
      assertEquals(49.4106, requireNotNull(decodedExpanded.coordinates).lat, 1e-4)

      val resolvedWithLabel = repo.resolveSharedDestination(
        rawText = "Heidelberg Castle\n$expandedUrl",
        language = AppLanguage.EN,
      )
      assertNotNull(resolvedWithLabel)
      assertEquals("Heidelberg Castle", resolvedWithLabel!!.inputText)
      assertEquals(49.4106, resolvedWithLabel.resolvedPlace!!.location.lat, 1e-4)
    } finally {
      server.shutdown()
    }
  }
}
