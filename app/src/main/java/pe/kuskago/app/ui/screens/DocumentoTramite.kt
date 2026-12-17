package pe.kuskago.app.ui.screens

import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import java.io.ByteArrayOutputStream

// Una sola fuente de texto para la revisión y para el PDF impreso.
internal data class SeccionDocumento(
    val titulo: String, val texto: String,
    val campos: List<Pair<String, String>> = emptyList()
)

internal fun Guia.secciones(datos: Map<String, String>, fecha: String): List<SeccionDocumento> = buildList {
    fun dato(k: String) = datos[k].orEmpty().trim().textoTramite()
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
        if (colectivo) add(SeccionDocumento("Anexo 1 de COFOPRI", "Se completarán los datos del predio, los representantes y la cabecera del padrón. Revisa las cinco páginas impresas antes de firmar."))
        else if (anexoLicencia != null) add(SeccionDocumento("Anexo $anexoLicencia · DS 163-2020-PCM",
            "Se completarán los campos del modelo nacional. La ubicación identifica el municipio. La firma y las declaraciones personales quedan para completar en papel."))
        else add(SeccionDocumento("Orientación personal · $fecha", "Documento de apoyo de KuskaGo. El trámite debe realizarse ante la entidad correspondiente."))
        for ((titulo, campos) in grupos) {
            val lineas = campos.filter {
                !it.id.startsWith("otro") && it.id != "discapacidad" && dato(it.id).isNotBlank()
            }.map { it.titulo to dato(it.id) }
            if (lineas.isNotEmpty()) add(SeccionDocumento(titulo, lineas.joinToString("\n") { "${it.first}: ${it.second}" }, lineas))
        }
        add(SeccionDocumento("Pasos y requisitos", indicaciones.mapIndexed { i, s -> "${i + 1}. $s" }.joinToString("\n")))
        add(SeccionDocumento("Consulta oficial", enlaces.joinToString("\n") { "${it.first}\n${it.second}" }))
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
    val tinta = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        textSize = 11f
    }
    val destacada = TextPaint(tinta).apply { typeface = Typeface.create(tinta.typeface, Typeface.BOLD) }
    val pie = TextPaint(tinta).apply { textSize = 9f }
    fun bloque(texto: String, estilo: TextPaint = tinta, ancho: Int = 495) =
        StaticLayout.Builder.obtain(texto, 0, texto.length, estilo, ancho)
            .setIncludePad(false).setLineSpacing(3f, 1f).build()

    var numero = 0
    var y = 0
    val limite = 773
    fun pagina(): PdfDocument.Page {
        val hoja = pdf.startPage(PdfDocument.PageInfo.Builder(595, 842, ++numero).create())
        with(hoja.canvas) {
            val titulo = bloque(documento, TextPaint(destacada).apply { textSize = 16f })
            save()
            translate(50f, 44f)
            titulo.draw(this)
            restore()
            y = 44 + titulo.height + 12
            drawLine(50f, y.toFloat(), 545f, y.toFloat(), tinta)
            y += 16
            drawLine(50f, 787f, 545f, 787f, tinta)
            drawText(if (solicitud) "Solicitud" else "KuskaGo  /  Orientación personal", 50f, 805f, pie)
            val etiqueta = "Página $numero"
            drawText(etiqueta, 545f - pie.measureText(etiqueta), 805f, pie)
        }
        return hoja
    }

    var hoja = pagina()
    fun siguiente() {
        pdf.finishPage(hoja)
        hoja = pagina()
    }
    // Partir únicamente entre líneas, incluso en listas municipales de varias páginas.
    fun dibujar(bloque: StaticLayout) {
        var linea = 0
        while (linea < bloque.lineCount) {
            val arriba = bloque.getLineTop(linea)
            var fin = linea
            while (fin < bloque.lineCount && y + bloque.getLineBottom(fin) - arriba <= limite) fin++
            if (fin == linea) {
                siguiente()
                continue
            }
            val alto = bloque.getLineBottom(fin - 1) - arriba
            with(hoja.canvas) {
                save()
                clipRect(50, y, 545, y + alto)
                translate(50f, (y - arriba).toFloat())
                bloque.draw(this)
                restore()
            }
            y += alto
            linea = fin
            if (linea < bloque.lineCount) siguiente()
        }
    }
    try {
        for ((titulo, texto, campos) in secciones) {
            if (solicitud && titulo == "Fecha" && y + 155 > limite) siguiente()
            if (campos.isNotEmpty()) {
                val tituloGrupo = bloque(titulo, destacada)
                for ((i, campo) in campos.withIndex()) {
                    val etiqueta = bloque(campo.first, tinta, 175)
                    val valor = bloque(campo.second, tinta, 305)
                    val alto = maxOf(etiqueta.height, valor.height) + 8
                    val cabecera = if (i == 0) tituloGrupo.height + 5 else 0
                    if (y + cabecera + alto > limite) siguiente()
                    if (i == 0) {
                        dibujar(tituloGrupo)
                        y += 5
                    }
                    for ((x, columna) in listOf(50f to etiqueta, 240f to valor)) {
                        hoja.canvas.save()
                        hoja.canvas.translate(x, y.toFloat())
                        columna.draw(hoja.canvas)
                        hoja.canvas.restore()
                    }
                    y += alto
                }
                y += 9
                continue
            }
            val cabecera = titulo.takeIf { it.isNotBlank() }?.let { bloque(it, destacada) }
            val parrafos = if (titulo == "Consulta oficial") {
                enlaces.map { (etiqueta, url) -> bloque("$etiqueta\n$url", pie) }
            } else texto.lines().map { bloque(it) }
            val encabezado = cabecera?.let { it.height + 5 } ?: 0
            val alto = encabezado + parrafos.sumOf { it.height + 3 }
            val minimo = encabezado + parrafos.first().height.let { if (it <= 160) it else 40 }
            if (y + minimo > limite || (alto <= 230 && y + alto > limite)) siguiente()
            cabecera?.let { dibujar(it); y += 5 }
            for (parrafo in parrafos) {
                if (parrafo.height <= 160 && y + parrafo.height > limite) siguiente()
                dibujar(parrafo)
                y += 3
            }
            y += 11
        }
    } finally {
        pdf.finishPage(hoja)
    }
    return ByteArrayOutputStream().use { out -> pdf.writeTo(out); out.toByteArray() }
}
