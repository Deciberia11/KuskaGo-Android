package pe.kuskago.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pe.kuskago.app.data.KuskaStore
import pe.kuskago.app.data.auth.CloudAccountBackup
import pe.kuskago.app.data.auth.RecoveryException
import pe.kuskago.app.ui.components.*
import pe.kuskago.app.ui.theme.K

@Composable
fun AccountBackupScreen(store: KuskaStore, onExit: () -> Unit) {
    var showLink by remember { mutableStateOf(false) }
    if (showLink) {
        EmailRecoveryScreen(store, { showLink = false }, onExit, onExit)
        return
    }
    val context = LocalContext.current
    val backup = remember(store) { CloudAccountBackup(context, store) }
    val linkedEmail = store.currentUser()?.let { store.recoveryBinding(it.dni)?.email }.orEmpty()
    var email by remember { mutableStateOf(linkedEmail) }
    var password by remember { mutableStateOf("") }
    var consent by remember { mutableStateOf(false) }
    var replace by remember { mutableStateOf(false) }
    var details by remember { mutableStateOf(false) }
    var restoring by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val ready = !busy && consent && store.emailRecovery.configured && email.isNotBlank() && password.isNotBlank()
    BackHandler(busy) { }
    fun run(restore: Boolean) {
        if (!ready || (restore && !replace)) return
        busy = true; message = null; error = null
        scope.launch {
            try {
                message = withContext(Dispatchers.IO) {
                    if (restore) backup.restore(email.trim(), password) else backup.upload(email.trim(), password)
                }
                password = ""; replace = false
            } catch (e: CancellationException) { throw e
            } catch (e: RecoveryException) { error = e.message
            } catch (_: Exception) { error = "No se completó la operación. Revisa tu conexión y la disponibilidad de los archivos. No se guardará una copia parcial."
            } finally { busy = false }
        }
    }
    if (!restoring && (store.currentUser() == null || linkedEmail.isBlank())) {
        Screen {
            TopBar(onBack = onExit, title = "Copia de seguridad")
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                if (store.currentUser() == null) {
                    Text("Primero inicia sesión en KuskaGo para guardar los datos de tu cuenta.", color = K.Ink)
                    Text("Cambiar la contraseña desde el correo no inicia sesión automáticamente en la app.", color = K.Muted)
                    PrimaryButton("Volver e iniciar sesión", onExit)
                } else {
                    Text("Falta terminar de vincular tu correo antes de guardar una copia.", color = K.Ink)
                    Text("Abre el enlace recibido y después pulsa Terminar en la vinculación.", color = K.Muted)
                    PrimaryButton("Vincular mi correo", { showLink = true })
                }
                SecondaryButton("Tengo una copia y quiero restaurarla", { restoring = true; error = null })
                SecondaryButton("Volver", onExit)
            }
        }
        return
    }
    val missingRequirement = when {
        busy -> null
        !store.emailRecovery.configured -> "El servicio de cuentas no está configurado."
        email.isBlank() -> "Escribe el correo de tu cuenta con copia."
        password.isBlank() -> "Escribe tu contraseña actual de KuskaGo."
        !consent -> "Marca la autorización para continuar."
        restoring && !replace -> "Confirma que deseas reemplazar los datos de esta cuenta."
        else -> null
    }
    Screen {
        TopBar(onBack = { if (!busy) onExit() }, title = "Copia de seguridad")
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Guarda tu familia, trámites y documentos para recuperarlos en otro teléfono.", color = K.Ink)
            Text("La copia es manual. Guárdala de nuevo después de hacer cambios.", color = K.Muted)
            if (!store.emailRecovery.configured) ErrorCard("Configuración pendiente", "El servicio de cuentas aún no está conectado a esta versión.")
            FieldLabel("Correo verificado de KuskaGo")
            KTextField(email, { email = it }, "usuario@correo.com", keyboardType = KeyboardType.Email, enabled = !busy && linkedEmail.isBlank())
            if (email.trim().endsWith("@gmail.con", ignoreCase = true)) {
                Text("¿Quisiste escribir gmail.com? Revisa tu correo antes de continuar.", color = K.Muted)
                SecondaryButton("Corregir a gmail.com", { if (!busy) { email = email.trim().dropLast(3) + "com"; error = null } })
            }
            if (!restoring && store.currentUser() != null && linkedEmail.isBlank()) {
                Text("Antes de guardar, termina de vincular tu correo en Perfil. Recibir el mensaje no basta: vuelve a la activación y pulsa Terminar.", color = K.Muted)
            }
            FieldLabel("Contraseña de KuskaGo")
            KTextField(password, { password = it }, "La última que creaste en KuskaGo", password = true, enabled = !busy)
            Text("Si cambiaste la contraseña desde el correo, usa la nueva aquí también.", color = K.Muted)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(consent, { consent = it }, enabled = !busy)
                Text("Acepto guardar mis datos y documentos en mi cuenta.", color = K.Label, modifier = Modifier.weight(1f))
            }
            missingRequirement?.let { Text(it, color = K.Muted) }
            if (!restoring) PrimaryButton(if (busy) "Procesando…" else "Guardar copia", { run(false) },
                enabled = ready && store.currentUser() != null && linkedEmail.isNotBlank())
            SecondaryButton(if (restoring) "Volver a guardar copia" else "Quiero restaurar una copia", {
                if (!busy) { restoring = !restoring; replace = false; error = null; message = null }
            })
            if (restoring) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(replace, { replace = it }, enabled = !busy)
                Text("Acepto reemplazar los datos de esta cuenta por la última copia. Perderé los cambios sin respaldar.", color = K.Label, modifier = Modifier.weight(1f))
            }
            PrimaryButton("Restaurar la última copia", { run(true) }, enabled = ready && replace)
            }
            SecondaryButton(if (details) "Ocultar detalles" else "Qué incluye la copia", { details = !details })
            if (details) {
                Text("Se guardan en Azure tu perfil, familia, trámites, avances, preferencias, foto y documentos. Solo tu cuenta verificada puede acceder. Necesitas internet y haber activado tu correo.", color = K.Muted)
                Text("Hasta 40 archivos: 20 MB por archivo y 25 MB en total. Se conservan las dos últimas copias completas. En otro teléfono puedes restaurar sin crear una cuenta local.", color = K.Muted)
            }
            error?.let { ErrorCard("Revisa la copia", it) }
            message?.let { Text(it, color = K.GreenDark) }
            SecondaryButton("Volver", { if (!busy) onExit() })
            Spacer(Modifier.height(16.dp))
        }
    }
}
