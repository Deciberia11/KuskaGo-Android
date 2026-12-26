package pe.kuskago.app.ui.screens

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import pe.kuskago.app.data.db.KuskaDatabase
import pe.kuskago.app.data.db.RequisitosEntity
import pe.kuskago.app.data.db.descargar

private val tiposGuia = setOf("dni", "herencia", "terreno", "constancia", "licencia")

internal data class RutaGuia(val ficha: String, val lugar: String, val entidad: String)

internal data class CatalogoGuia(
    val version: Int, val textos: Map<String, List<String>>,
    val rutas: Map<String, RutaGuia>, val notas: Map<String, List<String>>,
    val soloMayores: String? = null,
    val claves: Map<String, String> = emptyMap()
) {
    fun aplicar(guia: Guia, datos: Map<String, String>): Guia {
        if (guia.colectivo || guia.carta != null) return guia // El anexo tiene requisitos propios, distintos del empadronamiento individual.
        if (guia.anexoLicencia != null &&
            (guia.anexoLicencia != 1 || datos["operacion"] != "Licencia nueva")) return guia
        val lugar = listOf("departamento", "provincia", "distrito").joinToString("/") { datos[it].orEmpty() }
        val ficha = when (datos["riesgo"]) {
            "Bajo", "Medio" -> "20844"
            "Alto", "Muy alto" -> "20866"
            else -> "22203"
        }
        val local = rutas.entries.singleOrNull { it.value.lugar == lugar && it.value.ficha == ficha }
        val pasos = combinar(guia, datos, local?.let { notas[it.key] }.orEmpty())
        if (local == null) return guia.copy(indicaciones = pasos)
        val enlace = local.value.entidad to "https://www.gob.pe/${local.key}"
        return guia.copy(indicaciones = pasos,
            enlaces = listOf(enlace) + guia.enlaces)
    }
}

internal fun leerGuia(tipo: String, base: JSONObject, raw: String): CatalogoGuia {
    val doc = JSONObject(raw)
    require(tipo in tiposGuia && doc.get("id") == tipo && base.get("id") == tipo)
    val version = doc.get("version") as? Int ?: error("Versión inválida")
    require(version > 0 && raw.length <= 512 * 1024)
    val originales = base.getJSONObject("texts")
    val nuevos = doc.getJSONObject("texts")
    val claves = originales.keys().asSequence().toList()
    require(claves.isNotEmpty() && claves.size == nuevos.length())
    fun lista(obj: JSONObject, clave: String, limiteAnterior: Int): List<String> {
        fun validar(item: Any?, limite: Int): String {
            require(item is String && item.isNotBlank() && item.length <= limite && "://" !in item)
            return item
        }
        return when (val valor = obj.get(clave)) {
            is JSONArray -> {
                require(valor.length() in 1..80)
                List(valor.length()) { validar(valor.get(it), 2048) }
            }
            else -> listOf(validar(valor, limiteAnterior))
        }
    }
    val textos = claves.associate { originales.getString(it) to lista(nuevos, it, 800) }
    require(textos.size == claves.size)
    // Las jurisdicciones y enlaces de confianza se obtienen del APK.
    val origen = base.getJSONObject("routes")
    val rutas = origen.keys().asSequence().associateWith { id ->
        require(id.matches(Regex("[0-9]{1,9}")))
        val fila = origen.getJSONArray(id)
        RutaGuia(fila.getString(0), fila.getString(1), fila.getString(2))
    }
    val notas = doc.getJSONObject("notes")
    val locales = notas.keys().asSequence().associateWith {
        require(it in rutas)
        lista(notas, it, 600)
    }
    // La indicación de renovación original se comparte entre edades. La lista RENIEC 250 es solo de mayores.
    val soloMayores = if (tipo == "dni" && nuevos.get("dni2") is JSONArray) {
        originales.getString("dni2").takeIf { textos[it] != listOf(it) }
    } else null
    return CatalogoGuia(version, textos, rutas, locales, soloMayores,
        claves.associateBy { originales.getString(it) })
}

internal suspend fun cargarGuia(contexto: Context, tipo: String, mostrar: (CatalogoGuia) -> Unit) {
    if (tipo !in tiposGuia) return
    try {
        val raw = withContext(Dispatchers.IO) {
            contexto.assets.open("$tipo.json").bufferedReader().use { it.readText() }
        }
        val base = JSONObject(raw)
        var actual = leerGuia(tipo, base, raw)
        mostrar(actual)
        val dao = KuskaDatabase.get(contexto).requisitosDao()
        val cache = withContext(Dispatchers.IO) { dao.obtener(tipo) }
        if (cache != null && cache.version > actual.version) {
            val guardada = runCatching { leerGuia(tipo, base, cache.contenido) }.getOrNull()
            if (guardada?.version == cache.version) {
                actual = guardada
                mostrar(actual)
            }
        }
        // Una consulta por trámite. Ningún dato del formulario viaja al servidor.
        val nueva = withContext(Dispatchers.IO) {
            val respuesta = descargar("https://kuskago-requisitos.pages.dev/v2-$tipo.json", limite = 512 * 1024)
            val candidata = leerGuia(tipo, base, respuesta)
            require(candidata == actual || candidata.version > actual.version)
            if (candidata.version > actual.version) {
                dao.actualizar(RequisitosEntity(tipo, candidata.version, respuesta))
            }
            candidata
        }
        mostrar(nueva)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w("KuskaGo", "Guía local de $tipo. ${e.javaClass.simpleName}")
    }
}
