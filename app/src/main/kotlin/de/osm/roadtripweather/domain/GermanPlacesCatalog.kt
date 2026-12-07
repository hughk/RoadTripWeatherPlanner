package de.osm.roadtripweather.domain

/**
 * Offline reference catalog of German cities and towns across all 16 federal states.
 * Guarantees a meaningful nearest-place label ("bei X" / "near X") even when an intermediate
 * highway point is in a rural forest or when network reverse-geocoding is unavailable.
 */
object GermanPlacesCatalog {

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
    ReferencePlace("Duisburg", "Duisburg", LatLon(51.4344, 6.7623)),
    ReferencePlace("Bochum", "Bochum", LatLon(51.4818, 7.2162)),
    ReferencePlace("Wuppertal", "Wuppertal", LatLon(51.2562, 7.1508)),
    ReferencePlace("Bielefeld", "Bielefeld", LatLon(52.0302, 8.5325)),
    ReferencePlace("Bonn", "Bonn", LatLon(50.7374, 7.0982)),
    ReferencePlace("Münster", "Münster", LatLon(51.9607, 7.6261)),
    ReferencePlace("Mannheim", "Mannheim", LatLon(49.4875, 8.4660)),
    ReferencePlace("Karlsruhe", "Karlsruhe", LatLon(49.0069, 8.4037)),
    ReferencePlace("Augsburg", "Augsburg", LatLon(48.3705, 10.8978)),
    ReferencePlace("Wiesbaden", "Wiesbaden", LatLon(50.0782, 8.2398)),
    ReferencePlace("Aachen", "Aachen", LatLon(50.7753, 6.0839)),
    ReferencePlace("Braunschweig", "Brunswick", LatLon(52.2689, 10.5268)),
    ReferencePlace("Kiel", "Kiel", LatLon(54.3233, 10.1228)),
    ReferencePlace("Chemnitz", "Chemnitz", LatLon(50.8278, 12.9214)),
    ReferencePlace("Halle (Saale)", "Halle (Saale)", LatLon(51.4969, 11.9688)),
    ReferencePlace("Magdeburg", "Magdeburg", LatLon(52.1205, 11.6276)),
    ReferencePlace("Freiburg im Breisgau", "Freiburg", LatLon(47.9990, 7.8421)),
    ReferencePlace("Mainz", "Mainz", LatLon(49.9929, 8.2473)),
    ReferencePlace("Lübeck", "Lübeck", LatLon(53.8655, 10.6866)),
    ReferencePlace("Erfurt", "Erfurt", LatLon(50.9848, 11.0299)),
    ReferencePlace("Rostock", "Rostock", LatLon(54.0924, 12.0991)),
    ReferencePlace("Kassel", "Kassel", LatLon(51.3127, 9.4797)),
    ReferencePlace("Potsdam", "Potsdam", LatLon(52.3906, 13.0645)),
    ReferencePlace("Saarbrücken", "Saarbrücken", LatLon(49.2402, 6.9969)),
    ReferencePlace("Oldenburg", "Oldenburg", LatLon(53.1435, 8.2146)),
    ReferencePlace("Osnabrück", "Osnabrück", LatLon(52.2799, 8.0472)),
    ReferencePlace("Heidelberg", "Heidelberg", LatLon(49.3988, 8.6724)),
    ReferencePlace("Darmstadt", "Darmstadt", LatLon(49.8728, 8.6512)),
    ReferencePlace("Regensburg", "Regensburg", LatLon(49.0134, 12.1016)),
    ReferencePlace("Ingolstadt", "Ingolstadt", LatLon(48.7665, 11.4257)),
    ReferencePlace("Würzburg", "Würzburg", LatLon(49.7913, 9.9534)),
    ReferencePlace("Ulm", "Ulm", LatLon(48.4011, 9.9876)),
    ReferencePlace("Heilbronn", "Heilbronn", LatLon(49.1427, 9.2109)),
    ReferencePlace("Wolfsburg", "Wolfsburg", LatLon(52.4227, 10.7865)),
    ReferencePlace("Göttingen", "Göttingen", LatLon(51.5413, 9.9158)),
    ReferencePlace("Koblenz", "Koblenz", LatLon(50.3569, 7.5890)),
    ReferencePlace("Bremerhaven", "Bremerhaven", LatLon(53.5396, 8.5809)),
    ReferencePlace("Erlangen", "Erlangen", LatLon(49.5897, 11.0120)),
    ReferencePlace("Trier", "Trier", LatLon(49.7499, 6.6371)),
    ReferencePlace("Jena", "Jena", LatLon(50.9271, 11.5892)),
    ReferencePlace("Siegen", "Siegen", LatLon(50.8748, 8.0243)),
    ReferencePlace("Hildesheim", "Hildesheim", LatLon(52.1548, 9.9579)),
    ReferencePlace("Cottbus", "Cottbus", LatLon(51.7563, 14.3329)),
    ReferencePlace("Bayreuth", "Bayreuth", LatLon(49.9456, 11.5713)),
    ReferencePlace("Bamberg", "Bamberg", LatLon(49.8988, 10.9028)),
    ReferencePlace("Passau", "Passau", LatLon(48.5667, 13.4319)),
    ReferencePlace("Rosenheim", "Rosenheim", LatLon(47.8571, 12.1281)),
    ReferencePlace("Fulda", "Fulda", LatLon(50.5558, 9.6808)),
    ReferencePlace("Gießen", "Giessen", LatLon(50.5841, 8.6784)),
    ReferencePlace("Marburg", "Marburg", LatLon(50.8022, 8.7668)),
    ReferencePlace("Dessau-Roßlau", "Dessau-Roßlau", LatLon(51.8386, 12.2456)),
    ReferencePlace("Lutherstadt Wittenberg", "Wittenberg", LatLon(51.8667, 12.6465)),
    ReferencePlace("Gera", "Gera", LatLon(50.8848, 12.0798)),
    ReferencePlace("Zwickau", "Zwickau", LatLon(50.7189, 12.4961)),
    ReferencePlace("Eisenach", "Eisenach", LatLon(50.9746, 10.3244)),
    ReferencePlace("Schweinfurt", "Schweinfurt", LatLon(50.0492, 10.2217)),
    ReferencePlace("Hof", "Hof", LatLon(50.3135, 11.9128)),
    ReferencePlace("Flensburg", "Flensburg", LatLon(54.7937, 9.4469)),
    ReferencePlace("Stralsund", "Stralsund", LatLon(54.3091, 13.0818)),
    ReferencePlace("Neubrandenburg", "Neubrandenburg", LatLon(53.5571, 13.2610)),
    ReferencePlace("Schwerin", "Schwerin", LatLon(53.6355, 11.4012)),
    ReferencePlace("Emden", "Emden", LatLon(53.3675, 7.2061)),
    ReferencePlace("Lüneburg", "Lüneburg", LatLon(53.2464, 10.4115)),
    ReferencePlace("Celle", "Celle", LatLon(52.6226, 10.0805)),
    ReferencePlace("Konstanz", "Constance", LatLon(47.6779, 9.1732)),
    ReferencePlace("Kempten", "Kempten", LatLon(47.7267, 10.3168)),
    ReferencePlace("Garmisch-Partenkirchen", "Garmisch-Partenkirchen", LatLon(47.4917, 11.0955)),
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
