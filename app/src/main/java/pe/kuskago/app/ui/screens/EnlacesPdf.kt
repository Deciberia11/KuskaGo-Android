package pe.kuskago.app.ui.screens

import java.io.ByteArrayOutputStream
import java.net.URI

internal data class EnlacePdf(val pagina: Int, val arriba: Int, val alto: Int, val url: String)

internal fun referenciaCorta(url: String): String? {
    val uri = runCatching { URI(url) }.getOrNull() ?: return null
    if (uri.scheme != "https" || uri.userInfo != null || uri.host == null) return null
    val dominio = uri.host.removePrefix("www.")
    if (url.length < 45) return url.removePrefix("https://").removePrefix("www.")
    val codigo = Regex("""/(?:file|informes-publicaciones|normas-legales)/(\d+)""")
        .find(uri.path)?.groupValues?.get(1)
    return if (codigo == null) dominio else "$dominio · N.º $codigo"
}

// PdfDocument no expone anotaciones. Solo añadirlas a la salida propia de Skia
// con tabla clásica. En otros formatos se vuelve a imprimir la URL completa.
internal fun vincularFuentes(pdf: ByteArray, enlaces: List<EnlacePdf>, cantidad: Int): ByteArray? {
    val texto = pdf.toString(Charsets.ISO_8859_1)
    val previo = texto.substringAfterLast("startxref").substringBefore("%%EOF").trim().toIntOrNull() ?: return null
    if (!texto.startsWith("xref\n0 ", previo)) return null
    val tabla = texto.substring(previo).substringBefore("trailer").lines()
    val raiz = Regex("""/Root\s+(\d+) 0 R""").find(texto.substringAfterLast("trailer"))?.groupValues?.get(1) ?: return null
    val total = tabla[1].substringAfter("0 ").trim().toIntOrNull() ?: return null
    if (tabla.size < total + 2) return null
    val paginas = mutableMapOf<Int, String>()
    for (id in 1 until total) {
        val pos = tabla[id + 2].take(10).toIntOrNull() ?: return null
        val inicio = "$id 0 obj\n<</Type /Page\n"
        if (!texto.startsWith(inicio, pos)) continue
        val fin = texto.indexOf("endobj", pos)
        if (fin < 0) return null
        val pagina = texto.substring(pos, fin).trimEnd()
        if (!pagina.endsWith(">>") || "/Annots" in pagina) return null
        paginas[id] = pagina.dropLast(2)
    }
    if (paginas.size != cantidad) return null
    // Respetar el orden del árbol de páginas aunque los objetos no sean consecutivos.
    val kids = Regex("""/Kids\s*\[([^]]+)]""").findAll(texto).singleOrNull() ?: return null
    val orden = Regex("""(\d+) 0 R""").findAll(kids.groupValues[1]).map { it.groupValues[1].toInt() }.toList()
    if (orden.size != cantidad || orden.toSet() != paginas.keys) return null
    val salida = ByteArrayOutputStream()
    salida.write(pdf)
    fun escribir(s: String) = salida.write(s.toByteArray(Charsets.ISO_8859_1))
    escribir("\n")
    val posiciones = sortedMapOf<Int, Int>()
    for ((indice, grupo) in enlaces.groupBy { it.pagina }) {
        val id = orden.getOrNull(indice) ?: return null
        posiciones[id] = salida.size()
        escribir(paginas.getValue(id) + "\n/Annots [\n")
        for (enlace in grupo) {
            val y = 842 - enlace.arriba
            val uri = URI(enlace.url).toASCIIString().replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)")
            escribir("<</Type /Annot /Subtype /Link /Rect [85 ${y - enlace.alto} 524 $y] " +
                "/Border [0 0 0] /A <</S /URI /URI ($uri)>>>>\n")
        }
        escribir("]>>\nendobj\n")
    }
    val xref = salida.size()
    escribir("xref\n")
    for ((id, pos) in posiciones) escribir("$id 1\n${pos.toString().padStart(10, '0')} 00000 n \n")
    escribir("trailer\n<</Size $total /Root $raiz 0 R /Prev $previo>>\nstartxref\n$xref\n%%EOF\n")
    return salida.toByteArray()
}
