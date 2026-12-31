package pe.kuskago.app.ui.screens

import java.text.Normalizer
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle

// Algunos teclados envían la n y la virgulilla como dos caracteres.
internal fun String.textoTramite() = Normalizer.normalize(this, Normalizer.Form.NFC)

internal data class Pregunta(
    val id: String, val titulo: String, val opciones: List<String>? = null,
    val clave: String? = null, val opcional: Boolean = false, val espacioPdf: Int? = null
) {
    val fecha get() = id.startsWith("fecha")
    val digitos get() = when (id) {
        "dni", "dniRepresentante", "dniConyuge", "dniRep1", "dniRep2", "dniCesionario", "dniFirma" -> 8
        "lotes" -> 8
        "ruc", "rucCesionario" -> 11
        else -> 0
    }

    fun error(valor: String, hoy: LocalDate): String? {
        val v = valor.trim()
        if (id == "puntosPlano") return validarPuntos(v)
        if (id in listOf("refA", "refB") && v.length > 60) return "Usa hasta 60 caracteres."
        if (v.isEmpty()) return if (opcional) null else "Completa este dato."
        if (espacioPdf != null) RespuestasPdf.error(v.textoTramite(), espacioPdf)?.let { return it }
        if (opciones != null && v !in opciones) return "Selecciona una opción."
        if (digitos > 0 && (v.any { it !in '0'..'9' } || v.length > digitos)) return "Revisa el número."
        if (id in listOf("riesgoInicial", "riesgoNuevo") && v !in listOf("Bajo", "Medio"))
            return "El Anexo 3 solo contempla riesgo bajo o medio. Consulta a tu municipalidad antes de continuar."
        if (id == "metros" && (!v.matches(Regex("""[0-9]+([.,][0-9]+)?""")) ||
            v.replace(',', '.').toBigDecimal().signum() <= 0)) return "Indica un área mayor que cero en m²."
        if (id == "correo" && !v.matches(Regex("""[^\s@]+@[^\s@]+\.[^\s@]+"""))) return "Revisa el correo."
        if (id == "telefono" && (v.count { it in '0'..'9' } < 6 || v.any { it !in "0123456789 +()-" })) return "Revisa el teléfono."
        if (id == "firmas" && v != "Sí") return "Reúne la firma de todos los colindantes antes de continuar."
        if (id == "plano" && v == "Aún no") return "Prepara el plano que corresponda a tu predio para adjuntarlo por separado."
        if (id == "lotes" && (v.toIntOrNull() ?: 0) <= 0) return "Indica un número de lotes mayor que cero."
        if (id != "lotes" && digitos in listOf(8, 11) && v.length != digitos) return "Se necesitan $digitos dígitos."
        if (fecha) {
            val dia = runCatching { LocalDate.parse(v, fechaTramite) }.getOrNull()
                ?: return "Escribe una fecha válida (DD/MM/AAAA)."
            if (dia.year < 1 || dia > hoy) return "Revisa la fecha. No puede ser futura."
        }
        return null
    }
}

internal val fechaTramite = DateTimeFormatter.ofPattern("dd/MM/uuuu").withResolverStyle(ResolverStyle.STRICT)
internal data class Guia(
    val titulo: String, val entidad: String, val documento: String,
    val indicaciones: List<String>, val enlaces: List<Pair<String, String>>,
    val grupos: List<Pair<String, List<Pregunta>>>, val solicitud: Boolean = false,
    val colectivo: Boolean = false, val anexoLicencia: Int? = null, val carta: Carta? = null,
    val puntosSolicitud: Int? = null, val mencionaPlanoTecnico: Boolean = false,
    val inicioLocal: Int? = null
)

private const val VES = "Villa El Salvador"
private const val TUPA = "https://www.gob.pe/institucion/munivillaelsalvador/normas-legales/7203164-526-mves"
private const val MUNICIPIOS = "https://www.gob.pe/es/institucion/inei/informes-publicaciones/8058591-national-directory-of-regional-provincial-municipalities-district-governments-and-of-populated-centers-2026"
private const val POSESION = "https://busquedas.elperuano.pe/dispositivo/NL/2508081-3"
private const val LICENCIAS = "https://www.gob.pe/institucion/pcm/normas-legales/1430019-200-2020-pcm"
private const val SEDES_SUNARP = "https://www.gob.pe/institucion/sunarp/sedes"
private const val RENIEC = "https://www.gob.pe/institucion/reniec/pages/224-solicitar-duplicado-de-dni-electronico"
private const val FORMATOS = "https://munives.gob.pe/docs/licencias/formatos%20para%20la%20obtencion%20de%20licencias%20-%20ITSE.pdf"
private const val SUNARP = "https://www.gob.pe/institucion/sunarp/noticias/1370367-por-que-es-importante-inscribir-la-sucesion-intestada-en-sunarp"
private const val JUDICIAL = "https://scc.pj.gob.pe/wps/wcm/connect/cortesuprema/s_cortes_suprema_home/as_servicios/as_enlaces_de_interes/as_orientacion_juridica_usuario/as_tramites_judiciales/requisitos_procedimientos/sucesion_intestada_via_judicial"
private const val RURAL = "https://www.gob.pe/institucion/midagri/normas-legales/7922739-0004-2026-midagri"

