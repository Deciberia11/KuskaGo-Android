package pe.kuskago.app.ui.screens

import java.net.URLEncoder

// MEF, anexos B3 y B4 del Programa de Incentivos, tramo I de 2024, clases A y B.
// Solo se listan los cercados cuyo distrito no coincide literalmente con la provincia
// en pension65_ubigeo.tsv. La clave incluye el departamento para evitar homónimos.
// https://mef.gob.pe/contenidos/presu_publ/migl/compromiso_3_Metas_tramo_I_2024_MINAM.pdf
// https://www.mef.gob.pe/contenidos/presu_publ/migl/compromiso_4_Metas_Tramo_I_2024_MVCS_indic_4_1.pdf
private val capitales = mapOf(
    "Amazonas/Bongara" to "Jumbilla",
    "Amazonas/Condorcanqui" to "Nieva",
    "Amazonas/Luya" to "Lamud",
    "Amazonas/Rodriguez de Mendoza" to "San Nicolas",
    "Amazonas/Utcubamba" to "Bagua Grande",
    "Apurímac/Aymaraes" to "Chalhuanca",
    "Apurímac/Cotabambas" to "Tambobamba",
    "Apurímac/Grau" to "Chuquibambilla",
    "Arequipa/Castilla" to "Aplao",
    "Arequipa/Caylloma" to "Chivay",
    "Arequipa/Condesuyos" to "Chuquibamba",
    "Arequipa/Islay" to "Mollendo",
    "Arequipa/La Unión" to "Cotahuasi",
    "Ayacucho/Huamanga" to "Ayacucho",
    "Ayacucho/Huanca Sancos" to "Sancos",
    "Ayacucho/La Mar" to "San Miguel",
    "Ayacucho/Lucanas" to "Puquio",
    "Ayacucho/Parinacochas" to "Coracora",
    "Ayacucho/Paucar del Sara Sara" to "Pausa",
    "Ayacucho/Sucre" to "Querobamba",
    "Ayacucho/Victor Fajardo" to "Huancapi",
    "Cajamarca/Hualgayoc" to "Bambamarca",
    "Cajamarca/San Marcos" to "Pedro Galvez",
    "Cusco/Canas" to "Yanaoca",
    "Cusco/Canchis" to "Sicuani",
    "Cusco/Chumbivilcas" to "Santo Tomas",
    "Cusco/La Convención" to "Santa Ana",
    "Cusco/Quispicanchi" to "Urcos",
    "Huancavelica/Angaraes" to "Lircay",
    "Huancavelica/Tayacaja" to "Pampas",
    "Huánuco/Dos de Mayo" to "La Union",
    "Huánuco/Huamalies" to "Llata",
    "Huánuco/Lauricocha" to "Jesus",
    "Huánuco/Leoncio Prado" to "Rupa-Rupa",
    "Huánuco/Marañón" to "Huacrachuco",
    "Huánuco/Pachitea" to "Panao",
    "Huánuco/Yarowilca" to "Chavinillo",
    "Ica/Chincha" to "Chincha Alta",
    "Junín/Concepción" to "Concepcion",
    "Junín/Yauli" to "La Oroya",
    "La Libertad/Gran Chimu" to "Cascas",
    "La Libertad/Pacasmayo" to "San Pedro de Lloc",
    "La Libertad/Pataz" to "Tayabamba",
    "La Libertad/Sanchez Carrion" to "Huamachuco",
    "Lima/Cañete" to "San Vicente de Cañete",
    "Lima/Huarochiri" to "Matucana",
    "Lima/Huaura" to "Huacho",
    "Loreto/Alto Amazonas" to "Yurimaguas",
    "Loreto/Datem del Marañon" to "Barranca",
    "Loreto/Loreto" to "Nauta",
    "Loreto/Mariscal Ramon Castilla" to "Ramon Castilla",
    "Loreto/Maynas" to "Iquitos",
    "Loreto/Ucayali" to "Contamana",
    "Madre de Dios/Tahuamanu" to "Iñapari",
    "Moquegua/General Sanchez Cerro" to "Omate",
    "Moquegua/Mariscal Nieto" to "Moquegua",
    "Pasco/Daniel Alcides Carrión" to "Yanahuanca",
    "Pasco/Pasco" to "Chaupimarca",
    "Piura/Morropon" to "Chulucanas",
    "Piura/Talara" to "Pariñas",
    "Puno/Carabaya" to "Macusani",
    "Puno/Chucuito" to "Juli",
    "Puno/El Collao" to "Ilave",
    "Puno/Melgar" to "Ayaviri",
    "Puno/San Antonio de Putina" to "Putina",
    "Puno/San Roman" to "Juliaca",
    "San Martín/El Dorado" to "San Jose de Sisa",
    "San Martín/Huallaga" to "Saposoa",
    "San Martín/Mariscal Caceres" to "Juanjui",
    "San Martín/San Martin" to "Tarapoto",
    "Tacna/Jorge Basadre" to "Locumba",
    "Tumbes/Contralmirante Villar" to "Zorritos",
    "Ucayali/Atalaya" to "Raimondi",
    "Ucayali/Coronel Portillo" to "Calleria",
    "Áncash/Antonio Raymondi" to "Llamellin",
    "Áncash/Asunción" to "Chacas",
    "Áncash/Bolognesi" to "Chiquian",
    "Áncash/Carlos F. Fitzcarrald" to "San Luis",
    "Áncash/Huaylas" to "Caraz",
    "Áncash/Mariscal Luzuriaga" to "Piscobamba",
    "Áncash/Pallasca" to "Cabana",
    "Áncash/Santa" to "Chimbote",
)

// Mantener las claves originales del ubigeo al consultar el catálogo.
internal fun String.nombreGeografico(): String = when (this) {
    "Mochumi" -> "Mochumí"
    "Municipalidad Distrital de Mochumi" -> "Municipalidad Distrital de Mochumí"
    "Mariano Damaso Beraun" -> "Mariano Dámaso Beraún"
    "Municipalidad Distrital de Mariano Damaso Beraun" -> "Municipalidad Distrital de Mariano Dámaso Beraún"
    "Celendin" -> "Celendín"
    "Municipalidad Provincial de Celendin" -> "Municipalidad Provincial de Celendín"
    "Dean Valdivia" -> "Deán Valdivia"
    "Municipalidad Distrital de Dean Valdivia" -> "Municipalidad Distrital de Deán Valdivia"
    else -> this
}

internal fun municipalidad(datos: Map<String, String>): String {
    val dep = datos["departamento"].orEmpty()
    val prov = datos["provincia"].orEmpty()
    val dist = datos["distrito"].orEmpty()
    return when {
        dep.isBlank() || prov.isBlank() || dist.isBlank() -> "Municipalidad competente"
        dep == "Lima" && prov == "Lima" && dist == "Lima" -> "Municipalidad Metropolitana de Lima"
        dist == (capitales["$dep/$prov"] ?: prov) -> "Municipalidad Provincial de ${prov.nombreGeografico()}"
        else -> "Municipalidad Distrital de ${dist.nombreGeografico()}"
    }
}

// Solo términos públicos de ubicación. Nunca incluir la dirección del predio ni datos personales.
internal fun buscarTupa(entidad: String, departamento: String, provincia: String): String {
    val termino = listOf("TUPA", entidad, provincia.nombreGeografico(), departamento).filter { it.isNotBlank() && !entidad.endsWith("de $it") }.distinct().joinToString(" ")
    return "https://www.gob.pe/busquedas?term=" + URLEncoder.encode(termino, "UTF-8")
}
