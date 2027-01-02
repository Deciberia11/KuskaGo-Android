package pe.kuskago.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import pe.kuskago.app.data.auth.RecoveryException
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pe.kuskago.app.R
import pe.kuskago.app.data.CurrentUser
import pe.kuskago.app.data.KuskaStore
import pe.kuskago.app.ui.components.AndeanStripe
import pe.kuskago.app.ui.components.CheckboxCard
import pe.kuskago.app.ui.components.ErrorCard
import pe.kuskago.app.ui.components.FieldLabel
import pe.kuskago.app.ui.components.KCard
import pe.kuskago.app.ui.components.KTextField
import pe.kuskago.app.ui.components.PrimaryButton
import pe.kuskago.app.ui.components.Screen
import pe.kuskago.app.ui.components.SecondaryButton
import pe.kuskago.app.ui.components.SuccessCheck
import pe.kuskago.app.ui.components.TopBar
import pe.kuskago.app.ui.theme.K
import pe.kuskago.app.ui.theme.KFont
import pe.kuskago.app.ui.components.GhostButton
import pe.kuskago.app.ui.components.IconLabel
import pe.kuskago.app.ui.components.KIcon

private val DNI_REGEX = Regex("^\\d{8}$")
private val PHONE_REGEX = Regex("^9\\d{8}$")
private val EMAIL_REGEX = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")

private fun onlyDigits(text: String, max: Int) = text.filter { it.isDigit() }.take(max)

// =============================================================
// 1. BIENVENIDA
// =============================================================
@Composable
fun WelcomeScreen(onStart: () -> Unit, onHaveAccount: () -> Unit) {
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(
        listOf(K.GreenSoft, K.Bg, K.Bg))).systemBarsPadding()) {
        AndeanStripe()
        BoxWithConstraints(Modifier.weight(1f)) {
            val viewport = maxHeight
            val logoSize = if (viewport < 600.dp) 96.dp else 136.dp
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .heightIn(min = viewport).padding(horizontal = 24.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.SpaceEvenly,
                horizontalAlignment = Alignment.CenterHorizontally) {
                Column(horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Image(painterResource(R.drawable.ic_logo), "Logo de KuskaGo", Modifier.size(logoSize))
                    Text("KuskaGo", fontFamily = KFont.Title, fontSize = 26.sp,
                        fontWeight = FontWeight.ExtraBold, color = K.GreenDark)
                    Text("Tu aliado en cada paso, más cerca de ti.", fontSize = 13.5.sp,
                        color = K.Muted, textAlign = TextAlign.Center)
                }
                Text("Trámites más simples.\nMenos complicaciones. Más oportunidades.",
                    Modifier.fillMaxWidth().padding(vertical = 20.dp), fontFamily = KFont.Title,
                    fontSize = 19.sp, lineHeight = 26.sp, fontWeight = FontWeight.ExtraBold,
                    color = K.Ink, textAlign = TextAlign.Center)
            }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal=24.dp,vertical=12.dp),
            verticalArrangement=Arrangement.spacedBy(8.dp)) {
            PrimaryButton("Comenzar",onStart)
            SecondaryButton("Ya tengo una cuenta",onHaveAccount)
        }
        AndeanStripe()
    }
}

// =============================================================
// 2. INICIAR SESIÓN
// =============================================================
private enum class LoginError { EMPTY, FORMAT, NOT_FOUND }

