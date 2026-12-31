package pe.kuskago.app.ui.screens

// Plantillas vectoriales con fuente /Answer (Helvetica WinAnsi) y flujos reservados de 8192 bytes.
internal class RespuestasPdf {
    companion object {
        private val encoding = charset("windows-1252")

        // Anchos en milésimas de em, con margen para símbolos poco frecuentes.
        private fun ancho(s: String) = s.fold(0) { total, c -> total +
            when (c) {
                in "il" -> 222
                in " .,;:!IÍÌÎÏíìîï'jtfr-/()[]" -> 334
                in "cksvxyz" -> 500
                in "0123456789abdeghnopquñáéóúüL" -> 556
                in "FTZ" -> 612
                in "ABEKPSVXYÁÉ" -> 667
                in "CDHNRUÑÚ" -> 722
                in "GOQÓw" -> 778
                in "Mm" -> 833
                'W' -> 944
                else -> 1020
            }
        }

        fun cabeEnNuevePuntos(texto: String, espacio: Int) = ancho(texto) * 9L <= espacio * 1000L

        fun error(texto: String, espacio: Int): String? = when {
            texto.any { it.isISOControl() } || !encoding.newEncoder().canEncode(texto) ->
                "Revisa los caracteres del texto."
            ancho(texto) * 6L > espacio * 1000L ->
                "El texto no cabe en el formulario. Abrevia este dato."
            else -> null
        }
    }

    private data class Linea(val s: String, val x: Int, val y: Int, val espacio: Int, val pagina: Int)
    private val lineas = mutableListOf<Linea>()

    fun escribir(texto: String, x: Int, y: Int, espacio: Int, pagina: Int = 1) {
        val s = texto.trim().textoTramite()
        if (s.isEmpty()) return
        require(error(s, espacio) == null)
        lineas.add(Linea(s, x, y, espacio, pagina))
    }

    fun completar(plantilla: ByteArray, marca: (Int) -> String): ByteArray {
        val original = plantilla.toString(Charsets.ISO_8859_1)
        val resultado = plantilla.copyOf()
        // Un único cuerpo en todo el documento, redondeado hacia abajo a décimas de punto.
        val decimas = minOf(90, lineas.minOf { it.espacio * 10000 / ancho(it.s) })
        val puntos = "${decimas / 10}.${decimas % 10}"
        for ((pagina, filas) in lineas.groupBy { it.pagina }) {
            val etiqueta = marca(pagina)
            val inicio = original.indexOf(etiqueta)
            require(inicio >= 0 && inicio == original.lastIndexOf(etiqueta))
            val flujo = buildString {
                append("q 0 g BT /Answer $puntos Tf\n")
                for (fila in filas) {
                    val literal = fila.s.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)")
                    append("1 0 0 1 ${fila.x} ${fila.y} Tm ($literal) Tj\n")
                }
                append("ET Q\n")
            }.toByteArray(encoding)
            require(flujo.size <= 8192 - etiqueta.length)
            flujo.copyInto(resultado, inicio + etiqueta.length)
        }
        return resultado
    }
}
