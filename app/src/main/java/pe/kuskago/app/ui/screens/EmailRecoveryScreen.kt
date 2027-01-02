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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import pe.kuskago.app.data.KuskaStore
import pe.kuskago.app.data.auth.RecoveryException
import pe.kuskago.app.data.auth.RecoveryFailure
import pe.kuskago.app.ui.components.*
import pe.kuskago.app.ui.theme.K

@Composable
fun EmailRecoveryScreen(store: KuskaStore, onExit: () -> Unit, onLogin: () -> Unit, onSupport: () -> Unit) {
    var showBackup by remember { mutableStateOf(false) }
    if (showBackup) { AccountBackupScreen(store) { showBackup = false }; return }
    var activation by remember { mutableStateOf(false) }
    var step by remember { mutableStateOf(0) }
    var dni by remember { mutableStateOf(store.currentUser()?.dni.orEmpty()) }
    var email by remember { mutableStateOf("") }
    // Passwords and the current step stay in memory only.
    var localPassword by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var existing by remember { mutableStateOf(false) }
    var consent by remember { mutableStateOf(false) }
    var details by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var failure by remember { mutableStateOf<RecoveryFailure?>(null) }
    var lockedUntil by remember { mutableStateOf(0L) }
    var retryAt by remember { mutableStateOf(0L) }
    var now by remember { mutableStateOf(android.os.SystemClock.elapsedRealtime()) }
    val remaining = ((retryAt - now + 999) / 1000).coerceAtLeast(0)
    val scope = rememberCoroutineScope()
    val validEmail = email.trim().let { it.length <= 254 && Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$").matches(it) }
    val passwordValid = password.length >= 8 && password.any { it in 'a'..'z' } && password.any { it in '0'..'9' }
    LaunchedEffect(retryAt, lockedUntil) {
        do { now = android.os.SystemClock.elapsedRealtime(); if (now < maxOf(retryAt, lockedUntil)) delay(1000) } while (now < maxOf(retryAt, lockedUntil))
    }
    fun request(block: suspend () -> String) {
        if (busy) return
        busy = true; error = null; failure = null; message = null
        scope.launch {
            try { message = block() }
            catch (e: CancellationException) { throw e }
            catch (e: RecoveryException) {
                error = e.message; failure = e.failure
                if (e.failure == RecoveryFailure.LOCKED_OUT) lockedUntil = android.os.SystemClock.elapsedRealtime() + 15 * 60_000
            }
            catch (_: Exception) { error = "No se completó la solicitud. Tus datos se conservan. Vuelve a intentarlo." }
            finally { busy = false }
        }
    }
    fun back() {
        if (!busy) {
            error = null; message = null
            if (activation && step > 0) step-- else if (activation) activation = false else onExit()
        }
    }
    BackHandler { back() }
    Screen {
        TopBar(onBack = { back() }, title = if (activation) "Vincular mi correo" else "Recuperar contraseña")
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!store.emailRecovery.configured) ErrorCard("Servicio no disponible", "Esta versión no tiene conectado el servicio de cuentas.")
            if (!activation) {
                Text("¿Olvidaste tu contraseña? Escribe el correo que vinculaste a KuskaGo.", color = K.Ink)
                FieldLabel("Tu correo vinculado")
                KTextField(email, { email = it; error = null }, "usuario@correo.com", keyboardType = KeyboardType.Email, enabled = !busy)
                PrimaryButton(if (busy) "Enviando…" else if (remaining > 0) "Reenviar en ${remaining}s" else "Enviar enlace para cambiar contraseña", {
                    request {
                        store.emailRecovery.requestPasswordReset(email.trim())
                        retryAt = android.os.SystemClock.elapsedRealtime() + 60_000
                        "Si el correo está registrado, recibirás un enlace. Ábrelo, crea la contraseña y vuelve a iniciar sesión. Revisa también Spam."
                    }
                }, enabled = !busy && store.emailRecovery.configured && validEmail && remaining == 0L)
                SecondaryButton("Aún no vinculé mi correo", { if (!busy) { activation = true; step = 0; error = null; message = null } })
            } else {
                Text("Paso ${step + 1} de 3 · " + when (step) { 0 -> "Tu cuenta en este teléfono"; 1 -> "Elige tu correo"; else -> "Verifica y termina" }, color = K.Ink)
                when (step) {
                    0 -> {
                        Text("Necesitas recordar la contraseña actual de tu cuenta para vincular un correo por primera vez.", color = K.Muted)
                        FieldLabel("DNI de tu cuenta")
                        KTextField(dni, { dni = it.filter(Char::isDigit).take(8) }, "8 dígitos", keyboardType = KeyboardType.Number, enabled = !busy)
                        FieldLabel("Contraseña actual en este teléfono")
                        KTextField(localPassword, { localPassword = it }, "La que usas para entrar a KuskaGo", password = true, enabled = !busy)
                        PrimaryButton("Continuar", { step = 1; error = null; message = null }, enabled = dni.length == 8 && localPassword.isNotBlank())
                        Text("Si olvidaste esta contraseña y nunca vinculaste un correo, contacta a soporte.", color = K.Muted)
                    }
                    1 -> {
                        FieldLabel("Correo que puedes abrir")
                        KTextField(email, { email = it; error = null }, "usuario@correo.com", keyboardType = KeyboardType.Email, enabled = !busy)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(existing, { existing = it; error = null }, enabled = !busy)
                            Text("Ya activé este correo antes en KuskaGo", color = K.Label, modifier = Modifier.weight(1f))
                        }
                        FieldLabel(if (existing) "Contraseña de tu cuenta con correo" else "Crea una contraseña para tu cuenta con correo")
                        KTextField(password, { password = it; error = null }, "Contraseña de KuskaGo", password = true, enabled = !busy)
                        Text(if (existing) "Es la contraseña que creaste antes para este correo. Reenviar no la cambia. Si la restableciste, usa la nueva; no la de Gmail." else "Al menos 8 caracteres, una minúscula (a-z) y un número. No uses la contraseña de Gmail.", color = K.Muted)
                        if (!existing) {
                            FieldLabel("Repite la contraseña")
                            KTextField(confirmation, { confirmation = it }, "Repite la nueva contraseña", password = true, enabled = !busy)
                            if (confirmation.isNotEmpty() && confirmation != password) Text("Las contraseñas aún no coinciden.", color = K.Muted)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(consent, { consent = it }, enabled = !busy)
                            Text("Acepto vincular mi cuenta con este correo.", color = K.Label, modifier = Modifier.weight(1f))
                        }
                        PrimaryButton(if (busy) "Enviando…" else if (remaining > 0) "Reenviar en ${remaining}s" else "Enviar verificación", {
                            request {
                                store.sendRecoveryVerification(dni, localPassword, email, password, existing)
                                existing = true; step = 2
                                retryAt = android.os.SystemClock.elapsedRealtime() + 60_000
                                "Abre el mensaje y pulsa Verificar mi correo. Después pulsa Terminar o inicia sesión con tu DNI y la contraseña de este correo."
                            }
                        }, enabled = !busy && store.emailRecovery.configured && validEmail && consent && (if (existing) password.isNotBlank() else passwordValid && password == confirmation) && remaining == 0L)
                        if (!consent) Text("Marca la autorización para continuar.", color = K.Muted)
                    }
                    else -> {
                        Text("Abre el correo enviado a ${email.trim()} y pulsa Verificar mi correo. Después vuelve aquí.", color = K.Ink)
                        Text("¿Cambiaste tu contraseña desde el correo? Escribe aquí la más reciente.", color = K.Muted)
                        FieldLabel("Contraseña actual de la cuenta con correo")
                        KTextField(password, { password = it; error = null }, "La última contraseña de KuskaGo", password = true, enabled = !busy)
                        PrimaryButton(if (busy) "Comprobando…" else if (now < lockedUntil) "Acceso temporalmente bloqueado" else "Ya lo verifiqué · Terminar", {
                            request {
                                store.completeRecoveryLink(dni, localPassword, email, password)
                                localPassword = ""; password = ""; confirmation = ""; consent = false
                                activation = false; step = 0
                                "Correo vinculado. Inicia sesión con tu DNI y esta contraseña. Después guarda tu copia en Perfil > Copia de seguridad."
                            }
                        }, enabled = !busy && password.isNotBlank() && now >= lockedUntil)
                        SecondaryButton(if (remaining > 0) "Reenviar en ${remaining}s" else "No llegó: reenviar correo", {
                            if (remaining == 0L) request {
                                store.sendRecoveryVerification(dni, localPassword, email, password, true)
                                retryAt = android.os.SystemClock.elapsedRealtime() + 60_000
                                "Verificación solicitada. Revisa Entrada y Spam."
                            }
                        })
                        SecondaryButton("Corregir correo o contraseña", { if (!busy) { step = 1; error = null; message = null } })
                    }
                }
            }
            error?.let { ErrorCard("No se completó", it) }
            if (failure == RecoveryFailure.INVALID_CREDENTIALS || failure == RecoveryFailure.LOCKED_OUT) {
                SecondaryButton("Cambiar mi contraseña", {
                    if (!busy) { activation = false; step = 0; error = null; failure = null; message = null; password = ""; confirmation = "" }
                })
            }
            message?.let { Text(it, color = K.GreenDark) }
            SecondaryButton(if (details) "Ocultar ayuda" else "Necesito ayuda", { details = !details })
            if (details) {
                Text("Recuperar cambia la contraseña de una cuenta con correo. Vincular se hace una sola vez mientras recuerdas tu contraseña local. Una copia de seguridad guarda tus datos y se realiza por separado. Usamos Azure y un proveedor de correo para estos servicios.", color = K.Muted)
                SecondaryButton("Contactar soporte", { if (!busy) onSupport() })
            }
            SecondaryButton("Volver a iniciar sesión", { if (!busy) onLogin() })
            SecondaryButton("Copia de seguridad", { if (!busy) showBackup = true })
            Spacer(Modifier.height(16.dp))
        }
    }
}
