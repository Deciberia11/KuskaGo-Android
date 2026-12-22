package pe.kuskago.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import pe.kuskago.app.Route
import pe.kuskago.app.data.FamilyMember
import pe.kuskago.app.data.KuskaStore
import pe.kuskago.app.ui.components.*
import pe.kuskago.app.ui.theme.K

/** Datos locales y elección explícita: no asigna titular ni herederos automáticamente. */
@Composable
fun FamilyScreen(store: KuskaStore, onExit: () -> Unit, go: (Route) -> Unit,
    onFamilyWizard: (List<String>) -> Unit) {
    val account = store.currentUser()?.dni.orEmpty()
    val family = remember(account) { mutableStateListOf<FamilyMember>().apply { addAll(store.getFamily()) } }
    var step by rememberSaveable(account) { mutableStateOf("list") }
    var editingDni by rememberSaveable(account) { mutableStateOf<String?>(null) }
    var selected by rememberSaveable(account) { mutableStateOf(emptyList<String>()) }
    var name by rememberSaveable(account) { mutableStateOf("") }
    var relation by rememberSaveable(account) { mutableStateOf("") }
    var dni by rememberSaveable(account) { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var removing by remember { mutableStateOf<FamilyMember?>(null) }
    fun back() { if (step == "list") onExit() else { step="list"; error=null } }
    BackHandler(step != "list") { back() }

    Screen {
        TopBar(::back, when(step) { "edit" -> if (editingDni == null) "Agregar familiar" else "Editar familiar"; "select" -> "Elegir familiares"; else -> "Mi familia" })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal=20.dp,vertical=8.dp),
            verticalArrangement=Arrangement.spacedBy(12.dp)) {
            when(step) {
                "list" -> {
                    KCard {
                        Text("¿Para qué sirve Mi familia?", color=K.Ink,fontWeight=FontWeight.Bold)
                        Text("Guarda nombres, parentescos y DNI en este teléfono para no volver a escribirlos. Cada cuenta tiene su propia lista.",color=K.Muted)
                        Text("En sucesión intestada puedes elegir qué nombres proponer en la ficha y revisarlos antes de generar el documento. Guardar un familiar no le crea una cuenta ni acredita que sea heredero.",color=K.Muted)
                    }
                    if (family.isEmpty()) Text("Todavía no agregaste familiares. Empieza con Agregar familiar.",color=K.Muted)
                    family.forEach { member ->
                        KCard(Modifier.fillMaxWidth()) {
                            Text(member.name,color=K.Ink,fontWeight=FontWeight.Bold)
                            Text("${member.relation} · DNI ${member.dni}",color=K.Muted)
                            SecondaryButton("Editar datos", {
                                editingDni=member.dni; name=member.name; relation=member.relation; dni=member.dni
                                error=null; step="edit"
                            },Modifier.padding(top=8.dp))
                            SecondaryButton("Quitar de Mi familia", { removing=member },Modifier.padding(top=8.dp),contentColor=K.ErrorTitle)
                        }
                    }
                    SecondaryButton("Agregar familiar", { editingDni=null; name=""; relation=""; dni=""; error=null; step="edit" })
                    PrimaryButton("Preparar sucesión con familiares", { selected=emptyList(); step="select" },enabled=family.isNotEmpty())
                    Text("Por ahora la reutilización de nombres está disponible en la ficha de sucesión. Los demás trámites solicitan sus datos en el formulario correspondiente.",color=K.Muted)
                    SecondaryButton("Ver mis trámites", { go(Route.MyTramites) })
                }
                "edit" -> {
                    error?.let { ErrorCard("Revisa los datos",it) }
                    FieldLabel("Nombre completo")
                    KTextField(name,{name=it;error=null},"Nombres y apellidos del familiar")
                    FieldLabel("Parentesco contigo")
                    KTextField(relation,{relation=it;error=null},"Ej. madre, hijo, cónyuge")
                    FieldLabel("DNI")
                    KTextField(dni,{dni=it.filter(Char::isDigit).take(8);error=null},"8 dígitos",keyboardType=KeyboardType.Number)
                    PrimaryButton("Guardar familiar", {
                        val index=family.indexOfFirst { it.dni == editingDni }
                        error=when {
                            name.trim().isEmpty() -> "Escribe el nombre del familiar."
                            relation.trim().isEmpty() -> "Indica el parentesco contigo."
                            !dni.matches(Regex("[0-9]{8}")) -> "El DNI debe tener exactamente ocho dígitos."
                            dni == account -> "Tus datos ya están en tu perfil. Aquí agrega a un familiar."
                            family.withIndex().any { it.index != index && it.value.dni == dni } -> "Ya hay un familiar con este DNI. Edita sus datos en la lista."
                            else -> null
                        }
                        if (error == null) {
                            val member=FamilyMember(name.trim(),relation.trim(),dni,":person:")
                            if (index >= 0) family[index]=member else family.add(member)
                            store.saveFamily(family.toList()); selected=emptyList(); step="list"
                        }
                    })
                }
                else -> {
                    Text("Elige a las personas que deseas proponer como presuntos herederos en la ficha. La condición y el vínculo con la persona fallecida deben revisarse en el formulario y con la entidad.",color=K.Ink)
                    Text("Los nombres elegidos se completarán para que los revises. El solicitante y la persona fallecida se completan por separado; el parentesco contigo no se copiará como vínculo con el fallecido.",color=K.Muted)
                    family.forEach { member ->
                        CheckboxCard(member.dni in selected, {
                            selected=if (member.dni in selected) selected-member.dni else selected+member.dni
                        }) { Text(member.name,color=K.Ink,modifier=Modifier.weight(1f)) }
                    }
                    PrimaryButton("Revisar nombres en la ficha de sucesión", {
                        onFamilyWizard(family.filter { it.dni in selected }.map { it.dni })
                    },enabled=selected.any { candidate -> family.any { it.dni == candidate } })
                    SecondaryButton("Abrir ficha sin completar nombres", { onFamilyWizard(emptyList()) })
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
    removing?.let { member ->
        AlertDialog(onDismissRequest={removing=null},title={Text("¿Quitar a este familiar?")},
            text={Text("Se quitará a ${member.name} de la lista. Los documentos y trámites que ya generaste se conservan.")},
            confirmButton={TextButton(onClick={
                family.removeAll { it.dni == member.dni }; selected=selected-member.dni
                store.saveFamily(family.toList()); removing=null
            }) { Text("Quitar",color=K.ErrorTitle) }},
            dismissButton={TextButton(onClick={removing=null}) { Text("Cancelar") }})
    }
}
