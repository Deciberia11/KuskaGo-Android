package pe.kuskago.app.ui.screens

internal enum class Carta(val opcion: String) {
    EMPADRONAMIENTO("Carta poder simple para empadronamiento"),
    LICENCIA("Carta poder simple para licencia de persona natural");

    fun guiaCarta(
        entidad: String, inicio: Pair<String, List<Pregunta>>, lugar: List<Pregunta>,
        titular: List<Pregunta>, enlaces: List<Pair<String, String>>
    ): Guia {
        val terreno = this == EMPADRONAMIENTO
        return Guia(
            if (terreno) "Registro de terreno" else "Licencia de funcionamiento", entidad, opcion,
            listOf(
                if (terreno) "Solo para una visita de empadronamiento de COFOPRI cuando el titular no pueda asistir."
                else "Para una persona natural que encarga la presentación de su solicitud. Verifica que tu municipalidad admita carta poder simple.",
                "Revisa el alcance del poder, imprime y firma en papel. Adjunta los documentos que pida la entidad."
            ), enlaces, listOf(
                inicio,
                "Ubicación" to lugar + Pregunta("direccion", if (terreno) "Dirección del predio" else "Dirección del local"),
                "Titular" to titular + Pregunta("domicilio", "Domicilio del titular"),
                "Representante" to listOf(Pregunta("apoderado", "Nombres y apellidos"),
                    Pregunta("dniRepresentante", "DNI del representante"),
                    Pregunta("localidadFirma", "Localidad de firma"))
            ), carta = this
        )
    }

    fun contenido(entidad: String, datos: Map<String, String>, fecha: String): List<SeccionDocumento> {
        fun dato(k: String) = datos.getValue(k).trim().textoTramite()
        val ubicacion = listOf("direccion","distrito","provincia","departamento").joinToString(", ", transform = ::dato)
        val alcance = if (this == EMPADRONAMIENTO)
            "representarme ante COFOPRI únicamente durante el empadronamiento del predio ubicado en $ubicacion."
        else "presentar ante la municipalidad mi solicitud de licencia de funcionamiento y sus anexos para el local ubicado en $ubicacion."
        return listOf(
            SeccionDocumento("A la atención de $entidad", "Yo, ${dato("nombre")}, con DNI N.º ${dato("dni")} y domicilio en ${dato("domicilio")}, otorgo poder simple a ${dato("apoderado")}, con DNI N.º ${dato("dniRepresentante")}, para $alcance"),
            SeccionDocumento("Alcance", "La autorización se limita a la gestión indicada y no incluye la disposición de bienes ni la delegación de este poder."),
            firmaDocumento("${dato("localidadFirma")}, $fecha", "Firma del titular", dato("nombre"), dato("dni"))
        )
    }
}
