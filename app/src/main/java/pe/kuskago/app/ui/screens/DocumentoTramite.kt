package pe.kuskago.app.ui.screens

import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import java.io.ByteArrayOutputStream

// Una sola fuente de texto para la revisión y para el PDF impreso.
internal data class SeccionDocumento(val titulo: String, val texto: String)

internal fun Guia.secciones(datos: Map<String, String>, fecha: String): List<SeccionDocumento> = buildList {
    fun dato(k: String) = datos[k].orEmpty().trim()
    if (solicitud) {
        add(SeccionDocumento("A la $entidad",
            "Yo, ${dato("nombre")}, con DNI ${dato("dni")} y domicilio en ${dato("domicilio")}, solicito una constancia de posesión para acceder a servicios básicos."))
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
        add(SeccionDocumento("Fecha", fecha))
        add(SeccionDocumento("", "\n\n______________________________\nFirma del solicitante"))
    } else {
        add(SeccionDocumento("Orientación personal · $fecha", "Documento de apoyo de KuskaGo. El trámite debe realizarse ante la entidad correspondiente."))
        for ((titulo, campos) in grupos) {
            val lineas = campos.filter { !it.id.startsWith("otro") && it.id != "discapacidad" && dato(it.id).isNotBlank() }.map { "${it.titulo}: ${dato(it.id)}" }
            if (lineas.isNotEmpty()) add(SeccionDocumento(titulo, lineas.joinToString("\n")))
        }
        add(SeccionDocumento("Pasos y requisitos", indicaciones.mapIndexed { i, s -> "${i + 1}. $s" }.joinToString("\n")))
        add(SeccionDocumento("Consulta oficial", enlaces.joinToString("\n") { it.second }))
    }
}

internal fun Guia.pdf(secciones: List<SeccionDocumento>): ByteArray {
    val pdf = PdfDocument()
    return try {
        escribirPdf(pdf, secciones)
    } finally {
        pdf.close()
    }
}

private fun Guia.escribirPdf(pdf: PdfDocument, secciones: List<SeccionDocumento>): ByteArray {
    fun bloque(texto: String, puntos: Float, negrita: Boolean): StaticLayout {
        val tinta = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = puntos
            typeface = if (negrita) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }
        return StaticLayout.Builder.obtain(texto, 0, texto.length, tinta, 495)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(2f, 1f).build()
    }
    var numero = 0
    fun pagina() = pdf.startPage(PdfDocument.PageInfo.Builder(595, 842, ++numero).create())
    var page = pagina()
    var y = 46
    fun dibujar(layout: StaticLayout) {
        page.canvas.save()
        page.canvas.translate(50f, y.toFloat())
        layout.draw(page.canvas)
        page.canvas.restore()
        y += layout.height + 5
    }
    try {
        dibujar(bloque(documento, 17f, true))
        y += 12
        for ((titulo, texto) in secciones) {
            val cabecera = titulo.takeIf { it.isNotBlank() }?.let { bloque(it, 12f, true) }
            val cuerpo = bloque(texto, 11f, false)
            val alto = (cabecera?.height ?: 0) + cuerpo.height + 10
            require(alto <= 740) { "Sección demasiado larga" }
            if (y + alto > 795) {
                pdf.finishPage(page)
                page = pagina()
                y = 46
            }
            cabecera?.let { dibujar(it) }
            dibujar(cuerpo)
            y += 10
        }
    } finally {
        pdf.finishPage(page)
    }
    return ByteArrayOutputStream().use { out -> pdf.writeTo(out); out.toByteArray() }
}
