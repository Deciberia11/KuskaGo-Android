package pe.kuskago.app.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.Bundle
import android.os.ParcelFileDescriptor
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.*
import pe.kuskago.app.Route
import pe.kuskago.app.data.KuskaStore
import pe.kuskago.app.data.StoredDoc
import pe.kuskago.app.ui.components.*
import pe.kuskago.app.ui.theme.K
import pe.kuskago.app.ui.theme.KFont
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

internal const val PASOS_PENSION65 = "Imprime el Formulario 1000 y fírmalo o coloca tu huella dactilar. " +
    "Lleva el formulario y una copia de tu DNI a la municipalidad de tu distrito o a la mesa de partes de una oficina de Pensión 65."

private const val PREFIJO = "pension65_"

private fun recordarDatos(store: KuskaStore, valores: Bundle) {
    if (store.getPersonalData()["dni"] != valores.getString("dni")) return
    val guardar = mutableMapOf<String, String>()
    for (campo in Formulario1000.campos.take(3).flatten()) {
        if (campo.clave == "dni") continue
        val clave = PREFIJO + campo.clave
        val valor = valores.getString(campo.clave).orEmpty().trim().textoTramite()
        if (valor.isEmpty()) store.deletePersonalData(clave) else guardar[clave] = valor
    }
    store.savePersonalData(guardar)
}

private val vias = listOf("Avenida", "Calle", "Jirón", "Pasaje", "Carretera", "Alameda",
    "Camino", "Malecón", "Parque", "Plaza", "Prolongación", "Óvalo", "Autopista")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SelectorTramite(
    titulo: String, valor: String, opciones: List<String>, alElegir: (String) -> Unit
) {
    var abierto by remember(opciones) { mutableStateOf(false) }
    val habilitado = opciones.isNotEmpty()
    val pista = when {
        habilitado -> "Selecciona ${titulo.lowercase()}"
        titulo == "Provincia" -> "Primero elige el departamento"
        else -> "Primero elige la provincia"
    }
    ExposedDropdownMenuBox(expanded = abierto, onExpandedChange = { abierto = it && habilitado }) {
        OutlinedTextField(
            value = valor.nombreGeografico(), onValueChange = {}, readOnly = true, enabled = habilitado,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                .menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = habilitado),
            placeholder = { Text(pista, color = K.Muted2, fontSize = 15.sp) },
            textStyle = TextStyle(fontSize = 15.sp, color = K.Ink, fontFamily = KFont.Body),
            shape = RoundedCornerShape(12.dp),
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = abierto) },
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = K.Green, unfocusedBorderColor = K.Border,
                focusedContainerColor = K.White, unfocusedContainerColor = K.White,
                disabledContainerColor = K.Bg, disabledBorderColor = K.Border,
                focusedTrailingIconColor = K.Green, unfocusedTrailingIconColor = K.Muted,
                disabledTrailingIconColor = K.Muted2
            )
        )
        ExposedDropdownMenu(expanded = abierto, onDismissRequest = { abierto = false },
            modifier = Modifier.heightIn(max = 300.dp), containerColor = K.White) {
            opciones.forEach { opcion ->
                DropdownMenuItem(
                    text = { Text(opcion.nombreGeografico(), fontFamily = KFont.Body, fontSize = 15.sp,
                        color = if (opcion == valor) K.Green else K.Ink) },
                    onClick = { abierto = false; alElegir(opcion) }
                )
            }
        }
    }
}

// El editor trabaja con dígitos. Las barras no se pueden borrar ni atrapan el cursor.
private fun conBarras(digitos: String) = buildString {
    digitos.forEachIndexed { i, numero ->
        append(numero)
        if (i == 1 || i == 3) append('/')
    }
}

