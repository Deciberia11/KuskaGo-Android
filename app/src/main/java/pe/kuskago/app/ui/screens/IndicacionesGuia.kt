package pe.kuskago.app.ui.screens

import java.text.Normalizer
import java.util.Locale

private val marcas = Regex("\\p{M}+")
private val espacios = Regex("\\s+")

private fun claveGuia(valor: String): String =
    Normalizer.normalize(valor.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        .replace(marcas, "").replace(espacios, " ").trim().trimEnd('.', ';')

// El croquis no incorpora escala certificada, levantamiento catastral ni visado.
private val palabraPlano = Regex("""\bplanos?\b""")
private val detallePlano = Regex("""\b(?:escala|visad[oa]s?|georreferenciad[oa]s?|coordenadas|utm|perimetric[oa]s?|arquitecto|ingeniero|memoria descriptiva|profesional responsable)\b""")

internal fun List<String>.mencionaPlanoTecnico() = any { item ->
    val texto = claveGuia(item)
    palabraPlano.containsMatchIn(texto) && detallePlano.containsMatchIn(texto)
}

// El identificador procede del catálogo del APK. El texto remoto puede cambiar de orden.
internal const val TITULO_LOCAL = "Ficha municipal · Confirma qué condiciones se aplican a tu caso"
internal data class PasosGuia(val pasos: List<String>, val inicioLocal: Int? = null)

internal fun CatalogoGuia.combinar(
    guia: Guia, datos: Map<String, String>, municipales: List<String>
): PasosGuia {
    val activos = guia.indicaciones.associateBy { claves[it] ?: it }
    fun lista(id: String) = activos[id]?.let { textos[it] }.orEmpty()
    val judicial = datos["ruta"] == "Judicial" && lista("herencia2").size > 1
    // Coincidencias conservadoras. Si cambia una condición, mantener el texto para revisión.
    val partidaNacimiento = "partida de nacimiento o documento publico que contenga el reconocimiento " +
        "de los presuntos herederos o la declaracion judicial si se trata de hijo extramatrimonial o adoptivo"
    val resumenSunarp = "para tramitar la sucesion intestada, se requiere obtener en la sunarp los " +
        "certificados negativo de testamento y sucesion intestada los cuales son necesarios en los " +
        "procedimientos notarial o judicial al cual se acogera el ciudadano para tramitar la sucesion"
    val requisitos = if (judicial) lista("herencia2").map(::claveGuia) else emptyList()
    val aplicables = municipales.filter { item ->
        val linea = claveGuia(item)
        // Solo descartar condiciones autónomas cuando ya se conoce la respuesta.
        when {
            !activos.containsKey("licencia2") || linea.endsWith(":") -> true
            linea.startsWith("en caso de persona juridica: ") ->
                datos["titular"] !in listOf("Persona natural", "Persona natural con representante")
            linea.startsWith("si representas a una persona natural, agrega: ") ->
                datos["titular"] !in listOf("Persona natural", "Persona jurídica")
            linea.startsWith("si el establecimiento pertenece al giro de la salud: ") ->
                datos["salud"] != "No"
            else -> true
        }
    }
    val locales = aplicables.map(::claveGuia)
    val duplicado = lista("dni6").map(::claveGuia)
    val mencionaGratuidad = duplicado.any {
        "discapacidad" in it && "gratuito" in it && "presencial" in it
    }
    val discapacidad = datos["discapacidad"]
    val menor = datos["edad"] == "Menos de 17 años"
    val visita = lista("terreno16").any {
        val texto = claveGuia(it)
        "visita" in texto && "recibir" in texto && "cofopri" in texto
    }
    val resultado = mutableListOf<String>()
    for (paso in guia.indicaciones) {
        val id = claves[paso]
        val items = textos[paso] ?: listOf(paso)
        val original = items == listOf(paso)
        when {
            paso == soloMayores && menor -> continue
            id == "dni6" && items.size > 1 -> {
                for (item in items) {
                    val texto = claveGuia(item)
                    if (discapacidad == "No" && texto == "el tramite es gratuito y presencial para las personas con discapacidad") continue
                    if (discapacidad == "Sí" && texto == "recibo de pago por derechos administrativos" &&
                        mencionaGratuidad) continue
                    resultado.add(item)
                }
                continue
            }
            id == "dni9" && original && mencionaGratuidad -> continue
            id == "dni13" && original && mencionaGratuidad -> {
                resultado.add("En los demás casos verifica el importe en RENIEC.")
                continue
            }
            id == "terreno17" && original && visita -> {
                resultado.add("Verifica la identificación de la brigada de COFOPRI.")
                continue
            }
            id == "herencia2" && judicial -> {
                resultado.add("Consulta al juzgado del último domicilio del fallecido.")
                for (item in items) {
                    when (claveGuia(item)) {
                        "partida de matrimonio, si fuera el caso" -> {
                            if ("herencia7" in activos) continue
                            if (!datos["relacion"].isNullOrBlank() && !datos["vinculo1"].isNullOrBlank()) continue
                        }
                        "relacion de bienes conocidos (si los tuviere)" -> {
                            if (datos["bienesConocidos"] == "No") continue
                        }
                        "partida de defuncion o copia certificada de la declaracion judicial de muerte presunta, si fuera el caso" -> {
                            if ("herencia5" in activos && lista("herencia5").any { "partida de defuncion" in claveGuia(it) }) continue
                        }
                        partidaNacimiento -> {
                            if ("herencia6" in activos && activos["herencia6"] == lista("herencia6").singleOrNull()) {
                                resultado.add(item.replaceFirst("Partida de nacimiento", "Partida de nacimiento certificada"))
                                continue
                            }
                        }
                    }
                    resultado.add(item)
                }
                continue
            }
            judicial && id == "herencia6" && original && partidaNacimiento in requisitos -> continue
            judicial && id == "herencia5" && original && (datos["bienesConocidos"] == "No" ||
                requisitos.any { it.startsWith("relacion de bienes conocidos") }) -> {
                resultado.add(paso.substringBefore(" y la relación de bienes") + ".")
                continue
            }
            judicial && id == "herencia10" && requisitos.any { "negativo de testamento" in it } &&
                requisitos.any { "negativo de sucesion intestada" in it } -> {
                // Conservar otras instrucciones si SUNARP agrega condiciones nuevas.
                for (item in items) {
                    val texto = claveGuia(item)
                    if (original) resultado.add(paso.substringAfter(". "))
                    else if (texto != resumenSunarp) resultado.add(item)
                }
                continue
            }
            id == "licencia7" && original && locales.any { "carta poder simple" in it && "persona natural" in it } -> {
                resultado.add("Incluye la firma y el número de documento de identidad del titular en la carta.")
                continue
            }
            id == "licencia2" && original && locales.any {
                "declaracion jurada" in it && "licencia de funcionamiento" in it
            } -> {
                resultado.add("Esta ficha ayuda a preparar el formato de tu municipio.")
                continue
            }
        }
        resultado.addAll(items)
    }
    // Conservar la regla nacional completa incluso cuando la ficha exige planos técnicos.
    val vistos = mutableSetOf<String>()
    fun unico(item: String) = item.endsWith(":") || vistos.add(claveGuia(item))
    val generales = resultado.filter(::unico)
    val localesFinales = mutableListOf<String>()
    val planoGeneral = generales.any { "plano simple de ubicacion" in claveGuia(it) }
    if (guia.solicitud && aplicables.mencionaPlanoTecnico()) {
        localesFinales.add("La ficha menciona especificaciones técnicas para el plano. Confirma cuáles se aplican a tu predio. El croquis de KuskaGo es referencial y no sustituye un plano técnico.")
    }
    // Una ficha local puede preceder al DS 006-2026-VIVIENDA. Conservar el resto de la condición.
    val copia = Regex("""\b(?:foto)?copias?\b.{0,45}\b(?:d\.?\s*n\.?\s*i|documento nacional de identidad)\b""")
    for (item in aplicables) {
        if (guia.solicitud && planoGeneral && claveGuia(item) in setOf(
                "plano simple de ubicacion del predio", "plano simple de ubicacion del terreno"
            )) continue
        if (guia.solicitud && copia.containsMatchIn(claveGuia(item))) {
            localesFinales.add("Para servicios básicos, el art. 28 modificado por el D. S. 006-2026-VIVIENDA pide el número de DNI. Verifica esta mención de copia en la ficha local antes de adjuntarla: $item")
        } else localesFinales.add(item)
    }
    // Mantener encabezados repetidos cuando introducen condiciones de grupos distintos.
    val adicionales = localesFinales.filter(::unico)
    val inicio = generales.size.takeIf { (guia.solicitud || datos["departamento"] == "Ayacucho") && adicionales.isNotEmpty() }
    return PasosGuia((generales + adicionales).ifEmpty { guia.indicaciones }, inicio)
}
