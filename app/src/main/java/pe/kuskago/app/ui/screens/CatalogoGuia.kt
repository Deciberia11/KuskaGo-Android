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
internal data class FormatoMunicipal(
    val portal: String, val url: String, val puntos: Int?,
    val consultas: List<Pair<String, String>> = emptyList()
)

private val consultasLicencia = mapOf(
    "solicitud" to "Consultar solicitud municipal",
    "declaracion" to "Consultar declaración jurada",
    "itse" to "Consultar formatos ITSE",
    "inspeccion" to "Solicitud de inspección ITSE",
    "seguridad_posterior" to "Declaración para ITSE posterior",
    "datos_riesgo" to "Datos para determinar el riesgo",
    "anexos" to "Consultar anexos municipales"
)

internal data class CatalogoGuia(
    val version: Int, val textos: Map<String, List<String>>,
    val rutas: Map<String, RutaGuia>, val notas: Map<String, List<String>>,
    val soloMayores: String? = null,
    val claves: Map<String, String> = emptyMap(),
    val formatos: Map<String, FormatoMunicipal> = emptyMap()
) {
    fun aplicar(guia: Guia, datos: Map<String, String>, municipios: Map<String, PortalMunicipal> = emptyMap()): Guia {
        if (guia.colectivo || guia.carta != null) return guia // El anexo tiene requisitos propios, distintos del empadronamiento individual.
        if (guia.anexoLicencia != null &&
            (guia.anexoLicencia != 1 || datos["operacion"] != "Licencia nueva")) return guia
        val lugar = listOf("departamento", "provincia", "distrito").joinToString("/") { datos[it].orEmpty() }
        val ficha = if (guia.solicitud) "22203" else when (datos["riesgo"]) {
            "Bajo", "Medio" -> "20844"
            "Alto", "Muy alto" -> "20866"
            else -> "22203"
        }
        val coincidencia = rutas.entries.singleOrNull { it.value.lugar == lugar && it.value.ficha == ficha }
        val especial = datos["especial"] in listOf("Cesionario", "Mercado de abastos, galería o centro comercial")
        val huamanga = lugar == "Ayacucho/Huamanga/Ayacucho"
        val local = coincidencia?.takeUnless { huamanga && especial && !guia.solicitud }
        val adicionales = buildList {
            if (huamanga && guia.solicitud) {
                add("Huamanga · TUPA 2025, parte 1, pág. 392 (PA61909DB8). Dirige la solicitud al alcalde e indica el servicio. Consulta en el Palacio Municipal si corresponde adjuntar el recibo. La ficha indica S/ 42 y 5 días hábiles. Confirma la tasa antes de pagar.")
            } else if (huamanga && !especial && guia.anexoLicencia == null && datos["especial"] == "Ordinaria") {
                val referencia = when (datos["riesgo"]) {
                    "Bajo" -> "pág. 507, 2 días hábiles"
                    "Medio" -> "pág. 509, 2 días hábiles"
                    "Alto" -> "pág. 511, S/ 313.20 y 8 días hábiles"
                    "Muy alto" -> "pág. 513, S/ 491.40 y 8 días hábiles"
                    else -> null
                }
                if (referencia != null) add("Licencia ordinaria · TUPA de Huamanga 2025, parte 1, $referencia. Confirma la tasa y el plazo antes de pagar.")
                if (ficha == "20844") add("En el SAT-H o MAC Ayacucho, completa los formatos de riesgo con el personal de la sede. Lleva impresas las fotos de la fachada y del interior.")
            }
            addAll(local?.let { notas[it.key] }.orEmpty())
            municipios[lugar]?.direccion?.takeIf { it.isNotBlank() }?.let {
                add("Sede municipal de referencia: $it. Confirma la oficina y el horario antes de ir.")
            }
        }
        val (pasos, inicioLocal) = combinar(guia, datos, adicionales)
        if (local == null) return guia.copy(indicaciones = pasos, inicioLocal = inicioLocal)
        val enlace = local.value.entidad.nombreGeografico() to "https://www.gob.pe/${local.key}"
        val formato = formatos[local.key]?.takeIf { it.portal == municipios[lugar]?.slug }
        val enlaces = buildList {
            add(enlace)
            addAll(guia.enlaces)
            if (formato != null) {
                val consultas = formato.consultas.ifEmpty {
                    val etiqueta = when (formato.url.substringAfterLast('/').substringBefore('-')) {
                        "2538706" -> "Consultar declaración jurada de posesión"
                        "3183880", "5689372" -> "Consultar solicitud dirigida al alcalde"
                        "3466183" -> "Consultar solicitud estándar de Mochumí"
                        "6707604" -> "Consultar solicitud para mesa de partes"
                        else -> "Consultar formato municipal"
                    }
                    listOf(etiqueta to formato.url)
                }
                for (consulta in consultas) {
                    if (none { it.second == consulta.second }) add(consulta)
                }
            }
        }
        val tecnico = guia.solicitud && notas[local.key].orEmpty().mencionaPlanoTecnico()
        val grupos = if (!tecnico) guia.grupos else guia.grupos.map { (titulo, preguntas) ->
            titulo to preguntas.map { campo ->
                if (campo.id != "plano") campo else campo.copy(
                    titulo = "Plano de ubicación. El croquis no sustituye un plano técnico."
                )
            }
        }
        return guia.copy(indicaciones = pasos, inicioLocal = inicioLocal, enlaces = enlaces, grupos = grupos, mencionaPlanoTecnico = tecnico,
            puntosSolicitud = if (guia.solicitud) formato?.puntos else null)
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
        lista(notas, it, 600).map { nota -> nota.replace(Regex("""(?<=\d)\s+\.$"""), ".") }
    }
    // La indicación de renovación original se comparte entre edades. La lista RENIEC 250 es solo de mayores.
    val soloMayores = if (tipo == "dni" && nuevos.get("dni2") is JSONArray) {
        originales.getString("dni2").takeIf { textos[it] != listOf(it) }
    } else null
    // Solo publicaciones de Gob.pe vinculadas a una ficha conocida. Nunca se carga código ni fuentes remotas.
    val formatos = mutableMapOf<String, FormatoMunicipal>()
    doc.optJSONObject("formatos")?.let { tabla ->
        val patron = Regex("https://www[.]gob[.]pe/institucion/([a-z0-9-]+)/informes-publicaciones/[0-9]+(?:-[a-z0-9-]+)?")
        for (id in tabla.keys()) {
            if (id !in rutas) continue
            val item = tabla.optJSONObject(id) ?: continue
            val url = item.optString("url")
            if (url.length > 600) continue
            val portal = patron.matchEntire(url)?.groupValues?.get(1) ?: continue
            val puntos = (item.opt("puntos") as? Int)?.takeIf { tipo == "constancia" && it in 10..14 }
            val tablaConsulta = if (tipo == "licencia") item.optJSONObject("consulta") else null
            val consultas = consultasLicencia.mapNotNull { (rol, etiqueta) ->
                if (rol == "seguridad_posterior" && rutas[id]?.ficha != "20844") return@mapNotNull null
                val enlace = tablaConsulta?.opt(rol) as? String ?: return@mapNotNull null
                if (enlace.length > 600 || patron.matchEntire(enlace)?.groupValues?.get(1) != portal)
                    return@mapNotNull null
                etiqueta to enlace
            }.distinctBy { it.second }
            if (tablaConsulta != null && consultas.none { it.second == url }) continue
            formatos[id] = FormatoMunicipal(portal, url, puntos, consultas)
        }
    }
    return CatalogoGuia(version, textos, rutas, locales, soloMayores,
        claves.associateBy { originales.getString(it) }, formatos)
}

