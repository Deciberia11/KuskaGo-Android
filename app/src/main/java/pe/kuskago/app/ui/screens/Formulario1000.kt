package pe.kuskago.app.ui.screens

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import java.time.format.TextStyle
import java.util.Locale

// Anexo, pág. 3 de la RDE 000087-2024-MIDIS-P65-DE. Coordenadas PDF en puntos.
// https://cdn.www.gob.pe/uploads/document/file/7142749/6130657-resolucion-de-direccion-ejecutiva-000087-2024-de.pdf?v=1730162576
internal object Formulario1000 {
    data class Campo(val clave: String, val titulo: String, val x: Int, val y: Int,
                     val ancho: Int, val obligatorio: Boolean = false)

    val grupos = listOf("Datos personales", "Lugar de residencia", "Dirección del domicilio", "Lugar y fecha de firma")
    val campos = listOf(
        listOf(
            Campo("nombre", "Nombres y apellidos", 84, 682, 360, true),
            Campo("dni", "DNI", 188, 667, 109, true),
            Campo("nacimiento", "Fecha de nacimiento", 0, 0, 0, true)
        ),
        listOf(
            Campo("departamento", "Departamento", 64, 638, 131, true),
            Campo("provincia", "Provincia", 211, 638, 159, true),
            Campo("distrito", "Distrito", 385, 638, 151, true),
            Campo("centro", "Centro poblado", 64, 611, 243),
            Campo("caserio", "Caserío o anexo", 325, 611, 211)
        ),
        listOf(
            Campo("tipo", "Tipo de vía", 64, 583, 72),
            Campo("via", "Nombre de vía", 154, 583, 203),
            Campo("puerta", "Número de puerta", 374, 583, 76),
            Campo("interior", "Interior", 465, 583, 67),
            Campo("urbanizacion", "Urbanización, asociación o AA. HH.", 64, 554, 235),
            Campo("manzana", "Manzana y lote", 314, 554, 195),
            Campo("referencia", "Referencia", 64, 525, 426)
        ),
        listOf(
            Campo("localidad", "Localidad de firma", 218, 203, 103, true),
            Campo("fecha", "Fecha de firma", 0, 0, 0, true)
        )
    )
    val formato = DateTimeFormatter.ofPattern("dd/MM/uuuu").withResolverStyle(ResolverStyle.STRICT)
    private val esp = Locale("es", "PE")
    private fun limpio(s: String) = s.trim().textoTramite()

    fun error(c: Campo, respuesta: String): String? {
        val s = limpio(respuesta)
        if (s.isEmpty()) return if (c.obligatorio) "Completa este dato." else null
        if (c.clave == "dni" && !s.matches(Regex("[0-9]{8}"))) return "El DNI debe tener 8 dígitos."
        if (c.ancho == 0) {
            val fecha = runCatching { LocalDate.parse(s, formato) }.getOrNull()
                ?: return "Usa una fecha válida en formato DD/MM/AAAA."
            if (c.clave == "nacimiento" && (fecha.year < 1900 || fecha > LocalDate.now())) return "Revisa el año de nacimiento."
            if (c.clave == "fecha" && fecha.year !in 2000..2099) return "El formulario admite años de 2000 a 2099."
            if (c.clave == "fecha" && fecha > LocalDate.now()) return "La fecha de firma no puede ser posterior a hoy."
        } else {
            return RespuestasPdf.error(s, c.ancho)
        }
        return null
    }

    fun generar(plantilla: ByteArray, datos: Map<String, String>): ByteArray {
        val pdf = RespuestasPdf()
        for (c in campos.flatten()) {
            val s = limpio(datos[c.clave].orEmpty())
            require(error(c, s) == null)
            if (c.ancho > 0) pdf.escribir(s, c.x, c.y, c.ancho)
            else {
                val date = LocalDate.parse(s, formato)
                val mes = date.month.getDisplayName(TextStyle.FULL, esp)
                if (c.clave == "nacimiento") {
                    pdf.escribir(date.dayOfMonth.toString(), 460, 667, 36)
                    pdf.escribir(mes, 66, 652, 84)
                    pdf.escribir(date.year.toString(), 187, 652, 62)
                } else {
                    pdf.escribir(date.dayOfMonth.toString(), 343, 203, 28)
                    pdf.escribir(mes, 419, 203, 65)
                    pdf.escribir(date.year.toString().takeLast(2), 519, 203, 20)
                }
            }
        }
        return pdf.completar(plantilla) { "%KUSKA1000\n" }
    }
}