private fun elegir(id: String, titulo: String, vararg opciones: String) = Pregunta(id, titulo, opciones.toList())
private val persona = listOf(Pregunta("nombre", "Nombres y apellidos", clave = "nombre"), Pregunta("dni", "DNI", clave = "dni"))
private val lugar = listOf(Pregunta("departamento", "Departamento"), Pregunta("provincia", "Provincia"), Pregunta("distrito", "Distrito"))

internal data class PortalMunicipal(
    val slug: String, val tieneTupa: Boolean, val sedes: Boolean = false,
    val direccion: String = "", val publicacion: String = ""
)

internal fun Map<String, PortalMunicipal>.conSedes(filas: Sequence<String>) = toMutableMap().apply {
    for (fila in filas) {
        val c = fila.removeSuffix("-").split('\t')
        if (c.size != 5) continue
        val portal = get(c[0]) ?: continue
        if (portal.slug == c[1] && c[0].startsWith("Ayacucho/") &&
            (c[4].isEmpty() || c[4].matches(Regex("[0-9]+-[a-z0-9-]+")))) {
            put(c[0], portal.copy(sedes = c[2] == "1", direccion = c[3], publicacion = c[4]))
        }
    }
}

internal fun leerMunicipios(lineas: Sequence<String>): Map<String, PortalMunicipal> {
    val slug = Regex("[a-z0-9-]+")
    return buildMap {
        for (linea in lineas) {
            val campos = linea.split('\t')
            require(campos.size == 3 && campos[1].matches(slug) && campos[2] in listOf("0", "1"))
            require(put(campos[0], PortalMunicipal(campos[1], campos[2] == "1")) == null)
        }
    }
}

