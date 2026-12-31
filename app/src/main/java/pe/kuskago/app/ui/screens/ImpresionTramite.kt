package pe.kuskago.app.ui.screens

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import java.io.ByteArrayOutputStream

// A4 en puntos. Márgenes de 3 cm arriba y a la izquierda, 2,5 cm a la derecha y abajo.
private const val IZQ = 85
private const val ANCHO = 439
private const val FIN = 771
private const val ALTO = FIN - 85
private typealias Trazo = (Canvas, Int) -> Unit

private data class Fila(val alto: Int, val pintar: Trazo)
private class Hoja(val titulo: String) {
    val trazos = mutableListOf<(Canvas) -> Unit>()
}

internal fun Guia.pdf(secciones: List<SeccionDocumento>): ByteArray {
    require(secciones.isNotEmpty() && secciones.all { it.parte == PartePdf.TEXTO })
    return Impresion(this).generar(secciones)
}

// La orientación se imprime únicamente en la hoja independiente, nunca sobre el anexo.
private fun Guia.alcanceDocumental(): String? {
    val ids = grupos.flatMap { it.second }.mapTo(mutableSetOf()) { it.id }
    return when {
        carta == Carta.LICENCIA -> "La carta permite encargar la presentación. La solicitud y sus anexos se preparan por separado."
        carta == Carta.EMPADRONAMIENTO -> "La carta se limita a la visita de empadronamiento. COFOPRI evalúa la documentación del predio."
        colectivo -> "El anexo corresponde a la solicitud de la comunidad. Su presentación no acredita la propiedad individual de los lotes."
        anexoLicencia != null -> "KuskaGo completa datos del anexo $anexoLicencia. La evaluación del trámite y la emisión de la licencia corresponden a la municipalidad."
        "giro" in ids -> "La ficha organiza los datos del establecimiento. Utiliza el formato que admita tu municipalidad. La ficha no sustituye la licencia ni el certificado ITSE."
        "fallecido" in ids -> {
            val autoridad = when (entidad) {
                "Notaría" -> "El notario"
                "Poder Judicial" -> "El juez"
                else -> "El notario o el juez"
            }
            val salida = when (documento) {
                HEREDEROS -> "La relación identifica a las personas y sus vínculos declarados."
                BIENES -> "La relación describe los bienes conocidos y sus referencias."
                else -> "La ficha resume los datos para la consulta."
            }
            "$salida $autoridad determina quiénes son los herederos. La inscripción posterior se gestiona en SUNARP."
        }
        "zona" in ids && "titulo" in ids -> "La ficha resume el documento y la partida indicada, si la hay. SUNARP califica el título presentado para inscripción."
        "zona" in ids && "destino" in ids -> "La ficha reúne datos del predio rural para consultar la vía aplicable con la autoridad agraria. No acredita propiedad."
        "zona" in ids && entidad == "COFOPRI" -> "La ficha organiza los antecedentes del lote urbano. COFOPRI realiza el empadronamiento y evalúa los documentos de posesión."
        else -> null
    }
}

internal fun Guia.seccionesRequisitos(fecha: String) = buildList {
    add(SeccionDocumento("", "$titulo · $entidad\nFecha de consulta: $fecha"))
    alcanceDocumental()?.let { add(SeccionDocumento("Alcance del documento", it)) }
    val corte = inicioLocal?.takeIf { it in indicaciones.indices } ?: indicaciones.size
    if (corte > 0) add(SeccionDocumento(
        if (corte < indicaciones.size) "Indicaciones generales" else "Pasos y requisitos",
        "", parte = PartePdf.PASOS, pasos = indicaciones.take(corte)
    ))
    if (corte < indicaciones.size) add(SeccionDocumento(
        TITULO_LOCAL, "", parte = PartePdf.PASOS, pasos = indicaciones.drop(corte)
    ))
    if (enlaces.isNotEmpty()) add(SeccionDocumento("Fuentes de consulta", "", parte = PartePdf.FUENTES))
}

internal fun Guia.pdfRequisitos(fecha: String): ByteArray =
    Impresion(this, requisitos = true).generar(seccionesRequisitos(fecha))

