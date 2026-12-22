package pe.kuskago.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import pe.kuskago.app.Route
import pe.kuskago.app.data.KuskaStore
import pe.kuskago.app.ui.components.*
import pe.kuskago.app.ui.theme.K

internal data class Alert(val id:String,val kind:String,val chip:String,val title:String,
    val summary:String,val body:String,val tramiteId:Long)

/** Avisos locales vinculados al registro concreto, sin observaciones ni plazos inventados. */
internal fun buildAlerts(store:KuskaStore):List<Alert> = store.getTramites().mapNotNull { t ->
    val days=((System.currentTimeMillis()-t.updated).coerceAtLeast(0)/86_400_000L)
    val generated=t.status==KuskaStore.STATUS_GENERATED
    val submitted=t.status==KuskaStore.STATUS_SUBMITTED
    if (!generated && !submitted) return@mapNotNull null
    val reminder=generated && days>=3
    Alert("t${t.id}:${t.status}:${t.updated}:$reminder",if(generated) "important" else "info",
        if(reminder) "RECORDATORIO" else if(generated) "DOCUMENTO LISTO" else "SEGUIMIENTO",
        if(reminder) "Revisa cómo presentar: ${t.title}" else if(generated) "Documento listo: ${t.title}" else "Consulta el estado: ${t.title}",
        if(generated) "Tienes un documento guardado para este trámite." else "Registraste este trámite como presentado.",
        if(generated) "Revisa los requisitos, la firma y el canal de ${t.entity} antes de presentar. Generar el documento en KuskaGo no registra una presentación ante la entidad."
        else "Según tu registro en KuskaGo, presentaste este trámite. Consulta la respuesta con ${t.entity} y actualiza el avance cuando la recibas.", t.id)
}

internal fun unreadAlertCount(store:KuskaStore):Int = buildAlerts(store).count { !store.isAlertRead(it.id) }

@Composable
fun AlertsScreen(store:KuskaStore,onExit:()->Unit,go:(Route)->Unit,onOpenTramite:(Long)->Unit) {
    val revision by store.alertChanges.collectAsState()
    val alerts=remember(revision) { buildAlerts(store) }
    var filter by rememberSaveable { mutableStateOf("all") }
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    val open=alerts.firstOrNull { it.id==openId }
    BackHandler(openId!=null) { openId=null }
    val shown=alerts.filter { filter=="all" || (filter=="unread" && !store.isAlertRead(it.id)) || it.kind==filter }
    Screen {
        TopBar({if(openId!=null) openId=null else onExit()},if(open==null) "KuskaAlert" else "Detalle del aviso")
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal=20.dp,vertical=8.dp),
            verticalArrangement=Arrangement.spacedBy(12.dp)) {
            if (open==null) {
                Text("Avisos basados en los trámites que guardas y actualizas en KuskaGo. Consulta las respuestas y los plazos con la entidad.",color=K.Muted)
                PillTabs(listOf("all" to "Todos (${alerts.size})","unread" to "Sin leer (${unreadAlertCount(store)})",
                    "important" to "Importantes (${alerts.count { it.kind=="important" }})","info" to "Seguimiento (${alerts.count { it.kind=="info" }})"),filter,{filter=it})
                if(shown.isEmpty()) Text(if(alerts.isEmpty()) "No tienes avisos. Aparecerán al guardar documentos o registrar la presentación de un trámite."
                    else "No hay avisos en este filtro.",color=K.Muted)
                shown.forEach { alert ->
                    val unread=!store.isAlertRead(alert.id)
                    KCard(Modifier.fillMaxWidth(),borderColor=if(unread) K.Green else K.Border,
                        onClick={store.markAlertRead(alert.id);openId=alert.id}) {
                        Text("${alert.chip} · ${if(unread) "Sin leer" else "Leído"}",color=K.Green,fontWeight=FontWeight.Bold)
                        Text(alert.title,color=K.Ink,fontWeight=FontWeight.Bold)
                        Text(alert.summary,color=K.Muted)
                    }
                }
                if(unreadAlertCount(store)>0) SecondaryButton("Marcar todos como leídos", {store.markAlertsRead(alerts.map { it.id })})
                SecondaryButton("Actualizar avisos", {store.refreshAlerts()})
            } else {
                Text(open.title,color=K.Ink,fontWeight=FontWeight.Bold)
                Text(open.body,color=K.Muted)
                PrimaryButton("Abrir este trámite", {
                    if(store.getTramites().any { it.id==open.tramiteId }) {
                        store.markAlertRead(open.id); onOpenTramite(open.tramiteId)
                    } else { store.refreshAlerts();openId=null }
                })
                SecondaryButton("Marcar como no leído", {store.markAlertUnread(open.id);openId=null})
                SecondaryButton("Volver a los avisos", {openId=null})
            }
        }
        MainBottomNav(Route.Alerts,go)
    }
}