internal fun guiaTramite(
    tipo: String, datos: Map<String, String>, municipios: Map<String, PortalMunicipal> = emptyMap()
): Guia {
    val ves = datos["departamento"] == "Lima" && datos["provincia"] == "Lima" && datos["distrito"] == VES
    val dep = datos["departamento"].orEmpty()
    val prov = datos["provincia"].orEmpty()
    val municipio = municipalidad(datos)
    val enlaces = buildList {
        val portal = municipios["$dep/$prov/"+datos["distrito"].orEmpty()]
        if (tipo == "constancia" || tipo == "licencia") {
            when (listOf(dep, prov, datos["distrito"]).joinToString("/")) {
                "San Martín/Lamas/Lamas" -> if (tipo == "constancia") add("Consultar FUT de Lamas" to
                    "https://www.gob.pe/institucion/munilamas/informes-publicaciones/1772007-formato-unico-de-tramite")
                "Huánuco/Leoncio Prado/Mariano Damaso Beraun" -> if (tipo == "constancia") add("Consultar FUT de Mariano Dámaso Beraún" to
                    "https://www.gob.pe/institucion/munimarianodamasoberaun/informes-publicaciones/2538647-formulario-unico-de-tramite-fut")
                "Pasco/Daniel Alcides Carrión/Yanahuanca" -> if (tipo == "constancia") add("Consultar FUT de Daniel Alcides Carrión" to
                    "https://www.gob.pe/institucion/munidanielalcidescarrion/informes-publicaciones/2720399-formato-unico-de-tramite-fut")
                "Lima/Cañete/San Antonio" -> if (tipo == "constancia") add("Consultar FUT de San Antonio (Cañete)" to
                    "https://www.gob.pe/institucion/munisanantonio-canete/informes-publicaciones/3408331-formulario-unico-de-tramite-fut")
                "Lima/Huarochiri/San Antonio" -> if (tipo == "constancia") add("Consultar solicitud y declaración jurada de San Antonio (Huarochirí)" to
                    "https://www.gob.pe/institucion/munisanantonio-huarochiri/informes-publicaciones/2166677-solicitud-de-constancia-de-posesion")
                "Ica/Chincha/Sunampe" -> if (tipo == "constancia") add("Consultar FUT de Sunampe" to
                    "https://www.gob.pe/institucion/munisunampe/informes-publicaciones/6437756-formato-unico-de-tramite-fut-municipalidad-distrital-de-sunampe")
                "Cusco/Calca/Calca" -> if (tipo == "constancia") add("Consultar FUT de Calca" to
                    "https://www.gob.pe/institucion/municalca/informes-publicaciones/3282525-formulario-unico-de-tramite-fut")
                "Arequipa/Islay/Dean Valdivia" -> if (tipo == "constancia") add("Consultar FUT de Deán Valdivia" to
                    "https://cdn.www.gob.pe/uploads/document/file/1256418/FORMULARIO%20UNICO%20DE%20TR%C3%81MITE.pdf")
                "Piura/Paita/Tamarindo" -> if (tipo == "constancia") add("Consultar FUT de Tamarindo" to
                    "https://www.gob.pe/institucion/munitamarindo/informes-publicaciones/4476213-formulario-unico-de-tramite")
                "Arequipa/Islay/Cocachacra" -> if (tipo == "constancia") add("Consultar FUT de Cocachacra" to
                    "https://www.gob.pe/institucion/municocachacra/informes-publicaciones/3299186-formato-de-solicitud")
                "Lima/Lima/San Borja" -> if (tipo == "licencia") add("Consultar formatos ITSE de San Borja" to
                    "https://www.gob.pe/institucion/munisanborja/informes-publicaciones/7623216-formatos-de-solicitud-de-inspeccion-tecnica-de-seguridad-en-edificaciones-itse")
            }
        }
        if (portal?.sedes == true) add("Sedes y horarios municipales" to
            "https://www.gob.pe/institucion/${portal.slug}/sedes")
        if (portal?.slug == "munihuamanga" && dep == "Ayacucho" && prov == "Huamanga" && datos["distrito"] == "Ayacucho") {
            add("TUPA de Huamanga · edición 2025" to
                "https://www.gob.pe/institucion/munihuamanga/informes-publicaciones/7346125-texto-unico-de-procedimientos-administrativos-tupa-2025")
            if (tipo == "licencia") {
                add("Declaración jurada de licencia · parte 2, páginas 201 y 202" to
                    "https://cdn.www.gob.pe/uploads/document/file/8915147/7346125-tupa-2025-parte-2.pdf?v=1761774479#page=201")
                add("Consultar expediente en Huamanga" to "https://sgd.munihuamanga.gob.pe/mpv/consultas.php")
            }
        } else if (portal != null && portal.publicacion.isNotEmpty()) add("Consultar TUPA publicado" to
            "https://www.gob.pe/institucion/${portal.slug}/informes-publicaciones/${portal.publicacion}")
        else if (ves) add("TUPA de Villa El Salvador" to TUPA)
        else if (portal?.tieneTupa == true) add("Publicaciones del TUPA municipal" to
            "https://www.gob.pe/institucion/${portal.slug}/informes-publicaciones/tipos/16-tupa")
        else if (!datos["distrito"].isNullOrBlank()) add("Buscar TUPA del municipio en Gob.pe" to buscarTupa(municipio, dep, prov))
        if (portal != null) add("Portal de la municipalidad" to "https://www.gob.pe/${portal.slug}")
        add("Directorio nacional del INEI" to MUNICIPIOS)
    }
    val predio = lugar + Pregunta("direccion", "Dirección del predio", clave = "predio_direccion")
    return when (tipo) {
        "constancia" -> Guia(
            "Constancia de posesión", municipio, "Solicitud de constancia de posesión",
            listOf(
                "Para servicios básicos, presenta una solicitud firmada con nombre, dirección y número de DNI. La constancia no acredita propiedad.",
                "Adjunta un plano simple de ubicación y el acta de verificación municipal o el acta policial de posesión. Todos los colindantes deben firmar el acta.",
                if (ves) "El TUPA de Villa El Salvador (PA149767FB) indica consignar número y fecha del recibo y del acta. Confirma la tasa antes de pagar."
                else "Consulta en el TUPA local el canal de presentación, si hay tasa y cómo tramitar la verificación. Consigna el pago solo si corresponde.",
                "Comprueba si existen restricciones por riesgo, áreas protegidas, patrimonio o reservas públicas. La constancia rige hasta instalar los servicios."
            ),
            listOf("Requisitos nacionales · D. S. 006-2026-VIVIENDA" to POSESION,
                "Consultar trámite en Gob.pe" to "https://www.gob.pe/22203") + enlaces, buildList {
                add("Ubicación del predio" to predio)
                add("Solicitante" to persona + listOf(Pregunta("domicilio", "Domicilio para notificaciones", clave = "domicilio"),
                    Pregunta("tiempo", "Tiempo de posesión", clave = "posesion_tiempo", opcional = true),
                    elegir("servicio", "Servicio solicitado", "Agua y desagüe", "Electricidad", "Ambos")))
                add("Verificación y anexos" to buildList {
                    if (!ves) add(elegir("pago", "¿Incluir un recibo de pago de la municipalidad?", "Sí", "No"))
                    if (ves || datos["pago"] == "Sí") {
                        add(Pregunta("recibo", "Número de recibo"))
                        add(Pregunta("fechaPago", "Fecha de pago"))
                    }
                    add(elegir("acta", "Acta de posesión", "Verificación municipal", "Acta policial"))
                    add(Pregunta("numeroActa", "Número del acta", opcional = !ves))
                    add(Pregunta("fechaActa", "Fecha de expedición del acta", opcional = !ves))
                    add(elegir("firmas", "¿Todos los colindantes firmaron el acta?", "Sí", "Aún no"))
                    add(elegir("plano", "Plano simple de ubicación", "Adjuntaré mi plano por separado", CROQUIS, "Aún no"))
                    if (datos["plano"] == CROQUIS) {
                        add(Pregunta("puntosPlano", "Ubicación y referencias"))
                        add(Pregunta("refA", "Referencia A (calle o lugar cercano)"))
                        add(Pregunta("refB", "Referencia B (calle o lugar cercano)"))
                        add(Pregunta("accesoPlano", "¿Cómo se llega al predio?"))
                    }
                })
            }, solicitud = true
        )
        "terreno" -> {
            val sinZona = datos["zona"].isNullOrBlank()
            val inscripcion = datos["objetivo"] == "Inscribir un título existente"
            val rural = datos["zona"] == "Rural"
            val inicio = "Tipo de predio" to listOf(
                elegir("zona", "¿Dónde está el terreno?", "Urbano", "Rural"),
                Pregunta("objetivo", "¿Qué necesitas?", buildList {
                    add("Formalizar la posesión")
                    add("Inscribir un título existente")
                    if (datos["zona"] == "Urbano") {
                        add(AnexoCofopri.opcion)
                        add(Carta.EMPADRONAMIENTO.opcion)
                    }
                }))
            if (datos["zona"] == "Urbano" && datos["objetivo"] == AnexoCofopri.opcion)
                return AnexoCofopri.guia(inicio)
            if (datos["zona"] == "Urbano" && datos["objetivo"] == Carta.EMPADRONAMIENTO.opcion)
                return Carta.EMPADRONAMIENTO.guiaCarta("COFOPRI", inicio, lugar, persona,
                    listOf("Empadronamiento COFOPRI" to "https://www.gob.pe/institucion/cofopri/noticias/907270-accede-al-titulo-de-propiedad-que-documentos-debo-presentar"))
            if (inscripcion) return Guia("Registro de terreno", "SUNARP", "Consulta de inscripción registral",
                listOf("Consulta en SUNARP el acto que vas a inscribir y la oficina registral del predio.",
                    "Identifica si existe partida registral y qué título sustenta la inscripción. Confirma los derechos registrales y el canal según el acto. Esta ficha no presenta el título."),
                listOf("Sedes de SUNARP en el Perú" to SEDES_SUNARP, "Consultar SUNARP" to "https://www.gob.pe/sunarp"),
                listOf(inicio, "Ubicación del predio" to predio, "Inscripción" to listOf(
                    Pregunta("titulo", "Documento que sustenta la inscripción"),
                    Pregunta("partidaPredio", "Partida registral, si existe", opcional = true))))
            val autoridad = when {
                !rural -> "COFOPRI"
                dep.isBlank() -> "Autoridad agraria regional"
                dep == "Lima" && prov == "Lima" -> "Autoridad agraria de Lima Metropolitana"
                else -> "Gobierno Regional de $dep"
            }
            val excluido = datos["destino"] in listOf("Vivienda", "Comunidad campesina o nativa", "Área protegida o de uso público")
            Guia("Registro de terreno", if (sinZona) "Tipo de predio" else autoridad, "Ficha del predio",
                if (sinZona) listOf("Elige la ubicación del terreno para consultar la entidad y los requisitos que corresponden.")
                else if (rural) buildList {
                    if (excluido) {
                        add("El supuesto elegido está excluido de la formalización individual de la Ley 31145. Consulta a la autoridad competente antes de tramitar o pagar.")
                        add("Lleva la ubicación del predio y el sustento de su uso o tenencia para identificar la vía aplicable.")
                    } else {
                        add("Consulta con la autoridad agraria regional si corresponde la Ley 31145. Se excluyen, entre otros, terrenos comunales, de vivienda, de uso público y áreas protegidas.")
                        when (datos["propiedad"]) {
                            "Estatal" -> add("En predios rústicos estatales se exige destino íntegramente agropecuario y posesión pública, pacífica y continua iniciada hasta el 31/12/2020. Verifica las pruebas para acreditar esa fecha.")
                            "Eriaza estatal habilitada" -> add("Para tierra eriaza estatal habilitada verifica uso íntegramente agropecuario y posesión iniciada hasta el 31/12/2020. La adjudicación directa exige pagar el valor arancelario.")
                            "Privada" -> add("Para prescripción de predio rústico particular verifica posesión directa, continua, pacífica y pública como propietario y explotación económica agropecuaria por al menos cinco años.")
                            else -> add("Confirma si el terreno es estatal o privado y si existen exclusiones antes de elegir la vía.")
                        }
                        add("Consulta en el TUPA regional las pruebas de posesión y explotación, documentación catastral, planos, costos y canal aplicables.")
                    }
                    add("Esta ficha sirve para la consulta. No acredita propiedad ni inicia la inscripción.")
                }
                else listOf("El empadronamiento de COFOPRI es gratuito. Confirma si hay una visita programada para tu lote urbano.",
                    if (datos["conyuge"] == "No") "Prepara copia del DNI del titular." else "Prepara copia del DNI del titular y de su cónyuge o conviviente, si corresponde.",
                    "Reúne documentos fechados que acrediten la antigüedad de tu posesión, como contratos o recibos de servicios. La constancia de posesión es una alternativa.",
                    "Atiende a la brigada identificada en el lote durante la visita.",
                    "Esta ficha organiza tus datos. No sustituye el empadronamiento ni otorga un título."),
                if (rural) buildList {
                    add("Normativa del MIDAGRI" to RURAL)
                    add("Ley 31145 · ámbito y exclusiones" to "https://leyes.congreso.gob.pe/Documentos/2016_2021/ADLP/Texto_Consolidado/31145-TXM.pdf")
                    add("Ley 32371 · predios estatales" to "https://www.leyes.congreso.gob.pe/Documentos/2021_2026/ADLP/Texto_Consolidado/32371-TXM.pdf")
                    if (dep.isNotBlank()) add("Buscar TUPA agrario en Gob.pe" to buscarTupa("$autoridad formalización de predios rurales", "", ""))
                    add("Directorio regional" to MUNICIPIOS)
                }
                else if (sinZona) listOf("COFOPRI" to "https://www.gob.pe/cofopri", "Predios rurales" to RURAL)
                else listOf("Consultar COFOPRI" to "https://www.gob.pe/cofopri",
                    "Documentos de posesión" to "https://www.gob.pe/institucion/cofopri/noticias/907270-accede-al-titulo-de-propiedad-que-documentos-debo-presentar"),
                listOf(inicio,
                    "Ubicación del predio" to predio, "Datos de la posesión" to persona + listOf(
                        Pregunta("area","Área aproximada con unidad", clave = "predio_area"),
                        Pregunta("tiempo","Tiempo de posesión", clave = "posesion_tiempo"),
                        elegir("construccion","¿Tiene construcción?", "Sí","No"),
                        Pregunta("pruebas","Documento de posesión y referencia", opcional = true)) + buildList {
                            if (!datos["pruebas"].isNullOrBlank()) {
                                var n = 1
                                do {
                                    if (n > 1) add(Pregunta("pruebas$n", "Documento $n y referencia"))
                                    add(Pregunta("fechaPrueba$n", "Fecha del documento $n", opcional = true))
                                    add(elegir("otraPrueba$n", "¿Deseas añadir otro documento?", "Sí", "No"))
                                    n++
                                } while (datos["otraPrueba${n - 1}"] == "Sí")
                            }
                            if (rural) {
                                add(elegir("destino", "Situación del terreno", "Uso agropecuario", "Vivienda",
                                    "Comunidad campesina o nativa", "Área protegida o de uso público", "Otro o por confirmar"))
                                if (!excluido) {
                                    add(elegir("propiedad", "Propiedad del predio", "Estatal", "Eriaza estatal habilitada", "Privada", "Por confirmar"))
                                    add(Pregunta("catastro", "Código catastral, si lo conoces", opcional = true))
                                    add(Pregunta("uso", "Actividad agraria y pruebas disponibles", opcional = true))
                                }
                            } else {
                                add(elegir("conyuge", "¿Tienes cónyuge o conviviente?", "Sí", "No"))
                                if (datos["conyuge"] == "Sí") {
                                    add(Pregunta("nombreConyuge", "Nombre del cónyuge o conviviente", opcional = true))
                                    add(Pregunta("dniConyuge", "DNI del cónyuge o conviviente", opcional = true))
                                }
                            }
                        }))

        }
        "dni" -> guiaDni(datos)
        "herencia" -> guiaSucesion(datos)
        "licencia" -> {
            if (datos[AnexosLicencia.selector] == Carta.LICENCIA.opcion)
                return Carta.LICENCIA.guiaCarta(municipio, AnexosLicencia.inicio, lugar, persona, enlaces)
            AnexosLicencia.elegir(datos)?.let {
                val fuentes = if (ves) enlaces + ("Formatos municipales e ITSE" to FORMATOS) else enlaces
                return it.guia(municipio, lugar, fuentes)
            }
            val empresa = datos["titular"] == "Persona jurídica"
            val previa = datos["riesgo"] in listOf("Alto", "Muy alto")
            val exentoPlanos = previa && datos["planosPrevios"] == "Sí"
            val representante = empresa || datos["titular"] == "Persona natural con representante"
            Guia("Licencia de funcionamiento", municipio, "Ficha para licencia de funcionamiento",
                buildList {
                    if (datos[AnexosLicencia.selector] == null)
                        add("Elige la ficha de requisitos o un anexo nacional. Confirma si tu municipalidad exige un formato propio.")
                    add(if (ves) "Para una licencia nueva, completa y firma la declaración jurada de Villa El Salvador (páginas 20 y 21). Esta ficha ayuda a llenarla."
                        else "Presenta la solicitud con carácter de declaración jurada en el formato de tu municipio. Esta ficha ayuda a prepararla.")
                    add("Indica RUC y DNI o carné de extranjería del titular natural y del representante si lo hay. Confirma compatibilidad de uso, riesgo, tasa y canal con la municipalidad.")
                    if (ves) {
                        add("Verifica zonificación y compatibilidad de uso. Dibuja el croquis en el formato. Deja el CIIU, el giro oficial y la sección VI para la municipalidad.")
                        add("En la sección V marca solo lo que corresponda. Revisa la declaración y firma a mano.")
                    }
                    if (empresa) add("Declara que el poder del representante está vigente e indica la partida y el asiento de SUNARP.")
                    else if (representante) add(if (datos["poder"] == "Carta poder simple")
                        "Adjunta carta poder simple firmada por el titular con su número de documento de identidad."
                        else "Verifica la representación mediante carta poder simple o declaración de poder inscrito, según corresponda.")
                    when (datos["riesgo"]) {
                        "Bajo","Medio" -> add("ITSE posterior. Prepara la declaración de seguridad del establecimiento.")
                        "Alto","Muy alto" -> {
                            add("ITSE previa. Adjunta copias simples del certificado vigente de puesta a tierra, plan de seguridad y memoria o protocolos de equipos contra incendios. Incluye firmas técnicas cuando correspondan.")
                            if (exentoPlanos) add("Según tus respuestas, aplica la excepción del art. 25.2 para volver a presentar croquis y planos. Identifica el expediente anterior ante el municipio.")
                            else add("Prepara croquis, plano de distribución y aforo, plano de tableros, diagrama unifilar y cuadro de cargas. Revisa la excepción del art. 25.2 si el municipio ya los recibió.")
                        }
                        else -> add("Solicita la clasificación antes de elegir los anexos de la inspección de seguridad (ITSE).")
                    }
                    when (datos["sector"]) {
                        "Sí" -> add("Declara que cuentas con la autorización sectorial previa para tu actividad.")
                        "Por confirmar" -> add("Confirma si tu actividad requiere autorización sectorial antes de solicitar la licencia.")
                    }
                    if (datos["salud"] == "Sí") add("Para servicios de salud declara que tienes título profesional vigente y habilitación del colegio profesional correspondiente.")
                    if (datos["monumento"] == "Sí") add("Presenta una declaración jurada de conservación de la estructura física del monumento.")
                    if (datos["monumento"] == "Por confirmar") add("Confirma si el local está declarado monumento del Patrimonio Cultural de la Nación.")
                    if (datos["anuncio"] == "Sí") add("Verifica si la autorización de anuncio se tramita junto con la licencia o por separado.")
                    when (datos["especial"]) {
                        "Cesionario" -> add("Si el local ya tiene licencia, verifica si la actividad simultánea o adicional está permitida con una declaración del titular y sin una nueva licencia.")
                        "Mercado de abastos, galería o centro comercial" -> add("Confirma si la licencia será corporativa o individual por puesto. Con licencia corporativa corresponde ITSE posterior para cada módulo, puesto o stand.")
                    }
                }, enlaces + buildList {
                    if (ves) {
                        add("Declaración jurada · págs. 20 y 21" to "$FORMATOS#page=20")
                        add("Formatos municipales e ITSE" to FORMATOS)
                    }
                    add("Procedimientos nacionales de licencia" to LICENCIAS)
                    when (datos["riesgo"]) {
                        "Bajo", "Medio" -> add("Riesgo bajo o medio en Gob.pe" to "https://www.gob.pe/20844")
                        "Alto", "Muy alto" -> {
                            add("Riesgo alto o muy alto en Gob.pe" to "https://www.gob.pe/20866")
                            add("Reglamento ITSE · artículo 25" to "https://ww3.vivienda.gob.pe/documentos/Decreto%20Supremo%20N%C2%B0002-2018-PCM-ITSE.pdf#page=7")
                        }
                    }
                },
                listOf(AnexosLicencia.inicio, "Ubicación del local" to lugar + Pregunta("direccion","Dirección del local", clave = "negocio_direccion"),
                    "Actividad" to listOf(Pregunta("negocio","Nombre comercial", clave = "negocio_nombre", opcional = true),
                        Pregunta("giro","Actividad a desarrollar", clave = "negocio_giro"),
                        Pregunta("metros","Área total solicitada (m²)"),
                        elegir("riesgo","Riesgo indicado por la municipalidad","Por determinar","Bajo","Medio","Alto","Muy alto"),
                        elegir("titular","Titular","Persona natural","Persona natural con representante","Persona jurídica")),
                    "Identificación" to buildList {
                        add(Pregunta("ruc","RUC"))
                        if (empresa) add(Pregunta("empresa","Razón social")) else add(Pregunta("nombre","Nombre del titular", clave = "nombre"))
                        if (representante) add(Pregunta("representante","Nombre del representante"))
                        if (!empresa) add(elegir("identidad","Documento del titular","DNI","Carné de extranjería"))
                        if (!empresa) add(if (datos["identidad"] == "Carné de extranjería") Pregunta("ce","Carné del titular") else Pregunta("dni","DNI del titular", clave = "dni"))
                        if (representante) {
                            add(elegir("docRep","Documento del representante","DNI","Carné de extranjería"))
                            add(if (datos["docRep"] == "Carné de extranjería") Pregunta("ceRep","Carné del representante") else Pregunta("dniRepresentante","DNI del representante"))
                        }
                        add(Pregunta("domicilio", "Domicilio del solicitante con distrito y provincia"))
                        add(Pregunta("telefono", "Teléfono", opcional = true))
                        add(Pregunta("correo", "Correo electrónico", opcional = true))
                        if (representante && !empresa) add(elegir("poder", "Representación", "Carta poder simple", "Poder inscrito"))
                        if (empresa || (representante && datos["poder"] == "Poder inscrito")) {
                            add(Pregunta("partida", "Partida electrónica SUNARP"))
                            add(Pregunta("asiento", "Asiento de inscripción del poder"))
                        }
                    }) + listOf(
                        "Modalidad de licencia nueva" to buildList {
                            add(elegir("modalidad","Duración","Indeterminada","Temporal"))
                            if (datos["modalidad"] == "Temporal") add(Pregunta("plazo","Plazo solicitado con unidad"))
                            add(elegir("especial","Tipo de licencia","Ordinaria","Cesionario","Mercado de abastos, galería o centro comercial"))
                            add(elegir("anuncio","¿Solicitas autorización de anuncio publicitario?", "Sí","No"))
                            if (datos["anuncio"] == "Sí") add(Pregunta("tipoAnuncio","Tipo de anuncio"))
                            add(Pregunta("zonificacion","Zonificación del local", opcional = true))
                            add(elegir("salud", "¿Brindarás servicios relacionados con la salud?", "Sí", "No"))
                            add(elegir("monumento", "¿El inmueble está declarado monumento del patrimonio cultural?", "Sí", "No", "Por confirmar"))
                            add(elegir("sector","¿Se requiere autorización sectorial?", "Sí","No","Por confirmar"))
                            if (datos["sector"] == "Sí") {
                                add(Pregunta("autoridad","Entidad que otorga la autorización"))
                                add(Pregunta("autorizacion","Denominación de la autorización"))
                                add(Pregunta("fechaAutorizacion","Fecha de autorización"))
                                add(Pregunta("numeroAutorizacion","Número de autorización"))
                            }
                        },
                        "Preparación de anexos" to buildList {
                            fun anexo(id: String, titulo: String) {
                                add(elegir(id, titulo, "Disponible", "Pendiente", "Consultar aplicabilidad"))
                            }
                            if (previa) add(elegir("planosPrevios",
                                "¿Hay conformidad de obra, sin modificaciones, y se presentaron el croquis y los planos a esa municipalidad en los últimos cinco años?",
                                "Sí", "No", "Por confirmar"))
                            if ((ves || previa) && !exentoPlanos) anexo("croquis", "Croquis de ubicación")
                            if (datos["salud"] == "Sí") anexo("djSalud", "Declaración de título y habilitación profesional")
                            if (datos["monumento"] == "Sí") anexo("djPatrimonio", "Declaración de conservación del inmueble")
                            if (datos["sector"] == "Sí") anexo("djSector", "Declaración de autorización sectorial")
                            if (previa) {
                                if (!exentoPlanos) {
                                    anexo("aforo","Plano de distribución y cálculo de aforo")
                                    anexo("electricidad","Diagrama unifilar, cuadro de cargas y planos de tableros")
                                }
                                anexo("tierra","Certificado de medición de puesta a tierra")
                                anexo("seguridad","Plan de seguridad")
                                anexo("incendios","Memoria o protocolos de equipos contra incendios")
                            } else if (datos["riesgo"] in listOf("Bajo","Medio")) {
                                anexo("declaracion","Declaración jurada de condiciones de seguridad")
                            }
                            add(Pregunta("observaciones","Observaciones del solicitante", opcional = true))
                        }))
        }
        else -> error("Trámite desconocido")
    }
}

