package pe.kuskago.app.ui.screens

// RDE 087-2021-COFOPRI/DE, páginas 6-10. Copia para rellenar sin los vistos de la resolución.
// https://cdn.www.gob.pe/uploads/document/file/1997696/RD%20N%C2%BA%20D000087-2021-DE.pdf.pdf
internal object AnexoCofopri {
    const val opcion = "Solicitud colectiva de posesión informal (COFOPRI)"
    private const val fuente = "https://www.gob.pe/institucion/cofopri/normas-legales/2007841-087-2021-cofopri-de"

    fun guia(inicio: Pair<String, List<Pregunta>>): Guia {
        fun representante(n: Int) = "Representante $n" to listOf(
            Pregunta("rep$n", "Nombres y apellidos", espacioPdf = 200),
            Pregunta("dniRep$n", "DNI del representante"),
            Pregunta("cargo$n", "Cargo", espacioPdf = 80)
        )
        return Guia("Registro de terreno", "COFOPRI", "Anexo 1 - Posesiones informales",
            listOf(
                "Solicitud colectiva para posesiones informales. Confirma con la oficina zonal si corresponde a tu comunidad antes de firmar.",
                "El modelo declara más de diez años de posesión y exige dos representantes. Revisa todas las declaraciones juradas del anexo antes de presentarlo.",
                "Después de imprimir, completa el croquis, las pruebas, las declaraciones, la fecha, las firmas y el padrón. El anexo indica que deben suscribir al menos el 50 % de los pobladores según los lotes ocupados."
            ),
            listOf("Consultar resolución y anexos" to fuente, "Consultar COFOPRI" to "https://www.gob.pe/cofopri"),
            listOf(inicio, "Datos de la solicitud colectiva" to listOf(
                Pregunta("oficina", "Oficina zonal", espacioPdf = 261),
                Pregunta("comun", "Domicilio común", espacioPdf = 233),
                Pregunta("telefono", "Teléfono", espacioPdf = 80),
                Pregunta("correo", "Correo electrónico", espacioPdf = 148)
            ), "Identificación del predio matriz" to listOf(
                Pregunta("pueblo", "Denominación de la posesión informal", espacioPdf = 216),
                Pregunta("sector", "Grupo, etapa o sector", espacioPdf = 154),
                Pregunta("lotes", "Número de lotes"),
                Pregunta("metros", "Área aproximada en m²", espacioPdf = 180),
                Pregunta("departamento", "Departamento", espacioPdf = 120),
                Pregunta("provincia", "Provincia", espacioPdf = 142),
                Pregunta("distrito", "Distrito", espacioPdf = 165)
            ), representante(1), representante(2)), colectivo = true)
    }

    fun generar(plantilla: ByteArray, datos: Map<String, String>): ByteArray {
        val pdf = RespuestasPdf()
        fun dato(id: String) = datos.getValue(id).trim()
        require(dato("dniRep1") != dato("dniRep2"))
        pdf.escribir(dato("oficina"), 253, 640, 261)
        pdf.escribir(dato("comun"), 94, 596, 233)
        pdf.escribir(dato("telefono"), 407, 596, 80)
        pdf.escribir(dato("correo"), 154, 583, 148)
        listOf("pueblo", "sector", "lotes", "metros", "distrito", "provincia", "departamento")
            .forEachIndexed { i, id ->
                val valor = dato(id) + if (id == "metros") " m²" else ""
                pdf.escribir(valor, 310, 400 - (i * 32.5).toInt(), 216)
            }
        for (n in 1..2) {
            val y = if (n == 1) 108 else 86
            pdf.escribir(dato("rep$n"), 150, y, 200, 3)
            pdf.escribir(dato("dniRep$n"), 379, y, 60, 3)
            pdf.escribir(dato("cargo$n"), 447, y, 80, 3)
        }
        pdf.escribir(dato("pueblo"), 172, 621, 350, 5)
        pdf.escribir(dato("distrito"), 151, 609, 165, 5)
        pdf.escribir(dato("provincia"), 389, 609, 142, 5)
        pdf.escribir(dato("departamento"), 191, 596, 120, 5)
        pdf.escribir(dato("sector"), 374, 596, 154, 5)
        return pdf.completar(plantilla) { "%KGCOF$it\n" }
    }
}
