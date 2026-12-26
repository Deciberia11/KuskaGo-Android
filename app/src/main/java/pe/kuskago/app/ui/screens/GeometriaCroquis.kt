package pe.kuskago.app.ui.screens

import java.util.Locale
import kotlin.math.*

internal const val CROQUIS = "Preparar croquis referencial con el mapa"

internal data class PuntoPredio(val lat: Double, val lon: Double) {
    fun coordenadas() = String.format(Locale.ROOT, "%.6f, %.6f", lat, lon)
    override fun toString() = "$lat,$lon"
}

internal fun puntosPlano(raw: String): List<PuntoPredio> {
    if (raw.isBlank()) return emptyList()
    return raw.split(';').map {
        val par = it.split(',')
        if (par.size != 2) return emptyList()
        val lat = par[0].toDoubleOrNull() ?: return emptyList()
        val lon = par[1].toDoubleOrNull() ?: return emptyList()
        if (lat !in -18.5..0.1 || lon !in -81.5..-68.5) return emptyList()
        PuntoPredio(lat, lon)
    }
}

// Proyección local para un croquis de proximidad. El eje Y del papel crece hacia el sur.
internal fun PuntoPredio.desde(origen: PuntoPredio) =
    (lon - origen.lon) * 111320 * cos(Math.toRadians(origen.lat)) to (origen.lat - lat) * 111320

internal fun validarPuntos(raw: String): String? {
    val puntos = puntosPlano(raw)
    if (puntos.size != 3) return "Marca el predio y dos referencias cercanas en el mapa."
    var menor = Double.MAX_VALUE
    var mayor = 0.0
    for ((i, p) in puntos.withIndex()) {
        for (q in puntos.take(i)) {
            val (x, y) = p.desde(q)
            val distancia = hypot(x, y)
            menor = min(menor, distancia)
            mayor = max(mayor, distancia)
            if (distancia < 5) return "Separa las marcas al menos cinco metros."
        }
        val (x, y) = p.desde(puntos.first())
        if (hypot(x, y) > 5000) return "Usa referencias a menos de 5 km del predio."
    }
    if (menor < mayor * 0.17) return "Elige referencias más separadas entre sí para que se distingan en el croquis."
    return null
}