private fun guiaDni(datos: Map<String, String>): Guia {
    val menor = datos["edad"] == "Menos de 17 años"
    val cambio = !menor && datos["documento"] == "DNI de menor"
    val renovar = cambio || datos["vigencia"] == "Vencido o vence en 60 días o menos"
    val sinCaducidad = !menor && datos["vigencia"] == "No caduca"
    val vigente = !cambio && (datos["vigencia"] == "Más de 60 días" || sinCaducidad)
    val apto = vigente && (menor || datos["civil"] == "Sí")
    val titulo = when {
        renovar -> "Renovación de DNI"
        apto -> "Duplicado de DNI"
        else -> "Consulta de DNI"
    }
    val pasos = buildList {
        when {
            cambio -> add("Desde los 17 años, solicita presencialmente el cambio al DNI de adulto en RENIEC para actualizar foto y huellas.")
            renovar -> {
                add("Corresponde renovar el DNI. Si cambias de domicilio, lleva un recibo original de servicio público o tributo municipal de hasta seis meses de antigüedad. Verifica en RENIEC los documentos para los demás cambios.")
                if (menor) add("El menor debe acudir con su padre, madre o tutor. Lleva el documento que acredite el vínculo y, si corresponde pagar, el comprobante con el DNI del menor. Para menores de ocho meses lleva una foto reciente tamaño pasaporte, a color y con fondo blanco.")
            }
            !vigente -> add("Verifica la fecha de caducidad antes de pagar. Si figura «No caduca», elige esa opción cuando esté disponible.")
            !apto -> add("Verifica o rectifica tu estado civil en RENIEC antes de solicitar el duplicado.")
            else -> {
                add("El duplicado conserva tus datos. Inicia el trámite en RENIEC.")
                if (menor) add("Acude presencialmente con el padre o la madre declarante.")
                if (datos["motivo"] == "Robo") add("RENIEC recomienda denunciar el robo. La denuncia es opcional para el duplicado.")
                when (datos["discapacidad"]) {
                    "Sí" -> add("Para personas con discapacidad el duplicado es presencial y gratuito.")
                    "No" -> {
                        if (!menor) add(if (datos["documento"] == "DNI azul")
                            "Consulta el pase a DNI electrónico por web o en un centro RENIEC o MAC."
                            else "Puedes usar la web, un Agente RENIEC o la atención presencial.")
                        add("Verifica el importe vigente en RENIEC y conserva el comprobante de pago.")
                    }
                    else -> add("Si tienes discapacidad, el duplicado es presencial y gratuito. En los demás casos verifica el importe en RENIEC.")
                }
            }
        }
    }
    val enlace = when {
        renovar && menor -> "Renovación de menor" to "https://www.gob.pe/251"
        renovar -> "Renovación desde los 17 años" to "https://www.gob.pe/250-renovar-dni-para-mayores-de-edad"
        vigente && !apto -> "Consultar RENIEC" to "https://www.gob.pe/reniec"
        else -> "Consultar trámite en RENIEC" to RENIEC
    }
    return Guia(titulo, "RENIEC", "Guía de ${titulo.replaceFirstChar { it.lowercase() }}", pasos, listOf(enlace, "Sedes de RENIEC en el Perú" to "https://www.gob.pe/institucion/reniec/sedes"),
        listOf("Documento actual" to buildList {
            add(elegir("edad","Edad del titular","Menos de 17 años","17 años o más"))
            if (datos["edad"] != null) {
                add(if (menor) elegir("documento","Tipo de DNI","DNI de menor","DNI electrónico")
                    else elegir("documento","Tipo de DNI","DNI azul","DNI electrónico","DNI de menor"))
                if (!cambio) add(Pregunta("vigencia", "Vigencia", buildList {
                    add("Más de 60 días")
                    add("Vencido o vence en 60 días o menos")
                    if (!menor) add("No caduca")
                    add("No sé")
                }))
                if (vigente && !menor) add(elegir("civil","¿Tu estado civil está actualizado?", "Sí","No","No sé"))
                if (apto) {
                    add(elegir("motivo","Motivo","Pérdida","Robo","Deterioro"))
                    add(elegir("discapacidad","¿Solicitas la atención por discapacidad?", "Sí","No","Prefiero no indicar"))
                }
            }
        }))
}

