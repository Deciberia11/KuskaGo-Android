package pe.kuskago.app.ui.screens

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

internal enum class PartePdf { TEXTO, PASOS, FUENTES }

internal data class FirmaPdf(val fecha: String, val cargo: String, val nombre: String, val dni: String)

internal fun firmaDocumento(lugarFecha: String, cargo: String, titular: String, dni: String): SeccionDocumento {
    val fecha = lugarFecha.lineSequence().joinToString(" ")
    val nombre = titular.lineSequence().joinToString(" ")
    return SeccionDocumento("Lugar y fecha", "$fecha\n\n\n______________________________\n$cargo\n$nombre\nDNI N.º $dni",
        firma = FirmaPdf(fecha, cargo, nombre, dni))
}

// Una sola fuente de texto para la revisión y para el PDF impreso.
internal data class SeccionDocumento(
    val titulo: String, val texto: String,
    val campos: List<Pair<String, String>> = emptyList(),
    val puntos: List<PuntoPredio> = emptyList(),
    val parte: PartePdf = PartePdf.TEXTO,
    val firma: FirmaPdf? = null,
    val pasos: List<String> = emptyList()
)

// Las salidas se derivan de los campos activos, nunca de respuestas de una ruta abandonada.
internal fun Guia.adjuntosDeFicha(datos: Map<String, String>): List<Guia> = buildList {
    val activos = grupos.flatMap { it.second }.map { it.id }.toSet()
    if (documento == FICHA_SUCESION) {
        if ("heredero1" in activos) add(this@adjuntosDeFicha.copy(documento = HEREDEROS))
        if ("bien1" in activos && datos["bienesConocidos"] == "Sí")
            add(this@adjuntosDeFicha.copy(documento = BIENES))
    }
    if ("pruebas" in activos && !datos["pruebas"].isNullOrBlank())
        add(this@adjuntosDeFicha.copy(documento = SUSTENTOS))
}

private fun Guia.bienesDeclarados(dato: (String) -> String) =
    grupos.flatMap { it.second }.filter { it.id.matches(Regex("bien[0-9]+")) }.map {
        val n = it.id.removePrefix("bien")
        bloque("Bien $n", listOf("Descripción y ubicación" to dato(it.id),
            "Partida o referencia" to dato("registro$n")).filter { campo -> campo.second.isNotBlank() })
    }

private fun Guia.sustentos(dato: (String) -> String) =
    grupos.flatMap { it.second }.filter { it.id.startsWith("fechaPrueba") }.map {
        val n = it.id.removePrefix("fechaPrueba")
        val referencia = dato(if (n == "1") "pruebas" else "pruebas$n")
        val fecha = dato(it.id)
        "Documento $n" to if (fecha.isBlank()) referencia else "$referencia · $fecha"
    }

