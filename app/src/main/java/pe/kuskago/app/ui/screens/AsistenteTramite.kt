package pe.kuskago.app.ui.screens

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pe.kuskago.app.Route
import pe.kuskago.app.data.KuskaStore
import pe.kuskago.app.data.StoredDoc
import pe.kuskago.app.ui.components.*
import pe.kuskago.app.ui.theme.K
import pe.kuskago.app.ui.theme.KFont
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

@Composable
fun TramiteWizardScreen(type: String, store: KuskaStore, onExit: () -> Unit, go: (Route) -> Unit, familyDnis: List<String> = emptyList()) {
    key(type, familyDnis) {
        if (type == "pension65") Pension65Form(store, onExit, go)
        else AsistenteTramite(type, store, onExit, go, familyDnis = familyDnis)
    }
}

@Composable
internal fun AsistenteTramite(tipo: String, store: KuskaStore, salir: () -> Unit, ir: (Route) -> Unit, zona: String? = null, familyDnis: List<String> = emptyList()) {
    val contexto = LocalContext.current
    val scope = rememberCoroutineScope()
    val ubigeo = remember {
        contexto.assets.open("pension65_ubigeo.tsv").bufferedReader().useLines { UbigeoPension65(it) }
    }
    val municipios = remember(tipo) {
        if (tipo == "constancia" || tipo == "licencia") {
            val base = contexto.assets.open("municipios.tsv").bufferedReader().useLines { leerMunicipios(it) }
            contexto.assets.open("ayacucho.tsv").bufferedReader().useLines { base.conSedes(it) }
        } else emptyMap()
    }
    var campos by rememberSaveable { mutableStateOf(Bundle().apply {
        val perfil = store.getPersonalData()
        if (zona != null) putString("zona", zona)
        guiaTramite(tipo, emptyMap()).grupos.flatMap { it.second }.forEach { campo ->
            campo.clave?.let { clave -> putString(campo.id, perfil[clave].orEmpty()) }
        }
        if (tipo == "herencia" && familyDnis.isNotEmpty()) {
            val family=store.getFamily().filter { it.dni in familyDnis }.distinctBy { it.dni }
            family.forEachIndexed { index, member ->
                putString("heredero${index+1}",member.name)
                putString("otro${index+1}",if(index < family.lastIndex) "Sí" else "No")
            }
        }
        if (tipo == "constancia" || tipo == "terreno") {
            ubigeo.inicial(mapOf("distrito" to perfil["predio_distrito"].orEmpty())).forEach { (k,v) -> putString(k,v) }
        }
    }) }
    val datos = campos.keySet().associateWith { campos.getString(it).orEmpty() }
    var catalogo by remember(tipo) { mutableStateOf<CatalogoGuia?>(null) }
    LaunchedEffect(tipo) {
        cargarGuia(contexto, tipo) { catalogo = it }
    }
    val etiquetas = etiquetasGuia(tipo)
    val original = guiaTramite(tipo, datos, municipios)

    var paso by rememberSaveable { mutableIntStateOf(0) }
    var error by remember { mutableStateOf("") }
    var validar by remember { mutableStateOf(false) }
    var guardando by remember { mutableStateOf(false) }
    var uriGuardada by rememberSaveable { mutableStateOf("") }
    var recordar by rememberSaveable { mutableStateOf(false) }
    var confirmado by remember { mutableStateOf(false) }
    var gestoMapa by remember { mutableStateOf(false) }
    val revision = paso == original.grupos.size
    // Mantener los mismos pasos en la vista previa y en el PDF.
    // Al restaurar una revisión, esperar al primer catálogo y después conservar la selección.
    val alRevisar = remember(tipo, revision, catalogo != null) { catalogo }
    val guia = (if (revision) alRevisar else catalogo)?.aplicar(original, datos, municipios) ?: original
    val revisados = recordarRevision(tipo + "|" + guia.documento + "|" + guia.entidad, guia.indicaciones)
    val nombre = rememberSaveable(guia.documento) {
        guia.documento + " - " + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS")) + ".pdf"
    }
    val fecha = rememberSaveable { LocalDate.now().format(fechaTramite) }
    val secciones = if (revision) guia.secciones(datos, fecha) else emptyList()

    fun cambiar(id: String, valor: String) {
        if (datos[id] == valor) return
        error = ""
        campos = Bundle(campos).apply {
            if (id == AnexosLicencia.selector && datos[id] != null) {
                // No trasladar datos de otro titular o de otra declaración al cambiar de anexo.
                clear()
            }
            if (id == "operacion") remove("licAnterior")
            if (id == "titular" && guia.anexoLicencia == 1) {
                listOf("solicitante", "dni", "ce", "ruc", "inscripcion", "firmante", "dniFirma").forEach { remove(it) }
            }
            if (id == "zona" && datos["objetivo"] in listOf(AnexoCofopri.opcion, Carta.EMPADRONAMIENTO.opcion)) remove("objetivo")
            if (id == "departamento") remove("provincia")
            if (id == "departamento" || id == "provincia") remove("distrito")
            if (id == "edad") {
                remove("documento")
                remove("civil")
                remove("vigencia")
            }
            if (id == "acta") {
                remove("numeroActa")
                remove("fechaActa")
                remove("firmas")
            }
            if (tipo == "constancia" && id in setOf("departamento", "provincia", "distrito", "direccion")) {
                listOf("pago", "recibo", "fechaPago", "acta", "numeroActa", "fechaActa", "firmas", "plano", "puntosPlano", "refA", "refB", "accesoPlano").forEach { remove(it) }
            }
            if (tipo == "licencia" && id in setOf("departamento", "provincia", "distrito", "direccion")) {
                listOf("riesgo", "zonificacion", "planosPrevios", "croquis", "aforo", "electricidad", "tierra", "seguridad",
                    "incendios", "declaracion", "monumento").forEach { remove(it) }
            }
            if (id == "titular") {
                listOf("poder", "partida", "asiento", "representante", "docRep", "ceRep", "dniRepresentante").forEach { remove(it) }
            }
            putString(id, valor)
            if (id == "pruebas" && valor.isBlank()) {
                keySet().filter { it.startsWith("fechaPrueba") || it.startsWith("otraPrueba") ||
                    (it.startsWith("pruebas") && it != id) }.forEach { remove(it) }
            }
            if (guia.grupos.any { grupo -> grupo.second.any { it.id == id && it.opciones != null } }) {
                val nuevos = keySet().associateWith { getString(it).orEmpty() }
                val visibles = guiaTramite(tipo, nuevos).grupos.flatMap { it.second }.map { it.id }.toSet()
                (keySet() - visibles).forEach { remove(it) }
            }
        }
    }
    fun mover(destino: Int) {
        paso = destino
        confirmado = false
        validar = false
        error = ""
    }
    fun volver() {
        if (guardando) return
        if (paso == 0 || uriGuardada.isNotEmpty()) salir() else mover(paso - 1)
    }
    BackHandler { volver() }
    fun generarPdf(): ByteArray {
        return if (guia.colectivo) {
            contexto.assets.open("cofopri_anexo1.pdf").use {
                AnexoCofopri.generar(it.readBytes(), datos)
            }
        } else if (guia.anexoLicencia != null) {
            val anexo = requireNotNull(AnexosLicencia.elegir(datos))
            contexto.assets.open("licencia_anexo${anexo.numero}.pdf").use {
                anexo.generar(it.readBytes())
            }
        } else guia.pdf(secciones)
    }
    val guardar = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) {
            guardando = true
            scope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        val pdf = generarPdf()
                        checkNotNull(contexto.contentResolver.openOutputStream(uri, "wt")).use { it.write(pdf) }
                    }
                    uriGuardada = uri.toString()
                    contexto.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    store.addDoc(StoredDoc(nombre, "${guia.entidad} · $fecha", ":receiptlong:", uri = uriGuardada))
                    store.addTramite(tipo, guia.titulo, guia.entidad, nombre)
                    if (recordar) {
                        val recordarDatos = guia.grupos.flatMap { it.second }.mapNotNull { campo ->
                            campo.clave?.takeIf { it != "dni" && it != "nombre" }?.let { it to datos[campo.id].orEmpty().textoTramite() }
                        }.toMap()
                        store.savePersonalData(recordarDatos)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    error = if (uriGuardada.isEmpty()) "No se pudo guardar el PDF. Prueba otra ubicación."
                        else "PDF guardado. No se pudo completar el registro local."
                } finally {
                    guardando = false
                }
            }
        }
    }
    Screen {
        TopBar(onBack = ::volver, title = guia.titulo)
        key(paso, uriGuardada) {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState(), enabled = !gestoMapa)
                .padding(horizontal = 20.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Chip(guia.entidad, K.SkyBg, K.SkyText)
                if (tipo == "herencia" && datos["heredero1"] != null && familyDnis.isNotEmpty() && uriGuardada.isEmpty())
                    Text("Se propusieron los nombres que elegiste en Mi familia. Revisa cada nombre y completa su vínculo con la persona fallecida.",color=K.Muted,fontSize=13.sp)
                if (uriGuardada.isNotEmpty()) {
                    Text("PDF guardado", fontFamily = KFont.Title, fontSize = 19.sp, color = K.Ink, fontWeight = FontWeight.ExtraBold)
                    Text("Todavía no has presentado el trámite.", color = K.Muted, fontSize = 13.5.sp)
                    PrimaryButton("Abrir PDF para imprimir", { contexto.openUri(uriGuardada) })
                    SecondaryButton("Ver en Mis trámites", { ir(Route.MyTramites) })
                    Orientacion(guia, etiquetas, revisados)
                } else if (!revision) {
                    val (titulo, preguntas) = guia.grupos[paso]
                    KProgress(paso.toFloat() / guia.grupos.size)
                    Text("Paso ${paso + 1} de ${guia.grupos.size}", fontSize = 12.sp, color = K.Muted2, fontWeight = FontWeight.Bold)
                    Text(titulo, fontFamily = KFont.Title, fontSize = 19.sp, color = K.Ink, fontWeight = FontWeight.ExtraBold)
                    if (paso == 0 || (tipo == "licencia" && paso in 1..2) ||
                        (tipo in setOf("licencia", "terreno", "constancia") && paso == guia.grupos.lastIndex)) Orientacion(guia, etiquetas, revisados)
                    for (campo in preguntas) key(campo.id) {
                        val id = campo.id
                        val valor = datos[id].orEmpty()
                        val dep = datos["departamento"].orEmpty()
                        val opciones = when (id) {
                            "departamento" -> ubigeo.departamentos
                            "provincia" -> ubigeo.provincias(dep)
                            "distrito" -> ubigeo.distritos(dep, datos["provincia"].orEmpty())
                            else -> campo.opciones
                        }
                        Column {
                            EtiquetaConAyuda(tipo, campo.id, campo.titulo, if (campo.opcional) "Opcional" else null)
                            when {
                                id == "puntosPlano" -> SelectorPredio(valor, { gestoMapa = it }) { cambiar(id, it) }
                                opciones != null -> SelectorTramite(campo.titulo, valor, opciones) { cambiar(id, it) }
                                campo.fecha -> FechaTramite(valor) { cambiar(id, it) }
                                else -> KTextField(valor, { nuevo ->
                                    if (campo.digitos > 0) {
                                        val numeros = nuevo.filter { it in '0'..'9' }
                                        if (numeros.length <= campo.digitos) cambiar(id, numeros)
                                    } else if (nuevo.textoTramite().length <= 180) cambiar(id, nuevo)
                                }, campo.titulo, keyboardType = if (campo.digitos > 0) KeyboardType.Number else KeyboardType.Text,
                                    tecladoEspanol = id != "correo")
                            }
                            if (validar) campo.error(valor, LocalDate.now())?.let { Text(it, fontSize = 13.sp, color = K.ErrorTitle) }
                            if (id == "direccion" || id == "domicilio") {
                                UseMyLocationButton(onResult = { g -> cambiar(id, (g.address ?: g.full).take(180)) })
                                if (id == "domicilio") ScanDniCard(onResult = { d ->
                                    listOfNotNull(d.address, d.district).joinToString(", ").takeIf { it.isNotBlank() }?.let { cambiar(id,it.take(180)) }
                                })
                            }
                        }
                    }
                    PrimaryButton(if (paso == guia.grupos.lastIndex) "Revisar documento" else "Siguiente", {
                        validar = true
                        if (preguntas.all { it.error(datos[it.id].orEmpty(), LocalDate.now()) == null }) {
                            if (guia.colectivo && paso == guia.grupos.lastIndex && datos["dniRep1"] == datos["dniRep2"])
                                error = "Los dos representantes deben tener DNI distintos."
                            else if (guia.carta != null && paso == guia.grupos.lastIndex && datos["dni"] == datos["dniRepresentante"])
                                error = "El titular y el representante deben tener DNI distintos."
                            else mover(paso + 1)
                        }
                    })
                } else {
                    Orientacion(guia, etiquetas, revisados)
                    KCard(Modifier.fillMaxWidth()) {
                        Text(guia.documento, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = K.Ink)
                        secciones.forEach { parte ->
                            if (parte.titulo.isNotBlank()) Text(parte.titulo, fontWeight = FontWeight.Bold, color = K.Ink,
                                fontSize = 14.sp, modifier = Modifier.padding(top = 12.dp))
                            if (parte.puntos.isNotEmpty()) VistaCroquis(parte.puntos)
                            Text(parte.texto, color = K.Ink, fontSize = 13.sp, lineHeight = 20.sp)
                        }
                    }
                    CheckboxCard(confirmado, { confirmado = !confirmado }, enabled = !guardando) {
                        Text(if (guia.colectivo) "Revisé los datos. Completaré el croquis, los anexos y las firmas en papel."
                            else if (guia.anexoLicencia != null) "Revisé mis datos. Completaré las declaraciones que correspondan y firmaré en papel."
                            else "Revisé los datos y las indicaciones.", color = K.Ink, fontSize = 14.sp)
                    }
                    if (guia.grupos.any { grupo -> grupo.second.any { it.clave != null && it.clave !in listOf("nombre","dni") } }) {
                        CheckboxCard(recordar, { recordar = !recordar }, enabled = !guardando) {
                            Text("Recordar datos del inmueble o negocio en este dispositivo (opcional).", color = K.Ink, fontSize = 14.sp)
                        }
                    }
                    if (!guardando) VistaPreviaPdf(::generarPdf)
                    PrimaryButton(if (guardando) "Guardando…" else "Guardar PDF", { error = ""; guardar.launch(nombre) },
                        enabled = confirmado && !guardando)
                    if (!guardando) SecondaryButton("Corregir datos", { mover(0) })
                }
                if (revision && !guardando) {
                    for (adjunto in guia.adjuntosDeFicha(datos)) key(adjunto.documento) {
                        KCard(Modifier.fillMaxWidth()) {
                            Text(adjunto.documento, fontWeight = FontWeight.Bold, color = K.Ink)
                            val descripcion = when (adjunto.documento) {
                                SUSTENTOS -> "Organiza los documentos que declaraste. Conserva los originales para la consulta."
                                HEREDEROS -> "Incluye los nombres y vínculos declarados. La autoridad determina quiénes heredan."
                                else -> "Incluye los bienes y las referencias que ingresaste. Esta relación no acredita propiedad."
                            }
                            Text(descripcion, color = K.Muted, fontSize = 13.sp)
                            AccionesAdjunto("${adjunto.documento}.pdf", "relación", confirmado || uriGuardada.isNotEmpty()) {
                                adjunto.pdf(adjunto.secciones(datos, fecha))
                            }
                        }
                    }
                    val fut = FutMunicipal.entries.singleOrNull { guia.solicitud && it.corresponde(datos) }
                    if (fut != null) {
                        val tipoFormato = if (fut == FutMunicipal.POCOLLAY || fut == FutMunicipal.SUPE)
                            "formato municipal" else "FUT"
                        val tituloFormato = "${tipoFormato.replaceFirstChar { it.uppercase() }} de ${fut.nombreDistrito}"
                        val preparado = remember(datos, fut) { runCatching { fut.prepararConAvisos(datos) }.getOrNull() }
                        KCard(Modifier.fillMaxWidth()) {
                            Text(tituloFormato, fontWeight = FontWeight.Bold, color = K.Ink)
                            if (preparado == null) {
                                Text("Revisa si los datos caben en el formato. También puedes usar el formulario municipal en blanco desde los enlaces de consulta.", color = K.Muted, fontSize = 13.sp)
                            } else {
                                val aviso = when {
                                    guia.mencionaPlanoTecnico -> "Confirma las especificaciones del plano. El croquis es solo complementario."
                                    datos["plano"] == CROQUIS -> "Guarda el croquis con la solicitud principal."
                                    else -> ""
                                }
                                val pendiente = if (preparado.pendientes.isEmpty()) "" else
                                    "Completa a mano los campos que quedaron en blanco por falta de espacio o caracteres incompatibles (${preparado.pendientes.joinToString(", ")}). "
                                Text("$pendiente${fut.completarAMano} $aviso".trim(), color = K.Muted, fontSize = 13.sp)
                                AccionesAdjunto("$tituloFormato.pdf", tipoFormato, confirmado || uriGuardada.isNotEmpty()) {
                                    contexto.assets.open(fut.archivo).use { fut.completar(it.readBytes(), preparado.respuestas) }
                                }
                            }
                        }
                    }
                    KCard(Modifier.fillMaxWidth()) {
                        Text("Hoja de requisitos", fontWeight = FontWeight.Bold, color = K.Ink)
                        Text("Los pasos y enlaces se guardan en un PDF aparte para tu consulta.",
                            color = K.Muted, fontSize = 13.sp)
                        AccionesRequisitos(guia, fecha, nombre)
                    }
                }
                if (error.isNotBlank()) Text(error, color = K.ErrorTitle, fontSize = 13.sp)
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun Orientacion(guia: Guia, etiquetas: Map<String, String>, revisados: MutableState<BooleanArray>) {
    val contexto = LocalContext.current
    var ver by rememberSaveable { mutableStateOf(false) }
    KCard(Modifier.fillMaxWidth(), background = K.SkyBg, borderColor = K.SkyBorder) {
        if (!ver) Text(etiquetas.orientar(guia.indicaciones.first()), fontSize = 14.sp, color = K.Ink)
        GhostButton(if (ver) "Ocultar requisitos" else "Ver requisitos", { ver = !ver })
        if (ver) RevisionRequisitos(guia.indicaciones, etiquetas, revisados, guia.inicioLocal)
        guia.enlaces.forEach { (etiqueta, url) -> GhostButton(etiqueta, { contexto.openUrl(url) }) }
    }
}

// Este archivo de consulta no registra un trámite ni duplica los datos del solicitante.
@Composable
internal fun AccionesRequisitos(guia: Guia, fecha: String, nombre: String) {
    AccionesAdjunto("Requisitos - $nombre", "requisitos", true) { guia.pdfRequisitos(fecha) }
}

@Composable
private fun AccionesAdjunto(nombre: String, tipo: String, habilitado: Boolean, generarHoja: () -> ByteArray) {
    val contexto = LocalContext.current
    val scope = rememberCoroutineScope()
    var guardando by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var hojaGuardada by rememberSaveable { mutableStateOf("") }
    val guardarHoja = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) {
            guardando = true
            scope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        val hoja = generarHoja()
                        checkNotNull(contexto.contentResolver.openOutputStream(uri, "wt")).use { it.write(hoja) }
                    }
                    hojaGuardada = uri.toString()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    error = "No se pudo guardar el PDF. Prueba otra ubicación."
                } finally {
                    guardando = false
                }
            }
        }
    }
    if (guardando) {
        Text("Guardando PDF…", color = K.Muted, fontSize = 13.sp)
    } else {
        val etiqueta = when (tipo) {
            "FUT" -> "del FUT"
            "formato municipal" -> "del formato municipal"
            "relación" -> "de la relación"
            else -> "de requisitos"
        }
        VistaPreviaPdf(generarHoja, "Vista previa $etiqueta")
        if (hojaGuardada.isBlank()) {
            if (habilitado) SecondaryButton("Guardar $tipo por separado", {
                error = ""
                guardarHoja.launch(nombre)
            })
        } else {
            SecondaryButton(if (tipo == "requisitos") "Abrir hoja de requisitos" else "Abrir $tipo", { contexto.openUri(hojaGuardada) })
        }
    }
    if (error.isNotBlank()) Text(error, color = K.ErrorTitle, fontSize = 13.sp)
}
