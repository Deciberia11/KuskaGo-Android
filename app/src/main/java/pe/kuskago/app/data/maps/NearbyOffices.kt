package pe.kuskago.app.data.maps

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.net.SocketTimeoutException
import kotlin.math.round

/** Puntos de interés, no coincidencias de direcciones. Una consulta explícita por entidad. */
object NearbyOffices {
    class SearchFailure(message: String) : IOException(message)
    private val mutex = Mutex()
    private var lastCall = 0L

    fun pattern(entity: String): String = when (entity) {
        "RENIEC" -> "RENIEC|Registro Nacional de Identifica"
        "SUNARP" -> "SUNARP|Superintendencia Nacional de los Registros"
        "COFOPRI" -> "COFOPRI|Formalizaci.n de la Propiedad Informal"
        "Municipalidad" -> "Municipalidad|Palacio Municipal|Concejo Municipal"
        "Poder Judicial" -> "Poder Judicial|Corte Superior|Juzgado"
        else -> throw IllegalArgumentException("Entidad no admitida")
    }

    fun query(entity: String, lat: Double, lon: Double, radius: Double): String {
        require(lat.isFinite() && lon.isFinite() && lat in -90.0..90.0 && lon in -180.0..180.0 && radius in 1.0..30.0)
        val expression = pattern(entity)
        val around = "(around:${((radius + 2) * 1000).toInt()},${round(lat*100)/100},${round(lon*100)/100})"
        // Un solo filtro espacial; no recorrer el área nacional cinco veces.
        return "[out:json][timeout:8][maxsize:67108864];area[\"ISO3166-1\"=\"PE\"][admin_level=2]->.peru;" +
            "nwr(area.peru)$around[~\"^(name|official_name|operator|brand|short_name)$\"~\"$expression\",i];out body center 150;"
    }

    /** Parser compartido con las pruebas de respuestas node/way/relation. */
    fun parse(raw: String, entity: String, lat: Double, lon: Double, radius: Double): List<OfficePolicy.Candidate> {
        val document = JSONObject(raw)
        if (document.optString("remark").isNotBlank()) throw SearchFailure("El servidor del mapa no pudo completar la búsqueda. Vuelve a intentarlo más tarde.")
        val elements = document.optJSONArray("elements") ?: throw SearchFailure("El mapa devolvió una respuesta incompleta.")
        val candidates = (0 until elements.length()).mapNotNull { index ->
            val item = elements.optJSONObject(index) ?: return@mapNotNull null
            val tags = item.optJSONObject("tags") ?: return@mapNotNull null
            if (tags.optString("disused") == "yes" || tags.optString("abandoned") == "yes" || tags.optString("closed") == "yes") return@mapNotNull null
            val point = if (item.has("lat")) item else item.optJSONObject("center") ?: return@mapNotNull null
            val latitude = point.optDouble("lat", Double.NaN); val longitude = point.optDouble("lon", Double.NaN)
            val identity = listOf("name", "official_name", "operator", "brand", "short_name")
                .joinToString(" · ") { tags.optString(it) }
            val name = tags.optString("name").ifBlank { tags.optString("official_name") }
                .ifBlank { tags.optString("operator") }.ifBlank { tags.optString("brand") }
            val category = when {
                tags.has("highway") || tags.has("public_transport") -> "transport"
                tags.has("shop") -> "commercial"
                tags.has("office") -> "office"
                tags.has("amenity") -> "amenity"
                tags.has("government") -> "government"
                tags.has("building") -> "building"
                item.optString("type") == "node" && OfficePolicy.matches(name,entity) &&
                    !tags.has("place") && !tags.has("railway") && !tags.has("waterway") -> "named_office"
                else -> "unknown"
            }
            val kind = tags.optString("office").ifBlank { tags.optString("amenity") }.ifBlank { tags.optString("building") }
            val address = listOf(tags.optString("addr:street"), tags.optString("addr:housenumber"),
                tags.optString("addr:district"), tags.optString("addr:city")).filter { it.isNotBlank() }.joinToString(", ")
                .ifBlank { "Dirección no registrada. Confirma la sede con la entidad antes de acudir." }
            val candidate = OfficePolicy.Candidate(latitude, longitude, name, address, category, kind,
                tags.optString("addr:country", "PE").lowercase(), identity)
            candidate.takeIf { OfficePolicy.accepted(it, entity, lat, lon, radius) }
        }.sortedBy { OfficePolicy.distanceKm(lat, lon, it.lat, it.lon) }
        // Una sede puede estar dibujada como nodo y también como edificio.
        return candidates.fold(mutableListOf()) { result: MutableList<OfficePolicy.Candidate>, c ->
            if (result.none { it.name.equals(c.name, true) && OfficePolicy.distanceKm(it.lat,it.lon,c.lat,c.lon) < 0.08 }) result.add(c)
            result
        }
    }

    suspend fun search(context: Context, entity: String, lat: Double, lon: Double, radius: Double): List<OfficePolicy.Candidate> = withContext(Dispatchers.IO) {
        val request = query(entity,lat,lon,radius)
        val cache = context.getSharedPreferences("kuskago_offices_v4", Context.MODE_PRIVATE)
        val key = "$entity:${round(lat*100)/100}:${round(lon*100)/100}:$radius"
        mutex.withLock {
            val cached = cache.getString(key,null)
            if (cached != null) {
                val ttl = cache.getLong("ttl:$key", 120_000)
                if (System.currentTimeMillis() - cache.getLong("time:$key",0) in 0..ttl) {
                    try { return@withLock parse(cached,entity,lat,lon,radius) }
                    catch (e: Exception) { cache.edit().remove(key).apply() }
                }
            }
            val wait = 1500 - (System.currentTimeMillis() - lastCall)
            if (wait > 0) delay(wait)
            lastCall = System.currentTimeMillis()
            var firstFailed = false
            var raw: String? = null
            var result: List<OfficePolicy.Candidate> = emptyList()
            try {
                result = PlaceFinder.offices(context,entity,lat,lon,radius)
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { firstFailed=true }
            if (result.isNotEmpty()) return@withLock result
            try {
                raw = MapHttp.fetch("https://overpass-api.de/api/interpreter",
                    "data="+URLEncoder.encode(request,"UTF-8"),9000)
                result = parse(raw,entity,lat,lon,radius)
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) {
                if (firstFailed) throw SearchFailure("No pudimos completar la búsqueda en los servicios de mapas. Inténtalo de nuevo o usa la aplicación de mapas externa.")
            }
            if (raw != null && result.isNotEmpty()) {
                cache.edit().putString(key,raw).putLong("time:$key",System.currentTimeMillis()).putLong("ttl:$key",86_400_000).apply()
            }
            result
        }
    }
}
