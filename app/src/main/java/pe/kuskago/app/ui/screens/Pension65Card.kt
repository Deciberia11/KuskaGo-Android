package pe.kuskago.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import pe.kuskago.app.BuildConfig
import pe.kuskago.app.data.db.FichaPension
import pe.kuskago.app.data.db.MIDIS
import pe.kuskago.app.data.db.fichaPension
import pe.kuskago.app.ui.components.KCard
import pe.kuskago.app.ui.components.openUrl
import pe.kuskago.app.ui.theme.K
import java.time.LocalDate

private const val FORM = "https://cdn.www.gob.pe/uploads/document/file/7142749/6130657-resolucion-de-direccion-ejecutiva-000087-2024-de.pdf?v=1730162576#page=3"

@Composable
internal fun Pension65Card() {
    val context = LocalContext.current
    val etiquetas = etiquetasGuia("pension65")
    var ficha by remember { mutableStateOf<FichaPension?>(null) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var status by remember { mutableStateOf("Cargando requisitos…") }
    val pasos = ficha?.requisitos.orEmpty()
    val revisados = recordarRevision("pension65", pasos)
    LaunchedEffect(Unit) {
        try {
            ficha = fichaPension(context, false)
            status = "Copia local"
            if (BuildConfig.PENSION65_URL.isNotBlank()) {
                status = "Buscando actualizaciones…"
                ficha = fichaPension(context, true)
                status = "Versión consultada en el servidor"
            }
        } catch (ex: CancellationException) {
            throw ex
        } catch (_: Exception) {
            status = if (ficha == null) "Consulta los requisitos en el MIDIS." else "Sin actualizar. Se muestra la copia local."
        }
    }
    KCard(Modifier.fillMaxWidth().padding(bottom = 14.dp), background = K.SkyBg, borderColor = K.SkyBorder) {
        Text("Antes de solicitar Pensión 65", fontWeight = FontWeight.Bold, color = K.Ink)
        Text("Revisa la declaración antes de firmar o colocar tu huella. Lleva también una copia de tu DNI.", color = K.Ink, fontSize = 14.sp)
        TextButton(onClick = { expanded = !expanded }) {
            Text(if (expanded) "Ocultar requisitos" else "Ver requisitos y formulario oficial", color = K.SkyText)
        }
        if (expanded) {
            RevisionRequisitos(pasos, etiquetas, revisados)
            Text(status + (ficha?.let { " · v${it.version}" } ?: ""), color = K.Muted, fontSize = 13.sp)
            TextButton(onClick = { context.openUrl(MIDIS) }) { Text("Consultar fuente del MIDIS", color = K.SkyText) }
            TextButton(onClick = { context.openUrl(FORM) }) { Text("Abrir Formulario 1000", color = K.SkyText) }
            if (pasos.isNotEmpty()) {
                val fecha = LocalDate.now()
                val guia = Guia("Pensión 65", "MIDIS", "Formulario 1000", pasos,
                    listOf("Fuente del MIDIS" to MIDIS, "Formulario 1000" to FORM), emptyList())
                AccionesRequisitos(guia, fecha.format(fechaTramite), "Pensión 65 - $fecha.pdf")
            }
            Text("Si ya recibes Pensión 65", fontWeight = FontWeight.Bold, color = K.Ink)
            Text("El cobro por otra persona se tramita por separado. Revisa cuándo corresponde y qué documentos debes firmar.", color = K.Ink, fontSize = 14.sp)
            TextButton(onClick = { context.openUrl("https://www.gob.pe/27357-autorizar-a-una-tercera-persona-para-cobrar-subvencion-de-pension-65") }) {
                Text("Consultar el trámite de cobro por terceros", color = K.SkyText)
            }
            TextButton(onClick = { context.openUrl("https://www.gob.pe/institucion/pension65/informes-publicaciones/2910686-terceros-autorizados") }) {
                Text("Ver solicitud, declaración jurada y revocatoria", color = K.SkyText)
            }
        }
    }
}
