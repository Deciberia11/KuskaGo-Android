package pe.kuskago.app.ui.screens

internal data class FutPreparado(val respuestas: RespuestasPdf, val pendientes: List<String>)

// Solo solicitudes de constancia. Cada plantilla tiene su propio sistema de coordenadas.
internal enum class FutMunicipal(val distrito: String, val provincia: String, val departamento: String,
                                 val archivo: String, val completarAMano: String) {
    // Ficha 67140, publicación 5689372, archivo 6525653.
    SUPE("Supe", "Barranca", "Lima", "supe_fut.pdf",
        "Revisa la casilla de constancia de posesión. Completa domicilio, teléfono, ubicación y características del inmueble según corresponda. Lee la declaración antes de fechar y firmar."),
    // Ficha 89821, publicación 6707604, archivo 7977191.
    POCOLLAY("Pocollay", "Tacna", "Tacna", "pocollay_fut.pdf",
        "El modelo municipal lleva un lema de 2025. Confirma su vigencia. Completa distrito, provincia y departamento de tu domicilio, fecha, celular, anexos y firma."),
    // Ficha 22425, publicación 3044138, archivo 3171009.
    CELENDIN("Celendin", "Celendin", "Cajamarca", "celendin_fut.pdf",
        "Completa el teléfono, distrito, provincia y departamento de tu domicilio, anexos, folios, lugar, fecha y firma a mano."),
    LAMAS("Lamas", "Lamas", "San Martín", "lamas_fut.pdf",
        "Revisa la declaración jurada y completa los anexos, el recibo si corresponde, el lugar, la fecha y la firma o huella."),
    SUNAMPE("Sunampe", "Chincha", "Ica", "sunampe_fut.pdf",
        "Escribe primero los apellidos en el campo de nombres. Completa teléfono, correo, fecha, anexos y firma del titular a mano."),
    COCACHACRA("Cocachacra", "Islay", "Arequipa", "cocachacra_fut.pdf",
        "Completa el correo, teléfono, anexos, fecha y firma a mano."),
    // Ficha 10769, archivo municipal 1256418. El ubigeo omite la tilde.
    DEAN_VALDIVIA("Dean Valdivia", "Islay", "Arequipa", "dean_valdivia_fut.pdf",
        "Si eres titular de la posesión, indícalo a mano en las líneas libres. Completa la fecha y firma."),
    TAMARINDO("Tamarindo", "Paita", "Piura", "tamarindo_fut.pdf",
        "Completa los datos territoriales de tu domicilio, contacto, anexos, folios, lugar, fecha y firma a mano.");

    val nombreDistrito get() = when (this) {
        DEAN_VALDIVIA -> "Deán Valdivia"
        CELENDIN -> "Celendín"
        else -> distrito
    }

    fun corresponde(datos: Map<String, String>) = datos["departamento"] == departamento &&
        datos["provincia"] == provincia && datos["distrito"] == distrito

    fun prepararConAvisos(datos: Map<String, String>): FutPreparado {
        require(corresponde(datos))
        val pendientes = mutableListOf<String>()
        fun dato(id: String) = datos.getValue(id).textoTramite().trim().also { require(it.isNotEmpty()) }
        val servicio = when (dato("servicio")) {
            "Ambos" -> "agua, desagüe y electricidad"
            "Agua y desagüe" -> "agua y desagüe"
            "Electricidad" -> "electricidad"
            else -> error("Servicio desconocido")
        }
        val respuestas = RespuestasPdf()
        fun cabe(texto: String, ancho: Int) = RespuestasPdf.cabeEnNuevePuntos(texto, ancho) &&
            RespuestasPdf.error(texto, ancho) == null
        fun campo(texto: String, x: Int, y: Int, ancho: Int) {
            require(RespuestasPdf.cabeEnNuevePuntos(texto, ancho))
            respuestas.escribir(texto, x, y, ancho)
        }
        fun personal(id: String, x: Int, y: Int, ancho: Int) {
            val valor = dato(id)
            if (cabe(valor, ancho)) campo(valor, x, y, ancho)
            else if (id == "nombre") {
                if ("nombres y apellidos" !in pendientes) pendientes.add("nombres y apellidos")
            } else pendientes.add("domicilio del usuario")
        }
        fun dividir(texto: String, primero: Int, resto: Int): List<String> {
            val filas = mutableListOf<String>()
            for (palabra in texto.split(Regex("\\s+"))) {
                val propuesta = "${filas.lastOrNull().orEmpty()} $palabra".trim()
                val ancho = if (filas.size <= 1) primero else resto
                if (filas.isEmpty() || !RespuestasPdf.cabeEnNuevePuntos(propuesta, ancho)) {
                    filas.add(palabra)
                } else filas[filas.lastIndex] = propuesta
            }
            return filas
        }

        when (this) {
            SUPE -> {
                personal("nombre", 37, 730, 194)
                campo(dato("dni"), 260, 730, 88)
                personal("domicilio", 417, 730, 126)
                campo("X", 308, 650, 10)
            }
            POCOLLAY -> {
                campo("Constancia de posesión para acceder a servicios básicos", 255, 724, 291)
                personal("nombre", 88, 638, 349)
                campo(dato("dni"), 85, 623, 69)
                personal("domicilio", 238, 623, 307)
                personal("nombre", 201, 202, 175)
                campo(dato("dni"), 226, 162, 149)
            }
            CELENDIN -> {
                // En este modelo los rótulos 2, 3 y 4 están debajo de sus espacios de escritura.
                campo("Constancia de posesión para", 179, 676, 186)
                campo("acceso a servicios básicos", 179, 657, 186)
                campo("Municipalidad Provincial de Celendín", 33, 606, 498)
                personal("nombre", 33, 577, 498)
                personal("domicilio", 33, 515, 498)
                campo(dato("dni"), 105, 545, 62)
            }
            LAMAS -> {
                campo("Constancia de posesión para acceder a servicios básicos", 233, 675, 343)
                val nombre = dividir(dato("nombre"), 127, 137)
                if (nombre.size <= 2 && cabe(nombre.first(), 127) && cabe(nombre.last(), 137)) {
                    campo(nombre.first(), 161, 608, 127)
                    if (nombre.size == 2) campo(nombre.last(), 44, 592, 137)
                } else pendientes.add("nombres y apellidos")
                personal("domicilio", 44, 577, 244)
                campo(dato("dni"), 56, 546, 116)
                campo("Alcaldía de la Municipalidad Provincial de Lamas", 44, 165, 244)
            }
            SUNAMPE -> {
                campo("Constancia de posesión para acceder a servicios básicos", 107, 635, 295)
                campo("X", 60, 532, 8)
                campo(dato("dni"), 203, 531, 90)
                personal("nombre", 54, 494, 508)
                personal("domicilio", 54, 457, 508)
                campo(dato("dni"), 438, 48, 123)
            }
            DEAN_VALDIVIA -> {
                campo("Constancia de posesión para", 362, 637, 158)
                campo("acceder a servicios básicos", 362, 612, 158)
                personal("nombre", 245, 499, 274)
                campo(dato("dni"), 143, 473, 80)
                val domicilio = dato("domicilio")
                if (cabe(domicilio, 186)) campo(domicilio, 335, 473, 186)
                else personal("domicilio", 87, 447, 434)
            }
            COCACHACRA -> {
                personal("nombre", 46, 557, 343)
                campo(dato("dni"), 430, 557, 121)
                personal("domicilio", 118, 514, 436)
                campo("Constancia de posesión para acceder a servicios básicos", 108, 414, 446)
            }
            TAMARINDO -> {
                campo("Solicito constancia de posesión", 34, 665, 260)
                campo("para acceder a servicios básicos.", 34, 652, 260)
                campo("Municipalidad Distrital de Tamarindo", 34, 596, 520)
                personal("nombre", 34, 534, 520)
                campo(dato("dni"), 34, 492, 186)
                personal("domicilio", 34, 450, 520)
            }
        }
        val provinciaImpresa = if (this == CELENDIN) "Celendín" else provincia
        val texto = "Solicito la constancia de posesión para acceder a $servicio. " +
            "El predio se encuentra ubicado en ${dato("direccion")}, distrito de $nombreDistrito, " +
            "provincia de $provinciaImpresa, departamento de $departamento."
        val anchoLinea = when (this) {
            SUPE -> 522
            POCOLLAY -> 472
            CELENDIN -> 498
            DEAN_VALDIVIA -> 434
            LAMAS -> 244
            else -> 505
        }
        val lineas = dividir(texto, anchoLinea, anchoLinea)
        // Escribir el párrafo completo o reservar todo el espacio para llenado manual.
        fun fundamento(maximo: Int, x: Int, y: Int, paso: Double) {
            if (lineas.size > maximo || lineas.any { !cabe(it, anchoLinea) }) {
                pendientes.add("fundamentación del pedido")
                return
            }
            lineas.forEachIndexed { i, linea -> campo(linea, x, y - (i * paso).toInt(), anchoLinea) }
        }
        when (this) {
            SUPE -> fundamento(2, 36, 512, 22.0)
            POCOLLAY -> fundamento(9, 72, 577, 15.4)
            CELENDIN -> fundamento(8, 33, 460, 16.32)
            LAMAS -> fundamento(5, 44, 434, 13.5)
            SUNAMPE -> fundamento(8, 54, 298, 17.5)
            DEAN_VALDIVIA -> fundamento(5, 87, 395, 25.9)
            COCACHACRA -> fundamento(12, 46, 354, 14.25)
            TAMARINDO -> fundamento(5, 35, 318, 15.0)
        }
        return FutPreparado(respuestas, pendientes)
    }

    // Los consumidores sin espacio para avisos solo deben recibir formatos completos.
    fun preparar(datos: Map<String, String>): RespuestasPdf =
        prepararConAvisos(datos).also { require(it.pendientes.isEmpty()) }.respuestas

    fun completar(plantilla: ByteArray, respuestas: RespuestasPdf) =
        respuestas.completar(plantilla) { "%KUSKAGO-$name\n" }
}
