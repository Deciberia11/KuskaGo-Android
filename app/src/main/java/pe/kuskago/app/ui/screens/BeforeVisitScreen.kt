package pe.kuskago.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import pe.kuskago.app.data.KuskaStore
import pe.kuskago.app.ui.components.*
import pe.kuskago.app.ui.theme.K

@Composable
fun BeforeVisitScreen(store: KuskaStore, onBack: () -> Unit, onRoute: () -> Unit, onGuide: (String) -> Unit) {
    val items = remember { store.getTramites() }
    var selected by rememberSaveable { mutableStateOf(items.firstOrNull()?.id) }
    var checks by remember(selected) { mutableStateOf(selected?.let { store.getVisitChecks(it) } ?: emptySet()) }
    val item = items.firstOrNull { it.id == selected }
    Screen {
        TopBar(onBack, "Antes de acudir a la entidad")
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Text("Comprueba lo necesario para tu visita. Esta lista no cambia el avance de Ruta Ciudadana ni presenta una solicitud.", color = K.Muted)
            if (items.isEmpty()) {
                Text("Primero guarda un trámite para preparar su visita.", color = K.Ink, modifier = Modifier.padding(vertical = 16.dp))
                SecondaryButton("Ver mis trámites y su ruta", onRoute)
            }
            items.forEach { t ->
                CheckboxCard(t.id == selected, { selected = t.id }, role = Role.RadioButton, modifier = Modifier.padding(top = 10.dp)) {
                    Text(t.title, color = K.Ink, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                }
            }
            item?.let { t ->
                Text(t.entity, color = K.Ink, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 16.dp))
                listOf("Revisé los requisitos vigentes para mi caso.",
                    "Reuní mi identificación y los documentos que me corresponden.",
                    "Confirmé que esta sede atiende mi trámite y mi jurisdicción.",
                    "Confirmé el horario, el canal y si necesito cita.",
                    "Verifiqué si hay pagos y cómo se hacen, o que no corresponden.").forEachIndexed { i, label ->
                    val n = i + 1
                    CheckboxCard(n in checks, {
                        checks = if (n in checks) checks - n else checks + n
                        store.saveVisitChecks(t.id, checks)
                    }, modifier = Modifier.padding(bottom = 10.dp)) { Text(label, color = K.Ink, modifier = Modifier.weight(1f)) }
                }
                Text(if (checks.size == 5) "Completaste tu revisión personal. Confirma cualquier cambio con la entidad antes de acudir."
                    else "Faltan ${5-checks.size} comprobaciones antes de tu visita.", color = K.Ink, modifier = Modifier.padding(vertical = 12.dp))
                SecondaryButton("Consultar requisitos de este trámite", { onGuide(t.type) })
                SecondaryButton("Ver avance en Ruta Ciudadana", onRoute, Modifier.padding(top = 10.dp, bottom = 20.dp))
            }
        }
    }
}