private class Impresion(val guia: Guia, val requisitos: Boolean = false, val compactar: Boolean = requisitos) {
    private val enlacesPdf = mutableListOf<EnlacePdf>()
    private var paginaActual = 0
    // Formato supletorio para escritos libres. Las plantillas oficiales se rellenan aparte.
    private val regular = Typeface.SANS_SERIF
    private val negrita = Typeface.create(regular, Typeface.BOLD)
    private val formal = !requisitos && (guia.solicitud || guia.carta != null ||
        guia.documento == HEREDEROS || guia.documento == BIENES || guia.documento == SUSTENTOS)
    private val hojas = mutableListOf<Hoja>()
    private var y = 85
    private val regla = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 0.55f; color = 0xff777777.toInt() }
    private fun tinta(fuente: Typeface, puntos: Float) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = fuente
        textSize = puntos
    }
    private val puntos = guia.puntosSolicitud?.takeIf { !requisitos && guia.solicitud && it in 10..14 }?.toFloat() ?: 12f
    private val cuerpo = tinta(regular, puntos)
    private val fuerte = tinta(negrita, puntos)
    private val detalle = tinta(regular, 10f)
    private val centro = Layout.Alignment.ALIGN_CENTER
    private fun texto(s: String, estilo: TextPaint = cuerpo, ancho: Int = ANCHO,
                      alineacion: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL,
                      justificar: Boolean = false) =
        StaticLayout.Builder.obtain(s, 0, s.length, estilo, ancho)
            .setAlignment(alineacion).setIncludePad(false).setLineSpacing(0f, if (requisitos) 1f else 1.15f)
            .setJustificationMode(if (justificar) Layout.JUSTIFICATION_MODE_INTER_WORD else Layout.JUSTIFICATION_MODE_NONE)
            .build()

    private fun Canvas.imprimir(t: StaticLayout, x: Int, arriba: Int) {
        save()
        translate(x.toFloat(), arriba.toFloat())
        t.draw(this)
        restore()
    }

    private fun agregar(f: Fila) {
        val inicio = y
        hojas.last().trazos.add { f.pintar(it, inicio) }
        y += f.alto
    }

    private fun nueva(titulo: String = hojas.last().titulo) {
        val continuacion = hojas.lastOrNull()?.titulo == titulo
        hojas.add(Hoja(titulo))
        y = 85
        val rotulo = if (continuacion) "$titulo · continuación" else titulo
        val t = texto(if (!requisitos && !continuacion) rotulo.uppercase() else rotulo,
            tinta(negrita, if (continuacion) 12f else 14f), alineacion = centro)
        agregar(Fila(t.height + 24) { c, top ->
            c.imprimir(t, IZQ, top)
            c.drawLine(85f, top + t.height + 8f, 524f, top + t.height + 8f, regla)
        })
    }

    // Los bloques normales pasan completos. Solo se fraccionan los que exceden una página.
    private fun lineas(t: StaticLayout, x: Int = IZQ, espacio: Int = 5): List<Fila> {
        if (t.height < ALTO - 130) return listOf(Fila(t.height + espacio) { c, top -> c.imprimir(t, x, top) })
        return (0 until t.lineCount).map { i ->
            val a = t.getLineTop(i)
            val h = t.getLineBottom(i) - a
            Fila(h + if (i == t.lineCount - 1) espacio else 0) { c, top ->
                c.save()
                c.clipRect(x, top, x + t.width, top + h)
                c.imprimir(t, x, top - a)
                c.restore()
            }
        }
    }

    private fun filas(s: SeccionDocumento): List<Fila> = buildList {
        when {
            s.firma != null -> {
                val f = s.firma
                val fecha = texto(f.fecha, alineacion = Layout.Alignment.ALIGN_OPPOSITE)
                val cargo = texto(f.cargo, fuerte, alineacion = centro)
                val persona = texto("${f.nombre}\nDNI N.º ${f.dni}", alineacion = centro)
                add(Fila(fecha.height + 70 + cargo.height + persona.height) { c, top ->
                    c.imprimir(fecha, IZQ, top + 6)
                    val base = top + fecha.height + 60
                    c.drawLine(195f, base.toFloat(), 414f, base.toFloat(), regla)
                    c.imprimir(cargo, IZQ, base + 5)
                    c.imprimir(persona, IZQ, base + 7 + cargo.height)
                })
            }
            s.puntos.isNotEmpty() -> {
                add(Fila(258) { c, top ->
                    c.save()
                    c.translate(IZQ.toFloat(), top.toFloat())
                    c.scale(ANCHO / 495f, ANCHO / 495f)
                    dibujarCroquis(c, s.puntos, cuerpo)
                    c.restore()
                })
                s.texto.lines().forEach { addAll(lineas(texto(it))) }
            }
            s.campos.isNotEmpty() -> for ((campo, valor) in s.campos) {
                val a = texto(campo, if (s.titulo.isBlank()) fuerte else cuerpo, 163)
                val b = texto(valor, cuerpo, 260)
                val h = maxOf(a.height, b.height)
                if (h > ALTO - 150) {
                    addAll(lineas(texto(campo, fuerte)))
                    addAll(lineas(texto(valor)))
                } else add(Fila(h + 5) { c, top ->
                    c.imprimir(a, IZQ, top)
                    c.imprimir(b, IZQ + 179, top)
                })
            }
            s.parte == PartePdf.PASOS -> s.pasos.forEachIndexed { i, paso ->
                val n = texto("${i + 1}.", fuerte, 30)
                lineas(texto(paso, cuerpo, ANCHO - 32), IZQ + 32).forEachIndexed { j, fila ->
                    add(Fila(fila.alto) { c, top ->
                        if (j == 0) c.imprimir(n, IZQ, top)
                        fila.pintar(c, top)
                    })
                }
            }
            s.parte == PartePdf.FUENTES -> guia.enlaces.forEach { (nombre, url) ->
                val referencia = if (compactar) referenciaCorta(url) else null
                if (referencia == null) {
                    addAll(lineas(texto("$nombre · $url", detalle), espacio = 4))
                } else {
                    val enlace = texto("$nombre · $referencia", tinta(regular, 10f).apply { isUnderlineText = true })
                    add(Fila(enlace.height + 5) { c, top ->
                        c.imprimir(enlace, IZQ, top)
                        enlacesPdf.add(EnlacePdf(paginaActual, top, enlace.height, url))
                    })
                }
            }
            else -> s.texto.lines().forEach {
                addAll(lineas(texto(it, justificar = !requisitos && it.length > 110), espacio = if (requisitos) 4 else 8))
            }
        }
    }

    fun generar(secciones: List<SeccionDocumento>): ByteArray {
        nueva(if (requisitos) "Hoja de requisitos" else guia.documento)
        val grupos = secciones.map { filas(it) }
        secciones.forEachIndexed { k, s ->
            val filas = grupos[k]
            if (filas.isEmpty()) return@forEachIndexed
            if (s.puntos.isNotEmpty()) nueva(s.titulo)
            fun cabecera(continua: Boolean): Fila? {
                if (s.titulo.isBlank() || s.firma != null || s.puntos.isNotEmpty()) return null
                val titulo = if (continua) "${s.titulo} · continuación" else s.titulo
                val t = texto(titulo, fuerte)
                return Fila(t.height + 6) { c, top -> c.imprimir(t, IZQ, top) }
            }
            val primera = cabecera(false)
            val total = filas.sumOf { it.alto } + (primera?.alto ?: 0)
            val proxima = secciones.getOrNull(k + 1)
            val reserva = when {
                proxima?.firma != null -> grupos[k + 1].sumOf { it.alto } + 10
                proxima?.parte == PartePdf.FUENTES -> minOf(155, grupos[k + 1].sumOf { it.alto } + 36)
                else -> 0
            }
            val minimo = when {
                reserva > 0 && total + reserva < ALTO - 100 -> total + reserva
                total <= 175 -> total
                else -> filas.first().alto + (primera?.alto ?: 0)
            }
            if (y + minimo > FIN && s.puntos.isEmpty()) nueva()
            primera?.let(::agregar)
            filas.forEachIndexed { i, fila ->
                val extra = if (i == filas.lastIndex) reserva else 0
                if (i > 0 && (y + fila.alto > FIN ||
                    (y + fila.alto + extra > FIN && fila.alto + extra < ALTO - 125))) {
                    nueva()
                    cabecera(true)?.let(::agregar)
                }
                agregar(fila)
            }
            y += if (requisitos) 7 else 12
        }
        val pdf = PdfDocument()
        return try {
            hojas.forEachIndexed { i, hoja ->
                paginaActual = i
                val pagina = pdf.startPage(PdfDocument.PageInfo.Builder(595, 842, i + 1).create())
                try {
                    val c = pagina.canvas
                    hoja.trazos.forEach { it(c) }
                    if (!formal) c.drawText(if (requisitos) "KuskaGo  ·  Hoja de consulta independiente"
                        else "KuskaGo  ·  Ficha de orientación personal", 85f, 802f, detalle)
                    if (hojas.size > 1) {
                        val pie = "Página ${i + 1} de ${hojas.size}"
                        c.drawText(pie, 524f - detalle.measureText(pie), 802f, detalle)
                    }
                } finally {
                    pdf.finishPage(pagina)
                }
            }
            val bytes = ByteArrayOutputStream().use { out -> pdf.writeTo(out); out.toByteArray() }
            if (enlacesPdf.isEmpty()) bytes else
                vincularFuentes(bytes, enlacesPdf, hojas.size)
                    ?: Impresion(guia, requisitos, compactar = false).generar(secciones)
        } finally {
            pdf.close()
        }
    }
}