private fun vinculo(id: String) = elegir(id, "Vínculo con la persona fallecida",
    "Hijo/a","Cónyuge","Conviviente","Padre o madre","Hermano/a","Otro")

internal const val HEREDEROS = "Relación de presuntos herederos"
internal const val BIENES = "Relación de bienes conocidos"
internal const val FICHA_SUCESION = "Ficha para sucesión intestada"
internal const val SUSTENTOS = "Relación de documentos de posesión"

private fun guiaSucesion(datos: Map<String, String>): Guia {
    val judicial = datos["ruta"] == "Judicial"
    val salida = datos["salidaSucesion"] ?: FICHA_SUCESION
    val grupos = buildList {
        add("Documento de sucesión" to listOf(elegir("salidaSucesion", "¿Qué necesitas preparar?", FICHA_SUCESION, HEREDEROS, BIENES)))
        add("Persona fallecida" to listOf(elegir("ruta","Vía de consulta","Notarial","Judicial"),
            Pregunta("fallecido","Nombres y apellidos"), Pregunta("fechaDefuncion","Fecha de fallecimiento"),
            Pregunta("ultimo","Dirección del último domicilio del fallecido")) + lugar +
            if (judicial) listOf(elegir("menores", "¿Hay herederos menores de edad o un Consejo de Familia ya constituido?", "Sí", "No", "No sé")) else emptyList())
        if (salida == FICHA_SUCESION) {
            add("Solicitante" to persona + listOf(vinculo("relacion"),
                elegir("bienesConocidos", "¿Conoces bienes de la persona fallecida?", "Sí", "No")))
        } else add("Solicitante" to persona)
        if (salida == BIENES || (salida == FICHA_SUCESION && datos["bienesConocidos"] == "Sí")) {
            var n = 1
            do {
                add("Bien $n" to listOf(Pregunta("bien$n", "Descripción y ubicación del bien"),
                    Pregunta("registro$n", "Partida registral o referencia", opcional = true),
                    elegir("otroBien$n", "¿Deseas añadir otro bien?", "Sí", "No")))
                n++
            } while (datos["otroBien${n - 1}"] == "Sí")
            if (salida == BIENES) return@buildList
        }
        var i = 1
        do {
            add("Presunto heredero $i" to listOf(Pregunta("heredero$i", "Nombres y apellidos"),
                vinculo("vinculo$i"), elegir("otro$i","¿Hay otro presunto heredero conocido?", "Sí","No")))
            val hayOtro = datos["otro$i"] == "Sí"
            i++
        } while (hayOtro)
    }
    val vinculos = grupos.flatMap { it.second }.filter { it.id.startsWith("vinculo") || it.id == "relacion" }.map { datos[it.id] }
    return Guia("Herencia / Sucesión", when (datos["ruta"]) {
        "Judicial" -> "Poder Judicial"
        "Notarial" -> "Notaría"
        else -> "Notaría o juzgado"
    }, salida, buildList {
        if (salida == BIENES) add("Incluye los bienes que conozcas. Esta relación no acredita la propiedad.")
        else add("La ficha organiza los datos. Incluye al solicitante en la lista de posibles herederos si corresponde.")
        if (judicial) {
            add("Consulta al juzgado del último domicilio del fallecido. Lleva la solicitud firmada por el solicitante y su abogado, copia del DNI y la tasa judicial que corresponda.")
            if (datos["menores"] == "Sí") add("Informa al abogado para que se tenga en cuenta la notificación al Ministerio Público.")
        } else if (datos["ruta"] == "Notarial") {
            add("Acude a una notaría del último domicilio del fallecido con la solicitud firmada por los interesados y autorizada por abogado. Si hay oposición, debe acreditarse con los documentos exigidos por el artículo 834 del Código Procesal Civil.")
        }
        add("Reúne copia certificada de la partida de defunción o de la declaración judicial de muerte presunta y la relación de bienes conocidos, si existen.")
        add("Reúne las partidas de nacimiento certificadas de los presuntos herederos o el documento público de reconocimiento o declaración judicial de filiación que corresponda.")
        if ("Cónyuge" in vinculos) add("Incluye la partida de matrimonio certificada.")
        if ("Conviviente" in vinculos) {
            add("Acredita la unión de hecho con su inscripción en el Registro Personal. Si no se inscribió antes del fallecimiento, consulta el reconocimiento judicial.")
            if (!judicial) add("Adjunta, según corresponda, el testimonio de la escritura pública o la copia certificada de la sentencia judicial firme.")
        }
        add("Solicita en SUNARP los certificados negativos de testamento y sucesión intestada. Verifica la cobertura del último domicilio y de los lugares con bienes inscritos.")
        add("Tras la declaración de herederos, gestiona la inscripción en SUNARP con el parte notarial o los partes judiciales.")
    }, listOf("Orientación de SUNARP" to SUNARP, "Sedes de SUNARP en el Perú" to SEDES_SUNARP,
        "Cambios en la sucesión · Ley 32377" to "https://www.leyes.congreso.gob.pe/Documentos/2021_2026/ADLP/Texto_Consolidado/32377-TXM.pdf",
        if (judicial) "Requisitos judiciales" to JUDICIAL
        else "Vía notarial · Ley 26662" to "https://www.leyes.congreso.gob.pe/Documentos/Leyes/26662.pdf"), grupos)
}
