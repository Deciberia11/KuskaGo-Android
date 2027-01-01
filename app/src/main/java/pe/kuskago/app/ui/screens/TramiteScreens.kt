package pe.kuskago.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pe.kuskago.app.Route
import pe.kuskago.app.data.KuskaStore
import pe.kuskago.app.data.StoredDoc
import pe.kuskago.app.ui.components.Chip
import pe.kuskago.app.ui.components.GhostButton
import pe.kuskago.app.ui.components.KCard
import pe.kuskago.app.ui.components.OptionChip
import pe.kuskago.app.ui.components.KTextField
import pe.kuskago.app.ui.components.ListItemRow
import pe.kuskago.app.ui.components.PillTabs
import pe.kuskago.app.ui.components.PrimaryButton
import pe.kuskago.app.ui.components.Screen
import pe.kuskago.app.ui.components.SecondaryButton
import pe.kuskago.app.ui.components.SuccessCheck
import pe.kuskago.app.ui.components.TopBar
import pe.kuskago.app.ui.components.buildDocHtml
import pe.kuskago.app.ui.components.openUrl
import pe.kuskago.app.ui.components.printHtml
import pe.kuskago.app.ui.components.shareText
import pe.kuskago.app.ui.theme.K
import pe.kuskago.app.ui.theme.KFont
import pe.kuskago.app.ui.components.IconLabel
import pe.kuskago.app.ui.components.KIcon
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val WarnBg = K.WarnBg
private val WarnText = K.WarnText

private fun todayLabel(): String =
    SimpleDateFormat("dd 'de' MMMM 'de' yyyy", Locale.forLanguageTag("es-PE")).format(Date())

private fun shortDate(): String =
    SimpleDateFormat("d MMM yyyy", Locale.forLanguageTag("es-PE")).format(Date())

