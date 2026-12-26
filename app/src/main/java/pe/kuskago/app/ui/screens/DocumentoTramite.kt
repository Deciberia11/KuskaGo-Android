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
    val firma: FirmaPdf? = null
)

internal fun Guia.secciones(datos: Map<String, String>, fecha: String): List<SeccionDocumento> = buildList {
    fun dato(k: String) = datos[k].orEmpty().trim().textoTramite()
    val fechaLarga = LocalDate.parse(fecha, fechaTramite).format(
        DateTimeFormatter.ofPattern("d 'de' MMMM 'de' uuuu", Locale.forLanguageTag("es-PE")))
    // El lugar de firma puede ser distinto al distrito del predio o al último domicilio.
    fun firmaSolicitante() = firmaDocumento("__________________, $fechaLarga",
        "Firma del solicitante", dato("nombre"), dato("dni"))
    if (documento == HEREDEROS || documento == BIENES) {
        add(SeccionDocumento("Persona fallecida", "${dato("fallecido")} · Fecha de fallecimiento: ${dato("fechaDefuncion")}"))
        add(SeccionDocumento("Último domicilio", listOf("ultimo", "distrito", "provincia", "departamento").joinToString(", ", transform = ::dato)))
        if (documento == HEREDEROS) {
            val personas = grupos.flatMap { it.second }.filter { it.id.startsWith("heredero") }.map {
                val n = it.id.removePrefix("heredero")
                dato("vinculo$n") to dato(it.id)
            }
            add(SeccionDocumento("Vínculo declarado y nombre", personas.joinToString("\n") { "${it.first} · ${it.second}" }, personas))
            add(SeccionDocumento("", "Esta relación recoge la información del solicitante. La condición de heredero se determina en el procedimiento correspondiente."))
        } else {
            grupos.flatMap { it.second }.filter { it.id.matches(Regex("bien[0-9]+")) }.forEach {
                val n = it.id.removePrefix("bien")
                val referencia = dato("registro$n").takeIf(String::isNotBlank)?.let { ref -> "\nReferencia: $ref" }.orEmpty()
                add(SeccionDocumento("Bien $n", dato(it.id) + referencia))
            }
            add(SeccionDocumento("", "Esta relación recoge la información del solicitante y no acredita la propiedad de los bienes."))
        }
        add(firmaSolicitante())
    } else if (carta != null) {
        addAll(carta.contenido(entidad, datos, fechaLarga))
    } else if (solicitud) {
        add(SeccionDocumento("A la $entidad",
            "Yo, ${dato("nombre")}, con DNI N.º ${dato("dni")} y domicilio para notificaciones en ${dato("domicilio")}, solicito una constancia de posesión para acceder a servicios básicos."))
        val servicio = if (dato("servicio") == "Ambos") "Agua, desagüe y electricidad" else dato("servicio")
        val tiempo = dato("tiempo").takeIf { it.isNotBlank() }?.let { "\nTiempo de posesión: $it." }.orEmpty()
        add(SeccionDocumento("Predio", "${dato("direccion")}, distrito de ${dato("distrito")}, provincia de ${dato("provincia")}, departamento de ${dato("departamento")}.$tiempo\nServicio solicitado: $servicio."))
        val verificacion = buildList {
            if (grupos.any { grupo -> grupo.second.any { it.id == "recibo" } } && dato("recibo").isNotEmpty()) {
                add("Recibo N.º ${dato("recibo")} del ${dato("fechaPago")}.")
            }
            val acta = if (dato("acta") == "Acta policial") "Acta policial de posesión" else "Acta municipal de verificación de posesión"
            val numero = dato("numeroActa").takeIf { it.isNotEmpty() }?.let { " N.º $it" }.orEmpty()
            val expedicion = dato("fechaActa").takeIf { it.isNotEmpty() }?.let { " del $it" }.orEmpty()
            add("$acta$numero$expedicion.")
        }
        add(SeccionDocumento("Verificación", verificacion.joinToString("\n")))
        val plano = if (dato("plano") == CROQUIS) "Croquis referencial de ubicación del predio."
            else "Plano simple de ubicación del predio, por separado."
        add(SeccionDocumento("Anexo", plano))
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
        else add(SeccionDocumento("Orientación personal · $fecha", "Documento de apoyo de KuskaGo. El trámite debe realizarse ante la entidad correspondiente."))
        for ((titulo, campos) in grupos) {
            val lineas = campos.filter {
                it.id != "salidaSucesion" && !it.id.startsWith("otro") && it.id != "discapacidad" && dato(it.id).isNotBlank()
            }.map { it.titulo to dato(it.id) }
            if (lineas.isNotEmpty()) add(SeccionDocumento(titulo, lineas.joinToString("\n") { "${it.first}: ${it.second}" }, lineas))
        }
        add(SeccionDocumento("Pasos y requisitos", indicaciones.mapIndexed { i, s -> "${i + 1}. $s" }.joinToString("\n"), parte = PartePdf.PASOS))
        add(SeccionDocumento("Consulta oficial", enlaces.joinToString("\n") { "${it.first}\n${it.second}" }, parte = PartePdf.FUENTES))
    }
}
