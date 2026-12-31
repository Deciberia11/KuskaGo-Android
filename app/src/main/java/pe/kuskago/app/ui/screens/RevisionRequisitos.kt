package pe.kuskago.app.ui.screens

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pe.kuskago.app.ui.components.CheckboxCard
import pe.kuskago.app.ui.components.KProgress
import pe.kuskago.app.ui.theme.K

// Solo se guardan marcas de lectura durante el asistente. No certifican la posesión de documentos.
@Composable
internal fun recordarRevision(ambito: String, pasos: List<String>): MutableState<BooleanArray> =
    key(ambito, pasos.hashCode()) {
        rememberSaveable(ambito, pasos) { mutableStateOf(BooleanArray(pasos.size)) }
    }

@Composable
internal fun RevisionRequisitos(
    pasos: List<String>, etiquetas: Map<String, String>, revision: MutableState<BooleanArray>,
    inicioLocal: Int? = null
) {
    if (pasos.isEmpty()) return
    val marcas = revision.value
    val cantidad = marcas.count { it }
    Text("Indicaciones revisadas · $cantidad de ${pasos.size}", color = K.Ink,
        fontWeight = FontWeight.Bold, fontSize = 14.sp)
    KProgress(cantidad.toFloat() / pasos.size)
    Text("Marca lo que ya revisaste. Las marcas se conservan mientras completas este trámite.",
        color = K.Muted, fontSize = 13.sp)
    pasos.forEachIndexed { i, paso ->
        if (i == inicioLocal) Text(TITULO_LOCAL, color = K.Ink,
            fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.padding(bottom = 6.dp))
        CheckboxCard(marcas[i], {
            revision.value = marcas.copyOf().also { it[i] = !it[i] }
        }, modifier = Modifier.padding(bottom = 6.dp)) {
            Text(etiquetas.orientar(paso), color = K.Ink, fontSize = 14.sp)
        }
    }
}