internal fun Guia.secciones(datos: Map<String, String>, fecha: String): List<SeccionDocumento> = buildList {
    fun dato(k: String) = datos[k].orEmpty().trim().textoTramite().let { if (k == "distrito" || k == "provincia") it.nombreGeografico() else it }
    val fechaLarga = LocalDate.parse(fecha, fechaTramite).format(
        DateTimeFormatter.ofPattern("d 'de' MMMM 'de' uuuu", Locale.forLanguageTag("es-PE")))
    // El lugar de firma puede ser distinto al distrito del predio o al último domicilio.
    fun firmaSolicitante() = firmaDocumento("__________________, $fechaLarga",
        "Firma del solicitante", dato("nombre"), dato("dni"))
    if (documento == SUSTENTOS) {
        add(SeccionDocumento("", "Yo, ${dato("nombre")}, con DNI N.º ${dato("dni")}, detallo los documentos que tengo para sustentar la posesión del predio ubicado en ${dato("direccion")}, distrito de ${dato("distrito")}, provincia de ${dato("provincia")}, departamento de ${dato("departamento")}."))
        add(bloque("Documentos y referencias", sustentos(::dato)))
        add(SeccionDocumento("", "Esta relación no sustituye los documentos enumerados ni acredita la propiedad del predio."))
        add(firmaSolicitante())
    } else if (documento == HEREDEROS || documento == BIENES) {
        val objeto = if (documento == HEREDEROS) "presuntos herederos" else "bienes conocidos"
        add(SeccionDocumento("", "Yo, ${dato("nombre")}, con DNI N.º ${dato("dni")}, presento la siguiente relación de $objeto para el trámite de sucesión intestada de ${dato("fallecido")}."))
        add(bloque("Datos de la persona fallecida", listOf(
            "Fecha de fallecimiento" to dato("fechaDefuncion"),
            "Último domicilio" to listOf("ultimo", "distrito", "provincia", "departamento").joinToString(", ", transform = ::dato)
        )))
        if (documento == HEREDEROS) {
            val personas = grupos.flatMap { it.second }.filter { it.id.startsWith("heredero") }.map {
                val n = it.id.removePrefix("heredero")
                "$n. ${dato("vinculo$n")}" to dato(it.id)
            }
            add(bloque("Vínculo declarado y nombres completos", personas))
            add(SeccionDocumento("", "Esta relación recoge la información del solicitante. La condición de heredero se determina en el procedimiento correspondiente."))
        } else {
            addAll(bienesDeclarados(::dato))
            add(SeccionDocumento("", "Esta relación recoge la información del solicitante y no acredita la propiedad de los bienes."))
        }
        add(firmaSolicitante())
    } else if (carta != null) {
        addAll(carta.contenido(entidad, datos, fechaLarga))
    } else if (solicitud) {
        add(bloque("", listOf("Destinatario" to entidad, "Asunto" to "Constancia de posesión para acceso a servicios básicos")))
        add(SeccionDocumento("",
            "Yo, ${dato("nombre")}, con DNI N.º ${dato("dni")} y domicilio para notificaciones en ${dato("domicilio")}, solicito una constancia de posesión para acceder a servicios básicos."))
        val servicio = if (dato("servicio") == "Ambos") "Agua, desagüe y electricidad" else dato("servicio")
        val tiempo = dato("tiempo").takeIf { it.isNotBlank() }?.let { "\nTiempo de posesión: $it." }.orEmpty()
        add(SeccionDocumento("Ubicación del predio", "El predio se encuentra ubicado en ${dato("direccion")}, distrito de ${dato("distrito")}, provincia de ${dato("provincia")}, departamento de ${dato("departamento")}.$tiempo\nServicio solicitado: $servicio."))
        val verificacion = buildList {
            if (grupos.any { grupo -> grupo.second.any { it.id == "recibo" } } && dato("recibo").isNotEmpty()) {
                add("Recibo N.º ${dato("recibo")} del ${dato("fechaPago")}.")
            }
            val acta = if (dato("acta") == "Acta policial") "Acta policial de posesión" else "Acta municipal de verificación de posesión"
            val numero = dato("numeroActa").takeIf { it.isNotEmpty() }?.let { " N.º $it" }.orEmpty()
            val expedicion = dato("fechaActa").takeIf { it.isNotEmpty() }?.let { " del $it" }.orEmpty()
            add("$acta$numero$expedicion.")
        }
        add(SeccionDocumento("Documentos de sustento", verificacion.joinToString("\n")))
        val plano = when {
            dato("plano") == CROQUIS && mencionaPlanoTecnico -> "Croquis de ubicación del predio, únicamente como referencia complementaria."
            dato("plano") == CROQUIS -> "Croquis referencial de ubicación del predio."
            mencionaPlanoTecnico -> "Plano de ubicación del predio, por separado."
            else -> "Plano simple de ubicación del predio, por separado."
        }
        add(SeccionDocumento("Anexo", plano))
        add(SeccionDocumento("", "Por lo expuesto, solicito que se atienda mi petición."))
        add(firmaSolicitante())
        if (dato("plano") == CROQUIS) {
            val puntos = puntosPlano(dato("puntosPlano"))
            require(validarPuntos(dato("puntosPlano")) == null)
            add(SeccionDocumento("Croquis referencial de ubicación", listOf(
                "Predio · ${dato("direccion")}, ${dato("distrito")}, ${dato("provincia")}, ${dato("departamento")}",
                "Latitud y longitud del predio · ${puntos[0].coordenadas()}",
                "A · ${dato("refA")} · ${puntos[1].coordenadas()}",
                "B · ${dato("refB")} · ${puntos[2].coordenadas()}",
                "Acceso · ${dato("accesoPlano")}",
                "Puntos indicados por el solicitante. Sin valor catastral ni delimitación de linderos."
            ).joinToString("\n"), puntos = puntos))
        }
    } else {
        if (colectivo) add(SeccionDocumento("Anexo 1 de COFOPRI", "Se completarán los datos del predio, los representantes y la cabecera del padrón. Revisa las cinco páginas impresas antes de firmar."))
        else if (anexoLicencia != null) add(SeccionDocumento("Anexo $anexoLicencia · DS 163-2020-PCM",
            "Se completarán los campos del modelo nacional. La ubicación identifica el municipio. La firma y las declaraciones personales quedan para completar en papel."))
        else {
            addAll(ficha(datos, fechaLarga))
            return@buildList
        }
        // Solo revisión en pantalla. El archivo se rellena sobre la plantilla oficial.
        for ((titulo, campos) in grupos) {
            val lineas = campos.filter { dato(it.id).isNotBlank() && '¿' !in it.titulo && '?' !in it.titulo }
                .map { it.titulo to dato(it.id) }
            if (lineas.isNotEmpty()) add(bloque(titulo, lineas))
        }
    }
}

