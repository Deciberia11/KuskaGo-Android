package pe.kuskago.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import pe.kuskago.app.data.translator.AiClient
import pe.kuskago.app.ui.components.*
import pe.kuskago.app.ui.theme.K
import pe.kuskago.app.ui.theme.KFont

@Composable
internal fun EtiquetaConAyuda(tipo: String, id: String, titulo: String, extra: String? = null) {
    val ayuda = ayudaPregunta(tipo, id, titulo)
    if (ayuda == null) {
        FieldLabel(titulo, extra)
        return
    }
    var abierta by remember(tipo, id, titulo) { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { FieldLabel(titulo, extra) }
        IconButton(onClick = { abierta = true }, modifier = Modifier.size(48.dp).semantics {
            contentDescription = "Ayuda para $titulo"
        }) {
            Box(Modifier.size(30.dp).background(K.Menta, CircleShape), contentAlignment = Alignment.Center) {
                Text("?", Modifier.clearAndSetSemantics {}, color = K.Green, fontFamily = KFont.Title,
                    fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }
        }
    }
    if (abierta) Dialog(onDismissRequest = { abierta = false }) {
        PanelAyuda(titulo, ayuda) { abierta = false }
    }
}

@Composable
private fun PanelAyuda(titulo: String, ayuda: String, cerrar: () -> Unit) {
    val voz = rememberSpeaker()
    val contexto = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var respuesta by remember { mutableStateOf<String?>(null) }
    var esperando by remember { mutableStateOf(false) }
    var fallo by remember { mutableStateOf(false) }
    Surface(shape = RoundedCornerShape(24.dp), color = K.Bg) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(titulo, Modifier.semantics { heading() }, fontFamily = KFont.Title,
                    fontWeight = FontWeight.Bold, fontSize = 19.sp, color = K.Ink)
                Text(ayuda, fontFamily = KFont.Body, fontSize = 16.sp, lineHeight = 23.sp, color = K.Ink)
                respuesta?.let {
                    Text("KuskaIA · Puede equivocarse", fontFamily = KFont.Title, color = K.Green,
                        fontWeight = FontWeight.Bold)
                    Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        fontFamily = KFont.Body, color = K.Ink, fontSize = 16.sp, lineHeight = 23.sp)
                }
                GhostButton(if (voz.isSpeaking) "Detener lectura" else "Escuchar", {
                    if (voz.isSpeaking) voz.stop() else voz(listOfNotNull(titulo, ayuda, respuesta).joinToString(". "))
                })
                if (respuesta == null) {
                    Text(when {
                        esperando -> "Consultando a KuskaIA…"
                        fallo -> "KuskaIA no pudo dar otra explicación. Puedes continuar con la ayuda de arriba."
                        else -> "Si pides otra explicación, KuskaIA recibirá el texto de ayuda sin tus respuestas. Necesita internet."
                    }, Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        fontFamily = KFont.Body, fontSize = 14.sp, color = K.Ink)
                    if (!esperando) GhostButton(if (fallo) "Reintentar con KuskaIA" else "Explicar con KuskaIA", {
                        if (!esperando) {
                            esperando = true
                            scope.launch {
                                try {
                                    val resultado = AiClient.explain(AiClient.load(contexto), ayuda,
                                        "¿Qué me piden aquí? Dímelo con otras palabras en una frase sencilla, sin decidir por mí.")
                                    respuesta = (resultado as? AiClient.Outcome.Ok)?.text?.let(::respuestaBreve)
                                        ?.takeUnless { it.equals(ayuda, ignoreCase = true) }
                                    fallo = respuesta == null
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: Exception) {
                                    fallo = true
                                } finally {
                                    esperando = false
                                }
                            }
                        }
                    })
                }
            }
            PrimaryButton("Volver al formulario", cerrar)
        }
    }
}
