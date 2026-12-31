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
        val terreno = this == EMPADRONAMIENTO
        val objeto = if (terreno) "Representación durante el empadronamiento del predio"
            else "Presentación de la solicitud de licencia de funcionamiento"
        val gestion = if (terreno) "representarme únicamente durante la visita de empadronamiento de COFOPRI"
            else "presentar en mi representación la solicitud de licencia de funcionamiento y sus anexos"
        val ubicacion = "${dato("direccion")}, distrito de ${dato("distrito").nombreGeografico()}, " +
            "provincia de ${dato("provincia").nombreGeografico()}, departamento de ${dato("departamento")}"
        return listOf(
            bloque("", listOf("Destinatario" to entidad, "Asunto" to objeto)),
            SeccionDocumento("", "Yo, ${dato("nombre")}, con DNI N.º ${dato("dni")} y domicilio en ${dato("domicilio")}, otorgo poder simple a ${dato("apoderado")}, con DNI N.º ${dato("dniRepresentante")}, para $gestion."),
            SeccionDocumento(if (terreno) "Ubicación del predio" else "Ubicación del establecimiento", ubicacion),
            SeccionDocumento("Alcance", "La autorización se limita a la gestión indicada y no incluye la disposición de bienes ni la delegación de este poder."),
            firmaDocumento("${dato("localidadFirma")}, $fecha", "Firma del titular", dato("nombre"), dato("dni"))
        )
    }
}