private val mascaraNacimiento = VisualTransformation { texto ->
    val posiciones = object : OffsetMapping {
        override fun originalToTransformed(offset: Int) = when {
            offset >= 4 -> offset + 2
            offset >= 2 -> offset + 1
            else -> offset
        }

        override fun transformedToOriginal(offset: Int) = when {
            offset >= 6 -> offset - 2
            offset >= 3 -> offset - 1
            else -> offset
        }
    }
    TransformedText(AnnotatedString(conBarras(texto.text)), posiciones)
}

@Composable
internal fun FechaTramite(valor: String, alCambiar: (String) -> Unit) {
    OutlinedTextField(
        value = valor.filter { it in '0'..'9' }.take(8),
        onValueChange = { entrada ->
            val numeros = entrada.filter { it in '0'..'9' }
            if (numeros.length <= 8) alCambiar(conBarras(numeros))
        },
        visualTransformation = mascaraNacimiento,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        placeholder = { Text("DD/MM/AAAA", color = K.Muted2, fontSize = 15.sp) },
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        textStyle = TextStyle(fontSize = 15.sp, color = K.Ink, fontFamily = KFont.Body),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = K.Green, unfocusedBorderColor = K.Border,
            focusedContainerColor = K.White, unfocusedContainerColor = K.White,
            cursorColor = K.Green, focusedTextColor = K.Ink, unfocusedTextColor = K.Ink
        )
    )
}

private fun renderForm(dir: File, bytes: ByteArray): Bitmap {
    val file = File.createTempFile("p65", ".pdf", dir)
    try {
        file.writeBytes(bytes)
        val fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        return PdfRenderer(fd).use { pdf ->
            pdf.openPage(0).use { page ->
                Bitmap.createBitmap(page.width * 3, page.height * 3, Bitmap.Config.ARGB_8888).also {
                    it.eraseColor(android.graphics.Color.WHITE)
                    page.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                }
            }
        }
    } finally {
        file.delete()
    }
}

