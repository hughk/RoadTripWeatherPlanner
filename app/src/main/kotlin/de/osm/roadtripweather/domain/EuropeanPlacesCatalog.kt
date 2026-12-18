package de.osm.roadtripweather.domain

/**
 * Offline reference catalog of major cities and regional hubs across Europe.
 * Guarantees a meaningful nearest-place label ("near X" / "bei X") even when an intermediate
 * highway point is in a rural area or when network reverse-geocoding is unavailable.
 */
object EuropeanPlacesCatalog {

  data class ReferencePlace(
    val nameDe: String,
    val nameEn: String,
    val location: LatLon,
  ) {
    fun name(language: AppLanguage): String =
      if (language == AppLanguage.DE) nameDe else nameEn
  }

  data class NearestMatch(
    val placeName: String,
    val isApproximate: Boolean,
    val distanceKm: Double,
  )

  private val PLACES: List<ReferencePlace> = listOf(
    // Germany
    ReferencePlace("Berlin", "Berlin", LatLon(52.5200, 13.4050)),
    ReferencePlace("Hamburg", "Hamburg", LatLon(53.5511, 9.9937)),
    ReferencePlace("München", "Munich", LatLon(48.1351, 11.5820)),
    ReferencePlace("Köln", "Cologne", LatLon(50.9375, 6.9603)),
    ReferencePlace("Frankfurt am Main", "Frankfurt", LatLon(50.1109, 8.6821)),
    ReferencePlace("Stuttgart", "Stuttgart", LatLon(48.7758, 9.1829)),
    ReferencePlace("Düsseldorf", "Düsseldorf", LatLon(51.2277, 6.7735)),
    ReferencePlace("Leipzig", "Leipzig", LatLon(51.3397, 12.3731)),
    ReferencePlace("Dortmund", "Dortmund", LatLon(51.5136, 7.4653)),
    ReferencePlace("Essen", "Essen", LatLon(51.4556, 7.0116)),
    ReferencePlace("Bremen", "Bremen", LatLon(53.0793, 8.8017)),
    ReferencePlace("Dresden", "Dresden", LatLon(51.0504, 13.7373)),
    ReferencePlace("Hannover", "Hanover", LatLon(52.3759, 9.7320)),
    ReferencePlace("Nürnberg", "Nuremberg", LatLon(49.4521, 11.0767)),
    ReferencePlace("Bielefeld", "Bielefeld", LatLon(52.0302, 8.5325)),
    ReferencePlace("Bonn", "Bonn", LatLon(50.7374, 7.0982)),
    ReferencePlace("Münster", "Münster", LatLon(51.9607, 7.6261)),
    ReferencePlace("Mannheim", "Mannheim", LatLon(49.4875, 8.4660)),
    ReferencePlace("Karlsruhe", "Karlsruhe", LatLon(49.0069, 8.4037)),
    ReferencePlace("Augsburg", "Augsburg", LatLon(48.3705, 10.8978)),
    ReferencePlace("Aachen", "Aachen", LatLon(50.7753, 6.0839)),
    ReferencePlace("Braunschweig", "Brunswick", LatLon(52.2689, 10.5268)),
    ReferencePlace("Kiel", "Kiel", LatLon(54.3233, 10.1228)),
    ReferencePlace("Chemnitz", "Chemnitz", LatLon(50.8278, 12.9214)),
    ReferencePlace("Magdeburg", "Magdeburg", LatLon(52.1205, 11.6276)),
    ReferencePlace("Freiburg im Breisgau", "Freiburg", LatLon(47.9990, 7.8421)),
    ReferencePlace("Lübeck", "Lübeck", LatLon(53.8655, 10.6866)),
    ReferencePlace("Erfurt", "Erfurt", LatLon(50.9848, 11.0299)),
    ReferencePlace("Rostock", "Rostock", LatLon(54.0924, 12.0991)),
    ReferencePlace("Kassel", "Kassel", LatLon(51.3127, 9.4797)),
    ReferencePlace("Potsdam", "Potsdam", LatLon(52.3906, 13.0645)),
    ReferencePlace("Saarbrücken", "Saarbrücken", LatLon(49.2402, 6.9969)),
    ReferencePlace("Oldenburg", "Oldenburg", LatLon(53.1435, 8.2146)),
    ReferencePlace("Osnabrück", "Osnabrück", LatLon(52.2799, 8.0472)),
    ReferencePlace("Regensburg", "Regensburg", LatLon(49.0134, 12.1016)),
    ReferencePlace("Ingolstadt", "Ingolstadt", LatLon(48.7665, 11.4257)),
    ReferencePlace("Würzburg", "Würzburg", LatLon(49.7913, 9.9534)),
    ReferencePlace("Ulm", "Ulm", LatLon(48.4011, 9.9876)),
    ReferencePlace("Göttingen", "Göttingen", LatLon(51.5413, 9.9158)),
    ReferencePlace("Koblenz", "Koblenz", LatLon(50.3569, 7.5890)),
    ReferencePlace("Trier", "Trier", LatLon(49.7499, 6.6371)),
    ReferencePlace("Cottbus", "Cottbus", LatLon(51.7563, 14.3329)),
    ReferencePlace("Bayreuth", "Bayreuth", LatLon(49.9456, 11.5713)),
    ReferencePlace("Passau", "Passau", LatLon(48.5667, 13.4319)),
    ReferencePlace("Fulda", "Fulda", LatLon(50.5558, 9.6808)),
    ReferencePlace("Lutherstadt Wittenberg", "Wittenberg", LatLon(51.8667, 12.6465)),
    ReferencePlace("Flensburg", "Flensburg", LatLon(54.7937, 9.4469)),
    ReferencePlace("Konstanz", "Constance", LatLon(47.6779, 9.1732)),
    ReferencePlace("Garmisch-Partenkirchen", "Garmisch-Partenkirchen", LatLon(47.4917, 11.0955)),

    // UK & Ireland
    ReferencePlace("London", "London", LatLon(51.5074, -0.1278)),
    ReferencePlace("Birmingham", "Birmingham", LatLon(52.4862, -1.8904)),
    ReferencePlace("Manchester", "Manchester", LatLon(53.4808, -2.2426)),
    ReferencePlace("Leeds", "Leeds", LatLon(53.8008, -1.5491)),
    ReferencePlace("Liverpool", "Liverpool", LatLon(53.4084, -2.9916)),
    ReferencePlace("Bristol", "Bristol", LatLon(51.4545, -2.5879)),
    ReferencePlace("Newcastle upon Tyne", "Newcastle", LatLon(54.9783, -1.6178)),
    ReferencePlace("Edinburgh", "Edinburgh", LatLon(55.9533, -3.1883)),
    ReferencePlace("Glasgow", "Glasgow", LatLon(55.8642, -4.2518)),
    ReferencePlace("Aberdeen", "Aberdeen", LatLon(57.1497, -2.0943)),
    ReferencePlace("Cardiff", "Cardiff", LatLon(51.4816, -3.1791)),
    ReferencePlace("Belfast", "Belfast", LatLon(54.5973, -5.9301)),
    ReferencePlace("Dublin", "Dublin", LatLon(53.3498, -6.2603)),
    ReferencePlace("Cork", "Cork", LatLon(51.8985, -8.4756)),
    ReferencePlace("Galway", "Galway", LatLon(53.2707, -9.0568)),

    // France & Benelux
    ReferencePlace("Paris", "Paris", LatLon(48.8566, 2.3522)),
    ReferencePlace("Lyon", "Lyon", LatLon(45.7640, 4.8357)),
    ReferencePlace("Marseille", "Marseille", LatLon(43.2965, 5.3698)),
    ReferencePlace("Toulouse", "Toulouse", LatLon(43.6047, 1.4442)),
    ReferencePlace("Nice", "Nice", LatLon(43.7102, 7.2620)),
    ReferencePlace("Nantes", "Nantes", LatLon(47.2184, -1.5536)),
    ReferencePlace("Straßburg", "Strasbourg", LatLon(48.5734, 7.7521)),
    ReferencePlace("Bordeaux", "Bordeaux", LatLon(44.8378, -0.5792)),
    ReferencePlace("Lille", "Lille", LatLon(50.6292, 3.0573)),
    ReferencePlace("Rennes", "Rennes", LatLon(48.1173, -1.6778)),
    ReferencePlace("Reims", "Reims", LatLon(49.2583, 4.0317)),
    ReferencePlace("Dijon", "Dijon", LatLon(47.3220, 5.0415)),
    ReferencePlace("Montpellier", "Montpellier", LatLon(43.6108, 3.8767)),
    ReferencePlace("Calais", "Calais", LatLon(50.9513, 1.8587)),
    ReferencePlace("Amsterdam", "Amsterdam", LatLon(52.3676, 4.9041)),
    ReferencePlace("Rotterdam", "Rotterdam", LatLon(51.9244, 4.4777)),
    ReferencePlace("Utrecht", "Utrecht", LatLon(52.0907, 5.1214)),
    ReferencePlace("Eindhoven", "Eindhoven", LatLon(51.4416, 5.4697)),
    ReferencePlace("Groningen", "Groningen", LatLon(53.2194, 6.5665)),
    ReferencePlace("Brüssel", "Brussels", LatLon(50.8503, 4.3517)),
    ReferencePlace("Antwerpen", "Antwerp", LatLon(51.2194, 4.4025)),
    ReferencePlace("Gent", "Ghent", LatLon(51.0543, 3.7174)),
    ReferencePlace("Lüttich", "Liège", LatLon(50.6326, 5.5797)),
    ReferencePlace("Luxemburg", "Luxembourg", LatLon(49.6116, 6.1319)),

    // Spain & Portugal
    ReferencePlace("Madrid", "Madrid", LatLon(40.4168, -3.7038)),
    ReferencePlace("Barcelona", "Barcelona", LatLon(41.3874, 2.1686)),
    ReferencePlace("Valencia", "Valencia", LatLon(39.4699, -0.3763)),
    ReferencePlace("Sevilla", "Seville", LatLon(37.3891, -5.9845)),
    ReferencePlace("Zaragoza", "Zaragoza", LatLon(41.6488, -0.8891)),
    ReferencePlace("Málaga", "Málaga", LatLon(36.7213, -4.4214)),
    ReferencePlace("Bilbao", "Bilbao", LatLon(43.2630, -2.9350)),
    ReferencePlace("A Coruña", "A Coruña", LatLon(43.3623, -8.4115)),
    ReferencePlace("Lissabon", "Lisbon", LatLon(38.7223, -9.1393)),
    ReferencePlace("Porto", "Porto", LatLon(41.1579, -8.6291)),
    ReferencePlace("Faro", "Faro", LatLon(37.0194, -7.9304)),

    // Switzerland, Austria & Italy
    ReferencePlace("Zürich", "Zurich", LatLon(47.3769, 8.5417)),
    ReferencePlace("Genf", "Geneva", LatLon(46.2044, 6.1432)),
    ReferencePlace("Basel", "Basel", LatLon(47.5596, 7.5886)),
    ReferencePlace("Bern", "Bern", LatLon(46.9480, 7.4474)),
    ReferencePlace("Lugano", "Lugano", LatLon(46.0037, 8.9511)),
    ReferencePlace("Wien", "Vienna", LatLon(48.2082, 16.3738)),
    ReferencePlace("Graz", "Graz", LatLon(47.0707, 15.4395)),
    ReferencePlace("Linz", "Linz", LatLon(48.3069, 14.2858)),
    ReferencePlace("Salzburg", "Salzburg", LatLon(47.8095, 13.0550)),
    ReferencePlace("Innsbruck", "Innsbruck", LatLon(47.2692, 11.4041)),
    ReferencePlace("Mailand", "Milan", LatLon(45.4642, 9.1900)),
    ReferencePlace("Rom", "Rome", LatLon(41.9028, 12.4964)),
    ReferencePlace("Turin", "Turin", LatLon(45.0703, 7.6869)),
    ReferencePlace("Venedig", "Venice", LatLon(45.4408, 12.3155)),
    ReferencePlace("Verona", "Verona", LatLon(45.4384, 10.9916)),
    ReferencePlace("Bologna", "Bologna", LatLon(44.4949, 11.3426)),
    ReferencePlace("Florenz", "Florence", LatLon(43.7696, 11.2558)),
    ReferencePlace("Neapel", "Naples", LatLon(40.8518, 14.2681)),
    ReferencePlace("Bari", "Bari", LatLon(41.1171, 16.8719)),
    ReferencePlace("Bozen", "Bolzano", LatLon(46.4983, 11.3548)),

    // Nordics
    ReferencePlace("Kopenhagen", "Copenhagen", LatLon(55.6761, 12.5683)),
    ReferencePlace("Aarhus", "Aarhus", LatLon(56.1629, 10.2039)),
    ReferencePlace("Oslo", "Oslo", LatLon(59.9139, 10.7522)),
    ReferencePlace("Bergen", "Bergen", LatLon(60.3913, 5.3221)),
    ReferencePlace("Trondheim", "Trondheim", LatLon(63.4305, 10.3951)),
    ReferencePlace("Stockholm", "Stockholm", LatLon(59.3293, 18.0686)),
    ReferencePlace("Göteborg", "Gothenburg", LatLon(57.7089, 11.9746)),
    ReferencePlace("Malmö", "Malmö", LatLon(55.6050, 13.0038)),
    ReferencePlace("Helsinki", "Helsinki", LatLon(60.1699, 24.9384)),
    ReferencePlace("Tampere", "Tampere", LatLon(61.4978, 23.7610)),
    ReferencePlace("Oulu", "Oulu", LatLon(65.0121, 25.4651)),

    // Central & Eastern Europe & Baltics
    ReferencePlace("Prag", "Prague", LatLon(50.0755, 14.4378)),
    ReferencePlace("Brünn", "Brno", LatLon(49.1951, 16.6068)),
    ReferencePlace("Pilsen", "Plzeň", LatLon(49.7384, 13.3736)),
    ReferencePlace("Warschau", "Warsaw", LatLon(52.2297, 21.0122)),
    ReferencePlace("Krakau", "Kraków", LatLon(50.0647, 19.9450)),
    ReferencePlace("Breslau", "Wrocław", LatLon(51.1079, 17.0385)),
    ReferencePlace("Posen", "Poznań", LatLon(52.4064, 16.9252)),
    ReferencePlace("Danzig", "Gdańsk", LatLon(54.3520, 18.6466)),
    ReferencePlace("Stettin", "Szczecin", LatLon(53.4285, 14.5528)),
    ReferencePlace("Bratislava", "Bratislava", LatLon(48.1486, 17.1077)),
    ReferencePlace("Budapest", "Budapest", LatLon(47.4979, 19.0402)),
    ReferencePlace("Debrecen", "Debrecen", LatLon(47.5316, 21.6273)),
    ReferencePlace("Vilnius", "Vilnius", LatLon(54.6872, 25.2797)),
    ReferencePlace("Riga", "Riga", LatLon(56.9496, 24.1052)),
    ReferencePlace("Tallinn", "Tallinn", LatLon(59.4370, 24.7536)),

    // Balkans, Greece & Southeastern Europe
    ReferencePlace("Ljubljana", "Ljubljana", LatLon(46.0569, 14.5058)),
    ReferencePlace("Zagreb", "Zagreb", LatLon(45.8150, 15.9819)),
    ReferencePlace("Split", "Split", LatLon(43.5081, 16.4402)),
    ReferencePlace("Belgrad", "Belgrade", LatLon(44.7866, 20.4489)),
    ReferencePlace("Sarajevo", "Sarajevo", LatLon(43.8563, 18.4131)),
    ReferencePlace("Bukarest", "Bucharest", LatLon(44.4268, 26.1025)),
    ReferencePlace("Cluj-Napoca", "Cluj-Napoca", LatLon(46.7712, 23.6236)),
    ReferencePlace("Sofia", "Sofia", LatLon(42.6977, 23.3219)),
    ReferencePlace("Thessaloniki", "Thessaloniki", LatLon(40.6401, 22.9444)),
    ReferencePlace("Athen", "Athens", LatLon(37.9838, 23.7275)),
  )

