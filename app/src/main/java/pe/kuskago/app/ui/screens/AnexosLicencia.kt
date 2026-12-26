package pe.kuskago.app.ui.screens

import java.time.LocalDate

// DS 163-2020-PCM, anexos 1 a 3. La plantilla conserva el anexo y excluye el marco del diario.
// https://spij.minjus.gob.pe/Graficos/Peru/2020/Octubre/03/DS-163-2020-PCM.pdf
internal class AnexosLicencia private constructor(private val datos: Map<String, String>, val numero: Int) {
    companion object {
        const val selector = "formatoLicencia"
        private const val nueva = "Licencia nueva"
        private const val cambio = "Cambio de denominación o nombre comercial"
        private const val transferencia = "Transferencia de licencia"
        private const val cese = "Cese de actividades"
        private const val natural = "Persona natural"
        private const val empresa = "Persona jurídica"
        private const val temporal = "Temporal"
        private const val cesionario = "Cesionario"
        private const val mercado = "Mercado, galería o centro comercial"
        private val formatos = listOf("Ficha de preparación y requisitos", "Anexo 1 · Licencia, modificación o cese",
            "Anexo 2 · Actividades simultáneas y adicionales", "Anexo 3 · Cambio de giro", Carta.LICENCIA.opcion)
        val inicio = "Documento de licencia" to listOf(Pregunta(selector, "¿Qué necesitas preparar?", formatos))

        fun elegir(datos: Map<String, String>): AnexosLicencia? {
            val numero = formatos.indexOf(datos[selector])
            return if (numero in 1..3) AnexosLicencia(datos, numero) else null
        }
    }

    private val operacion = datos["operacion"]
    private val modalidadNueva = numero == 1 && operacion == nueva
    private val juridica = datos["titular"] == empresa
    private val representante = juridica || datos["titular"] == "Persona natural con representante"
    private data class Casilla(val x: Int, val y: Int, val pagina: Int)
    private val posiciones = mutableMapOf<String, Casilla>()

    // Pregunta y coordenadas en puntos PDF se definen juntas. Solo se imprimen respuestas visibles.
    private fun campo(id: String, titulo: String, x: Int, y: Int, ancho: Int,
                      opcional: Boolean = false, pagina: Int = 1): Pregunta {
        posiciones[id] = Casilla(x, y, pagina)
        return Pregunta(id, titulo, opcional = opcional, espacioPdf = ancho)
    }

    private fun opcion(id: String, titulo: String, vararg opciones: String) = Pregunta(id, titulo, opciones.toList())

    private fun titular() = buildList {
        add(opcion("titular", "Titular de la licencia", natural, "Persona natural con representante", empresa))
        add(campo("solicitante", if (juridica) "Razón social" else "Apellidos y nombres del titular", 65, 465, 461))
        if (!juridica) {
            add(opcion("identidad", "Documento del titular", "DNI", "Carné de extranjería"))
            add(if (datos["identidad"] == "Carné de extranjería") campo("ce","Carné de extranjería",65,435,90)
                else campo("dni","DNI del titular",65,435,90))
        }
        add(campo("ruc","RUC",165,435,100))
        add(campo("telefono","Teléfono",276,435,54,true))
        add(campo("correo","Correo electrónico",340,435,185,true))
        if (representante) {
            add(campo("representante","Apellidos y nombres del representante",65,340,238))
            add(opcion("docRep","Documento del representante","DNI","Carné de extranjería"))
            add(if (datos["docRep"] == "Carné de extranjería") campo("ceRep","Carné del representante",314,340,87)
                else campo("dniRepresentante","DNI del representante",314,340,87))
            add(campo("inscripcion","Partida y asiento SUNARP, si corresponde",414,340,112,!juridica))
        }
    }

    private fun direccion(local: Boolean) = buildList {
        val y = if (local) 221 else 396
        val prefijo = if (local) "local" else "dom"
        add(campo(prefijo+"Via","Vía y nombre",65,y,90))
        add(campo(prefijo+"Numero","Número, interior o manzana y lote",165,y,100))
        add(campo(prefijo+"Zona","Urbanización, asociación u otra referencia",277,y,132,true))
        if (!local) add(campo("domLugar","Distrito y provincia",420,y,108))
    }