@Composable
internal fun Pension65Form(store: KuskaStore, onExit: () -> Unit, go: (Route) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val form = Formulario1000
    val ubigeo = remember {
        context.assets.open("pension65_ubigeo.tsv").bufferedReader().useLines { UbigeoPension65(it) }
    }
    val last = form.grupos.size
    var step by rememberSaveable { mutableIntStateOf(0) }
    var values by rememberSaveable { mutableStateOf(Bundle().apply {
        val perfil = store.getPersonalData()
        val known = perfil + perfil.filterKeys { it.startsWith(PREFIJO) }.mapKeys { it.key.removePrefix(PREFIJO) }
        val ubicacion = ubigeo.inicial(known)
        form.campos.flatten().forEach { campo ->
            val origen = if (campo.clave in listOf("departamento", "provincia", "distrito")) ubicacion else known
            putString(campo.clave, origen[campo.clave].orEmpty())
        }
        putString("fecha", LocalDate.now().format(form.formato))
        putString("localidad", getString("distrito").orEmpty())
    }) }
    var localidadEditada by rememberSaveable { mutableStateOf(false) }
    var recordar by rememberSaveable { mutableStateOf(false) }
    var tipoVia by rememberSaveable {
        val tipo = values.getString("tipo").orEmpty()
        mutableStateOf(if (tipo.isBlank() || tipo in vias) tipo else "Otro")
    }
    var saved by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    val name = rememberSaveable {
        "Formulario 1000 - Pensión 65 - " + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS")) + ".pdf"
    }

    fun back() {
        if (busy) return
        message = ""
        if (step == 0 || saved.isNotEmpty()) onExit() else step--
    }
    BackHandler { back() }

    fun generate(): ByteArray {
        val data = form.campos.flatten().associate { it.clave to values.getString(it.clave).orEmpty() }
        return context.assets.open("formulario1000.pdf").use { form.generar(it.readBytes(), data) }
    }

    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) {
            busy = true
            scope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        val bytes = generate()
                        checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { it.write(bytes) }
                    }
                    saved = uri.toString()
                    context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    store.addDoc(StoredDoc(name, "MIDIS · ${LocalDate.now().format(form.formato)}", ":receiptlong:", uri = saved))
                    store.addTramite("pension65", "Pensión 65", "MIDIS", name)
                    if (recordar) {
                        try {
                            recordarDatos(store, values)
                        } catch (_: android.database.SQLException) {
                            message = "Se guardó el PDF, pero no se pudieron recordar tus datos."
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    message = if (saved.isBlank()) "No se pudo guardar. Elige otra ubicación."
                        else "PDF guardado. No se pudo vincular a tu historial."
                } finally {
                    busy = false
                }
            }
        }
    }

    Screen {
        TopBar(onBack = ::back, title = "Pensión 65")
        key(step, saved) {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 4.dp)) {
                if (saved.isNotEmpty()) {
                    Text("Formulario 1000 guardado", fontFamily = KFont.Title, fontSize = 19.sp, color = K.Ink, fontWeight = FontWeight.ExtraBold)
                    Text("La solicitud aún no se ha presentado. $PASOS_PENSION65", color = K.Muted, fontSize = 13.5.sp, modifier = Modifier.padding(vertical = 14.dp))
                    PrimaryButton("Abrir PDF para imprimir", { context.openUri(saved) })
                    SecondaryButton("Ver en Mis documentos", { go(Route.Documents) })
                } else if (step < last) {
                    if (step == 0) {
                        Pension65Card()
                        GhostButton("Sedes de Pensión 65 en el Perú", { context.openUrl("https://www.gob.pe/institucion/pension65/sedes") })
                        GhostButton("Consultar clasificación del hogar en el Sisfoh", { context.openUrl("https://www.gob.pe/43465") })
                    }
                    KProgress(step.toFloat() / last, Modifier.padding(bottom = 8.dp))
                    Text("Paso ${step + 1} de $last", color = K.Muted2, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text(form.grupos[step], fontFamily = KFont.Title, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold,
                        color = K.Ink, modifier = Modifier.padding(vertical = 14.dp))
                    val fields = form.campos[step]
                    var showErrors by remember { mutableStateOf(false) }
                    fields.forEach { c ->
                        val value = values.getString(c.clave).orEmpty()
                        EtiquetaConAyuda("pension65", c.clave, c.titulo, if (c.obligatorio) null else "Si corresponde")
                        val dep = values.getString("departamento").orEmpty()
                        val prov = values.getString("provincia").orEmpty()
                        val opciones = when (c.clave) {
                            "departamento" -> ubigeo.departamentos
                            "provincia" -> ubigeo.provincias(dep)
                            "distrito" -> ubigeo.distritos(dep, prov)
                            "tipo" -> vias + listOf("Otro", "No corresponde")
                            else -> null
                        }
                        if (opciones != null) {
                            val seleccion = if (c.clave == "tipo") tipoVia else value
                            SelectorTramite(c.titulo, seleccion, opciones) { opcion ->
                                if (opcion != seleccion) {
                                    values = Bundle(values).apply {
                                        if (c.clave == "departamento") remove("provincia")
                                        if (c.clave == "departamento" || c.clave == "provincia") remove("distrito")
                                        if (!localidadEditada && c.clave != "tipo") {
                                            putString("localidad", if (c.clave == "distrito") opcion else "")
                                        }
                                        if (c.clave == "tipo") tipoVia = opcion
                                        putString(c.clave, if (c.clave == "tipo" && opcion !in vias) "" else opcion)
                                    }
                                }
                            }
                        }
                        if (c.clave == "nacimiento") {
                            FechaTramite(value) { fecha ->
                                values = Bundle(values).apply { putString(c.clave, fecha) }
                            }
                        } else if (opciones == null || (c.clave == "tipo" && tipoVia == "Otro")) KTextField(value, { next ->
                            if (c.clave == "localidad") localidadEditada = next != values.getString("distrito")
                            values = Bundle(values).apply { putString(c.clave, next) }
                        }, if (c.ancho == 0) "DD/MM/AAAA" else c.titulo,
                            keyboardType = if (c.clave == "dni") KeyboardType.Number else KeyboardType.Text,
                            tecladoEspanol = c.ancho > 0)
                        if (showErrors) form.error(c, value)?.let { Text(it, color = K.ErrorTitle, fontSize = 13.sp) }
                        Spacer(Modifier.height(14.dp))
                    }
                    if (step == 2) Text("Indica una vía, manzana, centro poblado, caserío o referencia para ubicar tu domicilio.", color = K.Muted, fontSize = 13.5.sp)
                    PrimaryButton(if (step == last - 1) "Revisar Formulario 1000" else "Siguiente", {
                        showErrors = true
                        message = ""
                        if (fields.all { form.error(it, values.getString(it.clave).orEmpty()) == null }) {
                            when {
                                step == 2 && listOf("via","manzana","centro","caserio","referencia","urbanizacion").all { values.getString(it).isNullOrBlank() } ->
                                    message = "Completa algún dato de ubicación."
                                step == last - 1 && LocalDate.parse(values.getString("nacimiento"), form.formato).plusYears(65)
                                    .isAfter(LocalDate.parse(values.getString("fecha"), form.formato)) ->
                                    message = "Revisa las fechas. La declaración indica que tienes al menos 65 años."
                                else -> step++
                            }
                        }
                    })
                } else {
                    var preview by remember { mutableStateOf<Bitmap?>(null) }
                    var zoom by remember { mutableStateOf(false) }
                    var leido by remember { mutableStateOf(false) }
                    val dniPerfil = remember { store.getPersonalData()["dni"] }
                    LaunchedEffect(Unit) {
                        try {
                            preview = withContext(Dispatchers.IO) { renderForm(context.cacheDir, generate()) }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            message = "No se pudo abrir el formulario. Vuelve a revisar tus datos."
                        }
                    }
                    Text("Revisa tus datos y la declaración jurada antes de guardar.", color = K.Ink, fontSize = 14.sp)
                    preview?.let { bitmap ->
                        GhostButton(if (zoom) "Ver página completa" else "Ampliar formulario", { zoom = !zoom })
                        Box(if (zoom) Modifier.horizontalScroll(rememberScrollState()) else Modifier.fillMaxWidth()) {
                            Image(bitmap.asImageBitmap(), "Formulario 1000 completado",
                                (if (zoom) Modifier.width(960.dp) else Modifier.fillMaxWidth())
                                    .aspectRatio(bitmap.width.toFloat() / bitmap.height))
                        }
                        Spacer(Modifier.height(14.dp))
                        CheckboxCard(checked = leido, onClick = { leido = !leido }, enabled = !busy) {
                            Text("He leído la declaración jurada y revisado mis datos. Entiendo que Pensión 65 verificará los requisitos, incluida la clasificación de pobreza extrema del Sisfoh.", color = K.Ink, fontSize = 14.sp)
                        }
                        if (dniPerfil == values.getString("dni")) {
                            Spacer(Modifier.height(10.dp))
                            CheckboxCard(checked = recordar, onClick = { recordar = !recordar }, enabled = !busy) {
                                Text("Recordar mis datos en este dispositivo para próximos formularios de Pensión 65 (opcional).", color = K.Ink, fontSize = 14.sp)
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        PrimaryButton(if (busy) "Guardando…" else "Guardar PDF", {
                            message = ""
                            export.launch(name)
                        }, enabled = !busy && leido)
                    }
                    if (!busy) SecondaryButton("Corregir datos", { message = ""; step = 0 })
                }
                if (message.isNotEmpty()) Text(message, color = K.ErrorTitle, fontSize = 13.sp, modifier = Modifier.padding(top = 12.dp))
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}