@Composable
fun LoginScreen(
    store: KuskaStore,
    onBack: () -> Unit,
    onForgot: () -> Unit,
    onSignUp: () -> Unit,
    onLoggedIn: () -> Unit,
) {
    var dni by rememberSaveable { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var rememberMe by rememberSaveable { mutableStateOf(false) }
    var error by remember { mutableStateOf<LoginError?>(null) }
    var recoveryError by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val loginScope = rememberCoroutineScope()

    fun attemptLogin() {
        if (busy) return
        val d = dni.trim()
        if (d.isEmpty() || pass.isBlank()) { error = LoginError.EMPTY; return }
        if (!DNI_REGEX.matches(d)) { error = LoginError.FORMAT; return }
        if (d == KuskaStore.DEMO_DNI) {
            store.setCurrentUser(CurrentUser(d, KuskaStore.DEMO_NAME))
            store.setRememberSession(rememberMe); onLoggedIn(); return
        }
        busy = true; recoveryError = null
        loginScope.launch {
            try {
                if (store.authenticateAccount(d, pass)) {
                    store.setCurrentUser(CurrentUser(d, store.getUser(d)?.name.orEmpty()))
                    store.setRememberSession(rememberMe)
                    pass = ""
                    onLoggedIn()
                } else { error = LoginError.NOT_FOUND }
            } catch (e: CancellationException) { throw e
            } catch (e: RecoveryException) { recoveryError = e.message
            } catch (_: Exception) { recoveryError = "No se pudo iniciar sesión. Inténtalo nuevamente."
            } finally { busy = false }
        }
    }

    val compact = LocalConfiguration.current.screenHeightDp < 760
    Screen {
        TopBar(onBack = onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 4.dp)) {
            if (!compact) {
                Image(painterResource(R.drawable.ic_logo), "Logo de KuskaGo",
                    Modifier.size(48.dp).align(Alignment.CenterHorizontally))
                Spacer(Modifier.height(8.dp))
            }
            Text("Inicia sesión", fontFamily = KFont.Title, fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold, color = K.Ink, modifier = Modifier.padding(bottom = 14.dp))
            error?.let {
                val (title, body) = when (it) {
                    LoginError.EMPTY -> "Completa tus datos" to "Ingresa tu DNI y contraseña."
                    LoginError.FORMAT -> "DNI inválido" to "Ingresa los ocho dígitos de tu DNI."
                    LoginError.NOT_FOUND -> "Datos no válidos" to "Revisa tu DNI y contraseña."
                }
                ErrorCard(title, body, Modifier.padding(bottom = 10.dp))
            }
            recoveryError?.let { ErrorCard("No se pudo iniciar sesión", it, Modifier.padding(bottom = 10.dp)) }
            if (store.recoveryBinding(dni.trim()) != null) {
                Text("Esta cuenta usa la contraseña de su correo vinculado. Para iniciar sesión necesitas internet.",
                    color = K.Muted, modifier = Modifier.padding(bottom = 10.dp))
            }
            FieldLabel("DNI")
            KTextField(dni, { dni = onlyDigits(it, 8); error = null }, "Ingresa tu DNI",
                Modifier.padding(bottom = 12.dp), keyboardType = KeyboardType.Number, enabled = !busy)
            FieldLabel("Contraseña")
            KTextField(pass, { pass = it; error = null }, "Ingresa tu contraseña",
                Modifier.padding(bottom = 4.dp), password = true, enabled = !busy)
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .toggleable(rememberMe, role = Role.Checkbox, onValueChange = { rememberMe = it }),
                verticalAlignment = Alignment.CenterVertically) {
                Checkbox(rememberMe, null, colors = CheckboxDefaults.colors(checkedColor = K.Green))
                Text("Recordarme", fontSize = 13.5.sp, color = K.Label)
            }
            GhostButton("¿Olvidaste tu contraseña? / Activar correo", { if (!busy) onForgot() }, fontSize = 13.sp)
            Spacer(Modifier.height(8.dp))
            PrimaryButton(if (busy) "Comprobando…" else "Iniciar sesión", ::attemptLogin,
                enabled = !busy && DNI_REGEX.matches(dni.trim()) && pass.isNotBlank())
            Spacer(Modifier.height(12.dp))
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("¿Primera vez en KuskaGo?", fontSize = 13.sp, color = K.Ink,
                fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.CenterHorizontally))
            SecondaryButton("Crear cuenta nueva", onSignUp)
        }
    }
}