    private fun licencia() = buildList {
        add("Modalidad del trámite" to buildList {
            add(opcion("operacion","Trámite",nueva,cambio,transferencia,cese))
            when (operacion) {
                nueva -> {
                    add(opcion("modalidad","Duración","Indeterminada",temporal))
                    if (datos["modalidad"] == temporal) add(campo("plazo","Plazo con unidad",145,626,47))
                    add(opcion("especial","Tipo de licencia","Ordinaria",cesionario,mercado))
                    if (datos["especial"] == cesionario) add(campo("principal","Licencia principal",79,542,89))
                    add(opcion("anuncio","¿Solicitas autorización para un anuncio?", "Sí","No"))
                    if (datos["anuncio"] == "Sí") add(campo("tipoAnuncio","Tipo de anuncio",79,583,129))
                }
                cambio -> {
                    add(campo("licAnterior","Número de licencia",245,626,87))
                    add(campo("denominacion","Nueva denominación o nombre comercial",245,598,87))
                }
                transferencia -> add(campo("licAnterior","Número de licencia",245,519,87))
                cese -> add(campo("licAnterior","Número de licencia",409,624,86))
            }
        })
        add("Datos del solicitante" to titular())
        add("Domicilio del solicitante" to direccion(false))
        if (modalidadNueva) {
            add("Establecimiento" to buildList {
                add(campo("negocio","Nombre comercial",65,290,460,true))
                add(campo("giro","Actividad a desarrollar",340,260,81))
                add(campo("zonificacion","Zonificación, si la conoces",432,260,94,true))
                add(campo("metros","Área total solicitada en m²",65,140,198))
                add(opcion("riesgo","Riesgo indicado por la municipalidad","Por determinar","Bajo","Medio","Alto","Muy alto"))
                addAll(direccion(true))
            })
            add("Autorización sectorial" to buildList {
                add(opcion("sector","¿Cuentas con una autorización sectorial aplicable?","Sí","No corresponde","Por confirmar"))
                if (datos["sector"] == "Sí") {
                    add(campo("autoridad","Entidad que la otorga",65,178,136))
                    add(campo("autorizacion","Denominación",212,178,156))
                    add(campo("fechaAutorizacion","Fecha de autorización",379,178,55))
                    add(campo("numeroAutorizacion","Número de autorización",445,178,81))
                }
            })
        }
        add("Declaración y firma" to listOf(
            campo("observaciones","Observaciones del solicitante",76,571,455,true,2),
            campo("firmante","Apellidos y nombres de quien firma",338,456,185,false,2),
            campo("dniFirma","DNI de quien firma, si corresponde",299,474,150,true,2)
        ))
    }

    private fun existente() = buildList {
        val adicional = numero == 2
        add("Licencia vigente" to buildList {
            add(if (adicional) campo("licAnterior","Número de licencia",246,605,68)
                else campo("licAnterior","Número de licencia",251,637,82))
            add(if (adicional) campo("fechaLicencia","Fecha de otorgamiento",408,605,72)
                else campo("fechaLicencia","Fecha de otorgamiento",430,637,85))
            add(if (adicional) campo("actividadActual","Actividad autorizada",288,595,201)
                else campo("actividadActual","Actividad autorizada",274,626,234))
            add(if (adicional) campo("solicitante","Nombres y apellidos o razón social",99,577,260)
                else campo("solicitante","Nombres y apellidos o razón social",90,603,310))
            add(opcion("docTitular","Documento del titular","DNI","RUC"))
            val ruc = datos["docTitular"] == "RUC"
            add(campo(if (ruc) "ruc" else "dni", if (ruc) "RUC del titular" else "DNI del titular",
                129, if (adicional) 558 else 580, 96))
        })
        if (adicional) {
            add("Actividad simultánea o adicional" to buildList {
                add(campo("actividadNueva","Actividad que se ha iniciado",111,492,338))
                add(opcion("cesionario","¿La realiza un cesionario?","Sí","No"))
                if (datos["cesionario"] == "Sí") {
                    add(campo("nombreCesionario","Nombres y apellidos o razón social del cesionario",111,444,305))
                    add(opcion("docCesionario","Documento del cesionario","DNI","RUC"))
                    val ruc = datos["docCesionario"] == "RUC"
                    add(campo(if (ruc) "rucCesionario" else "dniCesionario", if (ruc) "RUC del cesionario" else "DNI del cesionario",228,425,137))
                }
                add(campo("dniFirma","DNI de quien firma",250,218,130))
            })
        } else {
            add("Cambio de giro" to listOf(
                campo("itse","Número del certificado ITSE",89,546,60),
                opcion("riesgoInicial","Riesgo según el certificado ITSE","Bajo","Medio","Alto, muy alto o sin confirmar"),
                campo("actividadNueva","Actividad del nuevo giro",128,481,330),
                opcion("riesgoNuevo","Riesgo del nuevo giro según la matriz","Bajo","Medio","Alto, muy alto o sin confirmar"),
                campo("observaciones","Observaciones del solicitante",99,224,412,true),
                campo("dniFirma","DNI de quien firma",249,151,144)
            ))
        }
    }