  fun findNearest(point: LatLon, language: AppLanguage = AppLanguage.DE): NearestMatch {
    var bestPlace = PLACES.first()
    var bestMeters = Double.MAX_VALUE
    for (candidate in PLACES) {
      val d = GeometryUtils.haversineMeters(point, candidate.location)
      if (d < bestMeters) {
        bestMeters = d
        bestPlace = candidate
      }
    }
    val distKm = bestMeters / 1000.0
    return NearestMatch(
      placeName = bestPlace.name(language),
      isApproximate = distKm > 6.0,
      distanceKm = distKm,
    )
  }

  data class DynamicCityPreset(
    val originCity: String,
    val destinationCity: String,
    val originLocation: LatLon,
    val destinationLocation: LatLon,
  ) {
    fun label(): String = "$originCity → $destinationCity"
  }

  /**
   * Builds quick route presets starting from the closest major European city to [anchor],
   * targeting 4–5 major cities that are 2+ hours away (~180–750 km Haversine distance).
   */
  fun buildPresetsNear(
    anchor: LatLon,
    language: AppLanguage,
    maxPresets: Int = 5,
  ): List<DynamicCityPreset> {
    val originRef = PLACES.minByOrNull { GeometryUtils.haversineMeters(anchor, it.location) }
      ?: return emptyList()

    val candidates = PLACES
      .asSequence()
      .filter { it != originRef }
      .map { it to (GeometryUtils.haversineMeters(originRef.location, it.location) / 1000.0) }
      .filter { (_, distKm) -> distKm in 180.0..750.0 }
      .sortedBy { it.second }
      .toList()

    if (candidates.isEmpty()) return emptyList()

    val picked = if (candidates.size <= maxPresets) {
      candidates
    } else {
      List(maxPresets) { i ->
        val idx = ((i.toDouble() / (maxPresets - 1).toDouble()) * (candidates.size - 1)).toInt()
        candidates[idx]
      }.distinctBy { it.first }
    }

    val originName = originRef.name(language)
    return picked.map { (destRef, _) ->
      DynamicCityPreset(
        originCity = originName,
        destinationCity = destRef.name(language),
        originLocation = originRef.location,
        destinationLocation = destRef.location,
      )
    }
  }

  fun formatPlaceWithProximity(
    placeName: String,
    isApproximate: Boolean,
    language: AppLanguage,
  ): String {
    if (!isApproximate) return placeName
    return when (language) {
      AppLanguage.DE -> "bei $placeName"
      AppLanguage.EN -> "near $placeName"
    }
  }
}