// =============================================================
// 3. CREAR CUENTA
// =============================================================
private enum class SignUpError(val title: String, val body: String) {
    EXISTS("Este DNI ya tiene una cuenta", "Inicia sesión con esa cuenta o usa otro DNI para crear una nueva."),
    NAME("Falta tu nombre", "Ingresa tus nombres completos para crear la cuenta."),
    DNI("DNI inválido", "El DNI debe tener exactamente 8 números, sin letras."),
    PHONE("Celular inválido", "El celular debe tener 9 números, empezar con 9 y no contener letras, espacios ni caracteres especiales."),
    PASS("Falta tu contraseña", "Crea una contraseña para continuar."),
    MISMATCH("Las contraseñas no coinciden", "Revisa \"Contraseña\" y \"Confirmar contraseña\": deben ser iguales."),
    EMAIL("Correo inválido", "Ingresa un correo con formato válido (ej. usuario@correo.com) o déjalo vacío."),
}

@Composable
fun SignUpScreen(store: KuskaStore, onBack: () -> Unit, onGoToLogin: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var dni by rememberSaveable { mutableStateOf("") }
    var phone by rememberSaveable { mutableStateOf("") }
    var pass by rememberSaveable { mutableStateOf("") }
    var pass2 by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var address by rememberSaveable { mutableStateOf("") }
    var district by rememberSaveable { mutableStateOf("") }
    var done by rememberSaveable { mutableStateOf(false) }
    var error by remember { mutableStateOf<SignUpError?>(null) }

    fun create() {
        val n = name.trim()
        val e = email.trim()
        error = when {
            n.isEmpty() -> SignUpError.NAME
            !DNI_REGEX.matches(dni.trim()) -> SignUpError.DNI
            store.accountExists(dni.trim()) -> SignUpError.EXISTS
            !PHONE_REGEX.matches(phone.trim()) -> SignUpError.PHONE
            pass.isBlank() -> SignUpError.PASS
            pass != pass2 -> SignUpError.MISMATCH
            e.isNotEmpty() && !EMAIL_REGEX.matches(e) -> SignUpError.EMAIL
            else -> null
        }
        if (error == null) {
            store.saveUser(dni.trim(), n, phone.trim(), pass, e)
            store.saveAddressFor(dni.trim(), address, district)
            done = true
        }
    }

    Screen {
        if (done) {
            val first = name.trim().split(" ").firstOrNull().orEmpty().ifEmpty { "vecino" }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(40.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterVertically),
            ) {
                SuccessCheck()
                Text(
                    "¡Cuenta creada, $first!",
                    fontFamily = KFont.Title,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = K.Ink,
                    textAlign = TextAlign.Center,
                )
                Text(
                    "Cuenta creada correctamente. Ahora inicia sesión con tu DNI y contraseña.",
                    fontSize = 14.5.sp,
                    color = K.Muted,
                    textAlign = TextAlign.Center,
                    lineHeight = 21.sp,
                )
            }
            Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 20.dp)) {
                PrimaryButton("Ir a iniciar sesión", onGoToLogin)
            }
        } else {
            SignUpForm(
                error = error,
                name = name, onName = { name = it; error = null },
                dni = dni, onDni = { dni = onlyDigits(it, 8); error = null },
                phone = phone, onPhone = { phone = onlyDigits(it, 9); error = null },
                pass = pass, onPass = { pass = it; error = null },
                pass2 = pass2, onPass2 = { pass2 = it; error = null },
                email = email, onEmail = { email = it; error = null },
                address = address, onAddress = { address = it },
                district = district, onDistrict = { district = it },
                onScanned = { d ->
                    d.fullName?.let { name = it }
                    d.dni?.let { dni = it }
                    d.address?.let { address = it }
                    d.district?.let { district = it }
                    error = null
                },
                onLocated = { g ->
                    g.address?.let { address = it }
                    g.district?.let { district = it }
                },
                onBack = onBack,
                onCreate = ::create,
            )
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.SignUpForm(
    error: SignUpError?,
    name: String, onName: (String) -> Unit,
    dni: String, onDni: (String) -> Unit,
    phone: String, onPhone: (String) -> Unit,
    pass: String, onPass: (String) -> Unit,
    pass2: String, onPass2: (String) -> Unit,
    email: String, onEmail: (String) -> Unit,
    address: String, onAddress: (String) -> Unit,
    district: String, onDistrict: (String) -> Unit,
    onScanned: (pe.kuskago.app.data.identity.DniData) -> Unit,
    onLocated: (pe.kuskago.app.data.identity.AddressGuess) -> Unit,
    onBack: () -> Unit,
    onCreate: () -> Unit,
) {
    TopBar(onBack = onBack, title = "Crear cuenta")
    Column(
        modifier = Modifier
            .weight(1f)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 4.dp),
    ) {
        error?.let { ErrorCard(it.title, it.body, Modifier.padding(bottom = 16.dp)) }

        pe.kuskago.app.ui.components.ScanDniCard(onResult = onScanned, modifier = Modifier.padding(bottom = 18.dp))

        FieldLabel("Nombres completos")
        KTextField(name, onName, "Ej. Juan Quispe", Modifier.padding(bottom = 16.dp))
        FieldLabel("DNI")
        KTextField(dni, onDni, "8 dígitos", Modifier.padding(bottom = 16.dp), keyboardType = KeyboardType.Number)
        FieldLabel("Celular")
        KTextField(phone, onPhone, "9xx xxx xxx", Modifier.padding(bottom = 16.dp), keyboardType = KeyboardType.Phone)
        FieldLabel("Contraseña")
        KTextField(pass, onPass, "Crea una contraseña", Modifier.padding(bottom = 16.dp), password = true)
        FieldLabel("Confirmar contraseña")
        KTextField(pass2, onPass2, "Repite tu contraseña", Modifier.padding(bottom = 16.dp), password = true)
        FieldLabel("Correo electrónico", extra = "(opcional)")
        KTextField(email, onEmail, "usuario@correo.com", Modifier.padding(bottom = 16.dp), keyboardType = KeyboardType.Email)
        Text("Escribir el correo no activa la recuperación. Después de crear tu cuenta, usa «Activar correo» desde el inicio de sesión para verificarlo.",
            color = K.Muted, modifier = Modifier.padding(bottom = 16.dp))
        FieldLabel("Dirección de tu casa", extra = "(opcional)")
        KTextField(address, onAddress, "Jr./Av., número, barrio", Modifier.padding(bottom = 8.dp))
        pe.kuskago.app.ui.components.UseMyLocationButton(onResult = onLocated, modifier = Modifier.padding(bottom = 16.dp))
        FieldLabel("Distrito", extra = "(opcional)")
        KTextField(district, onDistrict, "Ej. Puno", Modifier.padding(bottom = 6.dp))
        Text(
            "Con tu dirección y distrito completamos tus trámites y te mostramos las oficinas más cercanas.",
            fontSize = 12.sp, color = K.Muted2, modifier = Modifier.padding(bottom = 22.dp),
        )
        PrimaryButton("Crear cuenta", onCreate)
        Spacer(Modifier.height(20.dp))
    }
}

// =============================================================
// 4. RECUPERAR CONTRASEÑA
// =============================================================
@Composable
fun ForgotPasswordScreen(store: KuskaStore, onExit: () -> Unit, onGoToLogin: () -> Unit, onSupport: () -> Unit = {}) {
    EmailRecoveryScreen(store, onExit, onGoToLogin, onSupport)
    /* La recuperación real vive en una pantalla independiente para conservar el estilo del acceso. */
}

@Composable
private fun Hint(text: String) {
    Text(text, fontSize = 15.sp, color = K.Muted, modifier = Modifier.padding(bottom = 20.dp))
}

private fun maskEmail(email: String): String {
    val at = email.indexOf('@')
    if (at <= 0) return email
    return email.take(1) + "***" + email.substring(at)
}