internal fun bloque(titulo: String, valores: List<Pair<String, String>>) =
    SeccionDocumento(titulo, valores.joinToString("\n") { "${it.first}: ${it.second}" }, valores)

// La redacción impresa es independiente de las preguntas y del texto remoto.
private fun Guia.ficha(datos: Map<String, String>, fecha: String): List<SeccionDocumento> = buildList {
    val activos = grupos.flatMap { it.second }.mapTo(mutableSetOf()) { it.id }
    fun valor(id: String) = if (id in activos) datos[id].orEmpty().trim().textoTramite()
        .replace(Regex("\\s+"), " ") else ""
    fun campos(titulo: String, vararg pares: Pair<String, String>) {
        val filas = pares.filter { it.second.isNotBlank() }
        if (filas.isNotEmpty()) add(bloque(titulo, filas))
    }
    fun ubicacion(id: String) = listOf(valor(id), valor("distrito").nombreGeografico().let { if (it.isBlank()) "" else "distrito de $it" },
        valor("provincia").nombreGeografico().let { if (it.isBlank()) "" else "provincia de $it" },
        valor("departamento").let { if (it.isBlank()) "" else "departamento de $it" })
        .filter(String::isNotBlank).joinToString(", ")
    fun estado(id: String) = when (val v = valor(id)) {
        "No sé", "Por confirmar" -> "Sin confirmar"
        else -> v
    }
    campos("", "Entidad de referencia" to entidad, "Fecha" to fecha)
    when {
        "zona" in activos -> {
            val zona = valor("zona").lowercase()
            val fin = when (valor("objetivo")) {
                "Formalizar la posesión" -> "formalización de la posesión"
                "Inscribir un título existente" -> "inscripción de un título existente"
                else -> ""
            }
            add(SeccionDocumento("Identificación del predio",
                "El predio $zona se encuentra ubicado en ${ubicacion("direccion")}." +
                    if (fin.isNotBlank()) " La consulta se refiere a la $fin." else ""))
            campos("Información registral", "Documento de sustento" to valor("titulo"), "Partida registral" to valor("partidaPredio"))
            campos("Solicitante", "Nombres y apellidos" to valor("nombre"), "DNI" to valor("dni"))
            campos("Posesión declarada",
                "Área aproximada" to valor("area"), "Tiempo de posesión" to valor("tiempo"),
                "Edificación" to when (valor("construccion")) {
                    "Sí" -> "Con construcción"
                    "No" -> "Sin construcción"
                    else -> ""
                })
            if (valor("pruebas").isNotBlank())
                add(bloque("Documentos de sustento y fechas", sustentos(::valor)))
            campos("Características del predio rural", "Situación" to valor("destino"),
                "Propiedad declarada" to estado("propiedad"), "Código catastral" to valor("catastro"),
                "Actividad agraria y sustento" to valor("uso"))
            campos("Cónyuge o conviviente", "Nombres y apellidos" to valor("nombreConyuge"),
                "DNI" to valor("dniConyuge"))
        }
        "giro" in activos -> {
            campos("Titular", "Tipo de titular" to valor("titular"), "Razón social" to valor("empresa"),
                "Nombres y apellidos" to valor("nombre"), "RUC" to valor("ruc"), "DNI" to valor("dni"),
                "Carné de extranjería" to valor("ce"), "Domicilio" to valor("domicilio"),
                "Teléfono" to valor("telefono"), "Correo electrónico" to valor("correo"))
            campos("Representación", "Representante" to valor("representante"), "DNI" to valor("dniRepresentante"),
                "Carné de extranjería" to valor("ceRep"), "Poder" to valor("poder"),
                "Partida electrónica" to valor("partida"), "Asiento" to valor("asiento"))
            add(SeccionDocumento("Establecimiento",
                "El establecimiento se encuentra ubicado en ${ubicacion("direccion")}."))
            campos("", "Nombre comercial" to valor("negocio"), "Actividad económica" to valor("giro"),
                "Área solicitada" to valor("metros").takeIf(String::isNotBlank)?.let { "$it m²" }.orEmpty(),
                "Zonificación" to valor("zonificacion"), "Nivel de riesgo" to valor("riesgo").let {
                    if (it == "Por determinar") "Pendiente de clasificación municipal" else it
                })
            campos("Características de la solicitud", "Tipo de licencia" to valor("especial"), "Duración" to valor("modalidad"),
                "Plazo" to valor("plazo"), "Tipo de anuncio" to valor("tipoAnuncio"))
            campos("Autorización sectorial", "Entidad" to valor("autoridad"), "Denominación" to valor("autorizacion"),
                "Número" to valor("numeroAutorizacion"), "Fecha" to valor("fechaAutorizacion"))
            if (valor("observaciones").isNotBlank()) add(SeccionDocumento("Observaciones", valor("observaciones")))
        }
        "fallecido" in activos -> {
            campos("Persona fallecida", "Nombres y apellidos" to valor("fallecido"),
                "Fecha de fallecimiento" to valor("fechaDefuncion"), "Último domicilio" to ubicacion("ultimo"))
            campos("Solicitante", "Nombres y apellidos" to valor("nombre"), "DNI" to valor("dni"),
                "Vínculo declarado" to valor("relacion"), "Vía de consulta" to valor("ruta"))
            val personas = activos.filter { it.startsWith("heredero") && valor(it).isNotBlank() }
                .map { valor(it.replaceFirst("heredero", "vinculo")) to valor(it) }
            if (personas.isNotEmpty()) add(bloque("Presuntos herederos", personas))
            if (valor("bienesConocidos") == "Sí") addAll(bienesDeclarados(::valor))
            else if (valor("bienesConocidos") == "No")
                add(SeccionDocumento("Bienes conocidos", "El solicitante no ha identificado bienes de la persona fallecida."))
        }
        "edad" in activos -> campos("Datos de la consulta", "Trámite" to titulo,
            "Grupo de edad" to valor("edad"), "Documento" to valor("documento"),
            "Vigencia" to estado("vigencia"), "Estado civil actualizado" to estado("civil"),
            "Motivo del duplicado" to valor("motivo"))
        else -> error("Falta definir el formato de la ficha")
    }
}