internal suspend fun cargarGuia(contexto: Context, tipo: String, mostrar: (CatalogoGuia) -> Unit) {
    if (tipo !in tiposGuia) return
    try {
        val (base, incluida) = withContext(Dispatchers.IO) {
            fun contenido(nombre: String) = contexto.assets.open(nombre).bufferedReader().use { it.readText() }
            // Las claves originales identifican los pasos escritos en Kotlin. Las listas se actualizan aparte.
            val raw = contenido("$tipo.json")
            val esquema = JSONObject(raw)
            val local = runCatching {
                leerGuia(tipo, esquema, contenido("v2-$tipo.json")).also {
                    require(it.version >= esquema.getInt("version"))
                }
            }.getOrElse {
                Log.w("KuskaGo", "Se utiliza la guía base de $tipo.")
                leerGuia(tipo, esquema, raw)
            }
            esquema to local
        }
        mostrar(incluida)
        val dao = KuskaDatabase.get(contexto).requisitosDao()
        val guardada = withContext(Dispatchers.IO) {
            dao.obtener(tipo)?.takeIf { it.version > incluida.version }?.let { cache ->
                runCatching { leerGuia(tipo, base, cache.contenido) }.getOrNull()
                    ?.takeIf { it.version == cache.version }
            }
        }
        if (guardada != null) mostrar(guardada)
        val actual = guardada ?: incluida
        // Una consulta por trámite. Ningún dato del formulario viaja al servidor.
        val nueva = withContext(Dispatchers.IO) {
            val respuesta = descargar("https://kuskago-requisitos.pages.dev/v2-$tipo.json", limite = 512 * 1024)
            val candidata = leerGuia(tipo, base, respuesta)
            if (candidata.version <= actual.version) return@withContext null
            dao.actualizar(RequisitosEntity(tipo, candidata.version, respuesta))
            candidata
        }
        if (nueva != null) mostrar(nueva)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w("KuskaGo", "Guía local de $tipo. ${e.javaClass.simpleName}")
    }
}
