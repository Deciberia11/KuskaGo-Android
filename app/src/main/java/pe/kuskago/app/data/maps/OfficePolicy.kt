package pe.kuskago.app.data.maps

import java.text.Normalizer
import kotlin.math.*

/** Reglas locales: un nombre de calle no acredita que exista allí una oficina. */
object OfficePolicy {
    data class Candidate(val lat: Double, val lon: Double, val name: String,
        val address: String, val category: String, val kind: String, val country: String, val identity: String = name)

    fun distanceKm(lat: Double, lon: Double, otherLat: Double, otherLon: Double): Double {
        val a = Math.toRadians(otherLat - lat); val b = Math.toRadians(otherLon - lon)
        val h = sin(a / 2).pow(2) + cos(Math.toRadians(lat)) * cos(Math.toRadians(otherLat)) * sin(b / 2).pow(2)
        return 6371.0088 * 2 * asin(sqrt(h.coerceIn(0.0, 1.0)))
    }
    private fun normalized(s: String) = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "")

    fun matches(name: String, entity: String): Boolean {
        val n = normalized(name)
        if (Regex("fotocopia|tramitador|libreria|cabina de internet").containsMatchIn(n)) return false
        return when (entity) {
            "RENIEC" -> Regex("\\breniec\\b").containsMatchIn(n) || n.contains("registro nacional de identificacion")
            "SUNARP" -> Regex("\\bsunarp\\b").containsMatchIn(n) || n.contains("superintendencia nacional de los registros publicos")
            "COFOPRI" -> Regex("\\bcofopri\\b").containsMatchIn(n) || n.contains("formalizacion de la propiedad informal")
            "Municipalidad" -> n.contains("municipalidad") || n.contains("palacio municipal") || n.contains("concejo municipal")
            "Poder Judicial" -> n.contains("poder judicial") || n.contains("corte superior") || n.contains("juzgado")
            else -> false
        }
    }

    fun accepted(c: Candidate, entity: String, lat: Double, lon: Double, radiusKm: Double): Boolean =
        c.lat.isFinite() && c.lon.isFinite() && c.lat in -90.0..90.0 && c.lon in -180.0..180.0 &&
        c.country == "pe" && c.category in setOf("office", "amenity", "building", "government", "named_office") &&
        c.kind !in setOf("road", "residential", "bus_stop", "stop_position", "platform", "disused", "abandoned", "construction") &&
        matches(c.identity, entity) && radiusKm in 1.0..30.0 &&
        distanceKm(lat, lon, c.lat, c.lon) <= radiusKm
}