    private val grupos = if (numero == 1) licencia() else existente()

    fun guia(municipio: String, lugar: List<Pregunta>, enlaces: List<Pair<String,String>>): Guia {
        val ubicacion = lugar.map {
            if (it.id == "provincia" && modalidadNueva) it.copy(espacioPdf = 108) else it
        }
        val indicaciones = buildList {
            add("Modelo nacional del Anexo $numero. Confirma con la municipalidad el formato que recibe y los anexos de tu caso antes de firmar.")
            when (numero) {
                1 -> {
                    add("Completa a mano la fecha y las declaraciones que correspondan. No llenes el expediente, la clasificación municipal ni los campos marcados con asterisco.")
                    if (modalidadNueva) add("Dibuja el croquis y verifica los requisitos de seguridad y las autorizaciones sectoriales aplicables.")
                    if (operacion == transferencia) add("El formato indica adjuntar copia simple del contrato de transferencia.")
                    if (representante) add("Revisa el sustento de la representación según las instrucciones de la segunda página.")
                }
                2 -> add("Verifica que la actividad figure en el listado aplicable y que no afecte las condiciones de seguridad. Lee la declaración completa antes de firmarla.")
                3 -> add("Solo para giros de riesgo bajo o medio. Revisa el apéndice y marca personalmente las declaraciones de la primera página antes de firmar.")
            }
        }
        return Guia("Licencia de funcionamiento", municipio, formatos[numero], indicaciones,
            listOf("Anexos nacionales · DS 163-2020-PCM" to "https://spij.minjus.gob.pe/Graficos/Peru/2020/Octubre/03/DS-163-2020-PCM.pdf") + enlaces,
            listOf(inicio, "Ubicación del establecimiento" to ubicacion) + grupos, anexoLicencia = numero)
    }

    fun generar(plantilla: ByteArray): ByteArray {
        val pdf = RespuestasPdf()
        require(datos[selector] == formatos[numero])
        for ((_, preguntas) in grupos) for (campo in preguntas) {
            val valor = datos[campo.id].orEmpty()
            require(campo.error(valor, LocalDate.now()) == null)
            val pos = posiciones[campo.id] ?: continue
            pdf.escribir(valor, pos.x, pos.y, requireNotNull(campo.espacioPdf), pos.pagina)
        }
        fun marcar(x: Int, y: Int) = pdf.escribir("X", x, y, 10)
        when (numero) {
            1 -> when (operacion) {
                nueva -> {
                    pdf.escribir(datos.getValue("provincia"),420,221,108)
                    marcar(if (datos["modalidad"] == temporal) 148 else 66, 649)
                    if (datos["anuncio"] == "Sí") marcar(66,604)
                    when (datos["especial"]) {
                        cesionario -> marcar(66,566)
                        mercado -> marcar(66,517)
                    }
                }
                cambio -> marcar(231,649)
                transferencia -> marcar(231,566)
                cese -> marcar(397,649)
            }
            3 -> {
                marcar(if (datos["riesgoInicial"] == "Bajo") 336 else 392, 545)
                marcar(if (datos["riesgoNuevo"] == "Bajo") 290 else 352, 468)
            }
        }
        return pdf.completar(plantilla) { "%KGLIC${numero}P$it\n" }
    }
}