@Composable
private fun ScrollBody(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 4.dp),
    ) {
        content()
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun Body(text: String, modifier: Modifier = Modifier) {
    Text(text, fontSize = 13.5.sp, color = K.Muted, lineHeight = 19.sp, modifier = modifier.padding(bottom = 14.dp))
}

// =============================================================
// 9. DETALLE DE TRÁMITE (Registro de terreno)
// =============================================================
@Composable
fun TramiteDetailScreen(
    store: KuskaStore,
    initialTab: String,
    onBack: () -> Unit,
    go: (Route) -> Unit,
) {
    val context = LocalContext.current
    var tab by remember(initialTab) { mutableStateOf(initialTab) }
    val docs = remember {
        val nombres = store.getTramites().filter { it.type == "terreno" }.map { it.documentName }.toSet()
        store.getDocs().filter { it.name in nombres && it.name.isNotBlank() }
    }
    var urbano by rememberSaveable { mutableStateOf(true) }
    var preparando by rememberSaveable { mutableStateOf(false) }
    if (preparando) {
        AsistenteTramite("terreno", store, { preparando = false }, go, if (urbano) "Urbano" else "Rural")
        return
    }
    val guia = guiaTramite("terreno", mapOf("zona" to if (urbano) "Urbano" else "Rural"))

    Screen {
        TopBar(onBack = onBack, title = "Registro de terreno")
        PillTabs(
            tabs = listOf(
                "resumen" to "Resumen", "requisitos" to "Requisitos", "documentos" to "Documentos",
                "plantillas" to "Plantillas", "ruta" to "Ruta", "entidad" to "Entidad",
            ),
            selected = tab,
            onSelect = { tab = it },
        )
        Box(Modifier.weight(1f)) {
            ScrollBody {
                when (tab) {
                    "resumen" -> {
                        KCard(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
                            Text("Tipo de predio", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = K.Ink)
                            Row(Modifier.padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OptionChip("Urbano", urbano) { urbano = true }
                                OptionChip("Rural", !urbano) { urbano = false }
                            }
                            Text(guia.indicaciones.first(), fontSize = 12.5.sp, color = K.Muted)
                        }
                        KCard(
                            Modifier.fillMaxWidth().padding(bottom = 16.dp),
                            background = K.SkyBg, borderColor = K.SkyBorder,
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                KIcon(":directionsbus:", size = 24.dp, tint = K.SkyText)
                                Text(
                                    "Confirma si corresponde acudir a COFOPRI o al gobierno regional.",
                                    fontSize = 12.5.sp, color = K.SkyText, fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                        PrimaryButton("Ver pasos detallados", { tab = "requisitos" })
                        Spacer(Modifier.height(12.dp))
                        SecondaryButton("Preparar ficha del predio", { preparando = true })
                    }

                    "requisitos" -> {
                        Section(guia.entidad, guia.indicaciones.joinToString("\n\n"))
                        guia.enlaces.forEach { (nombre, url) -> GhostButton(nombre, { context.openUrl(url) }) }
                        PrimaryButton("Preparar ficha del predio", { preparando = true })
                    }

                    "documentos" -> {
                        Body(if (docs.isEmpty()) "Aún no has generado una ficha de terreno." else "Documentos de tus trámites de terreno.")
                        docs.forEach { d ->
                            ListItemRow(d.icon, d.name, d.meta) { go(Route.Documents) }
                        }
                        Spacer(Modifier.height(14.dp))
                        SecondaryButton("Agregar documento", { go(Route.Documents) }, minHeight = 42.dp, fontSize = 14.sp)
                    }

                    "plantillas" -> {
                        Body("Plantillas listas para este trámite.")
                        PrimaryButton("Ver plantillas", { go(Route.Templates) })
                    }

                    "ruta" -> {
                        Body("La ruta es un ejemplo del prototipo. Consulta los requisitos del predio antes de viajar o pagar.")
                        PrimaryButton("Ver Ruta Ciudadana", { go(Route.CitizenRoute) })
                    }

                    else -> {
                        KCard(Modifier.fillMaxWidth().padding(bottom = 14.dp)) {
                            Text(guia.entidad, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = K.Ink)
                            Text(
                                guia.indicaciones.first(),
                                fontSize = 13.sp, color = K.Muted, modifier = Modifier.padding(top = 4.dp, bottom = 10.dp),
                            )
                            IconLabel(":locationon: Consulta las sedes oficiales antes de viajar. Para predios rurales, verifica la autoridad agraria regional.", fontSize = 13.sp, color = K.Label)
                        }
                        SecondaryButton(guia.enlaces.first().first, { context.openUrl(guia.enlaces.first().second) })
                    }
                }
            }
        }
    }
}

// =============================================================
// 10. DETALLE DE REQUISITO
// =============================================================
@Composable
fun RequisitoDetailScreen(
    onBack: () -> Unit,
    go: (Route) -> Unit,
    onEntity: () -> Unit,
) {
    Screen {
        TopBar(onBack = onBack, title = "Constancia de posesión")
        Box(Modifier.weight(1f)) {
            ScrollBody {
                Box(Modifier.padding(bottom = 16.dp)) { Chip("Pendiente", WarnBg, WarnText) }
                Section("¿Qué es?", "Documento municipal para solicitar servicios básicos. No acredita la propiedad del terreno.")
                Section("¿Dónde lo consigo?", "Consulta a la municipalidad del distrito del predio.")
                Section("¿Cómo obtenerlo?", "Para servicios básicos prepara la solicitud con nombre, dirección y número de DNI, un plano simple y un acta municipal o policial firmada por todos los colindantes. Consulta el TUPA de tu municipio.")
                Spacer(Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PrimaryButton("Subir documento", { go(Route.Documents) })
                    SecondaryButton("Usar documento guardado", { go(Route.Documents) })
                    SecondaryButton(":recordvoiceover: Traducir este documento", { go(Route.Translator) })
                    SecondaryButton("Usar plantilla de solicitud", { go(Route.Templates) })
                    SecondaryButton("Ver entidad", onEntity)
                    GhostButton("Volver", onBack)
                }
            }
        }
    }
}

@Composable
private fun Section(title: String, body: String) {
    Text(title, fontWeight = FontWeight.ExtraBold, fontSize = 14.5.sp, color = K.Ink, modifier = Modifier.padding(bottom = 6.dp))
    Text(body, fontSize = 13.5.sp, color = K.Label, lineHeight = 20.sp, modifier = Modifier.padding(bottom = 16.dp))
}

// =============================================================
// 11. PLANTILLAS
// =============================================================
private data class TemplateDef(val title: String, val intro: (String, String, String) -> String)

private val TEMPLATES = listOf(
    TemplateDef("Declaración jurada de posesión") { n, d, t ->
        "Yo, $n, identificado con DNI, declaro bajo juramento que ejerzo posesión pacífica, continua y pública del terreno ubicado en $d desde hace $t."
    },
)

@Composable
fun TemplatesScreen(
    store: KuskaStore,
    onExit: () -> Unit,
    go: (Route) -> Unit,
) {
    val context = LocalContext.current
    var step by rememberSaveable { mutableStateOf("list") }
    val known = remember { store.getPersonalData() }
    var name by rememberSaveable { mutableStateOf(known["nombre"] ?: store.getProfile().name) }
    var address by rememberSaveable { mutableStateOf(known["predio_direccion"] ?: known["predio_ubicacion"] ?: "") }
    var time by rememberSaveable { mutableStateOf(known["posesion_tiempo"] ?: "") }
    var showErrors by remember { mutableStateOf(false) }

    val order = listOf("list", "fill", "preview", "saved")
    fun back() {
        val i = order.indexOf(step)
        if (i in 1..2) step = order[i - 1] else onExit()
    }
    BackHandler(enabled = step == "fill" || step == "preview") { back() }

    if (step == "constancia") {
        TramiteWizardScreen("constancia", store, { step = "list" }, go)
        return
    }
    val tpl = TEMPLATES.first()
    val bodyText = tpl.intro(name.trim().textoTramite(), address.trim().textoTramite(), time.trim().textoTramite())
    fun html() = buildDocHtml(tpl.title, todayLabel(), bodyText, emptyList())
    fun saveDoc() {
        store.addDoc(StoredDoc(tpl.title + ".pdf", "Plantilla · ${shortDate()}", ":editnote:", content = bodyText))
        store.savePersonalData(mapOf("nombre" to name.textoTramite(), "predio_direccion" to address.textoTramite(), "posesion_tiempo" to time.textoTramite()))
    }

    Screen {
        TopBar(onBack = ::back, title = "Plantillas")
        Box(Modifier.weight(1f)) {
            ScrollBody {
                when (step) {
                    "list" -> {
                        Body("Elige la plantilla que necesitas para tu trámite.")
                        ListItemRow(":editnote:", "Solicitud de constancia de posesión", "Servicios básicos · PDF") { step = "constancia" }
                        TEMPLATES.forEach { t ->
                            ListItemRow(":editnote:", t.title, "Editable · PDF") { step = "fill" }
                        }
                    }

                    "fill" -> {
                        Text(tpl.title, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = K.Ink, modifier = Modifier.padding(bottom = 14.dp))
                        if (showErrors) {
                            Text("Completa los tres campos para continuar.", color = K.ErrorTitle, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 10.dp))
                        }
                        EtiquetaConAyuda("terreno", "nombre", "Nombre completo")
                        KTextField(name, { name = it }, "Juan Quispe Mamani", Modifier.padding(bottom = 14.dp), tecladoEspanol = true)
                        EtiquetaConAyuda("terreno", "direccion", "Dirección del terreno")
                        KTextField(address, { address = it }, "Sector, distrito, provincia", Modifier.padding(bottom = 14.dp), tecladoEspanol = true)
                        EtiquetaConAyuda("terreno", "tiempo", "Tiempo de posesión")
                        KTextField(time, { time = it }, "Ej. 8 años", Modifier.padding(bottom = 22.dp), tecladoEspanol = true)
                        PrimaryButton("Vista previa", {
                            if (name.isBlank() || address.isBlank() || time.isBlank()) showErrors = true
                            else { showErrors = false; step = "preview" }
                        })
                    }

                    "preview" -> {
                        KCard(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
                            Text(
                                tpl.title.uppercase(), fontWeight = FontWeight.ExtraBold, fontSize = 13.5.sp, color = K.Ink,
                                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                            )
                            Text(bodyText, fontSize = 12.5.sp, lineHeight = 21.sp, color = K.Ink)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(bottom = 12.dp)) {
                            SecondaryButton("Editar", { step = "fill" }, Modifier.weight(1f), minHeight = 42.dp, fontSize = 14.sp)
                            PrimaryButton("Guardar", { saveDoc(); step = "saved" }, Modifier.weight(1f), fontSize = 14.sp, minHeight = 42.dp)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            SecondaryButton("Descargar", { context.printHtml(tpl.title, html()) }, Modifier.weight(1f), minHeight = 42.dp, fontSize = 13.sp)
                            SecondaryButton("Imprimir", { context.printHtml(tpl.title, html()) }, Modifier.weight(1f), minHeight = 42.dp, fontSize = 13.sp)
                            SecondaryButton("Compartir", { context.shareText(tpl.title, tpl.title.uppercase() + "\n\n" + bodyText) }, Modifier.weight(1f), minHeight = 42.dp, fontSize = 13.sp)
                        }
                        Text(
                            "\"Descargar\" abre el diálogo de impresión: elige \"Guardar como PDF\".",
                            fontSize = 11.5.sp, color = K.Muted2, modifier = Modifier.padding(top = 10.dp),
                        )
                    }

                    else -> {
                        Column(
                            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 36.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            SuccessCheck(76.dp)
                            Text("Documento guardado", fontFamily = KFont.Title, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = K.Ink)
                            Text("Lo encontrarás en Mis documentos.", fontSize = 13.5.sp, color = K.Muted)
                        }
                        PrimaryButton("Volver al trámite", { go(Route.TramiteDetail) })
                        Spacer(Modifier.height(10.dp))
                        SecondaryButton("Ir a Mis documentos", { go(Route.Documents) })
                    }
                }
            }
        }
    }
}
