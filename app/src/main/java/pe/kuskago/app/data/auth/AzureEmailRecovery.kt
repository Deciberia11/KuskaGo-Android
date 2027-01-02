package pe.kuskago.app.data.auth

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import pe.kuskago.app.BuildConfig
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI

/** HTTPS client for the team's ASP.NET Core Identity service. No mail credentials in Android. */
class AzureEmailRecovery(context: Context) {
    private val origin = BuildConfig.ACCOUNT_API_URL.trimEnd('/')
    val configured: Boolean get() = runCatching {
        val uri = URI(origin)
        uri.scheme == "https" && !uri.host.isNullOrBlank() && uri.userInfo == null &&
            uri.rawQuery == null && uri.fragment == null && uri.path.isNullOrEmpty()
    }.getOrDefault(false)

    fun originForBinding(): String {
        if (!configured) throw RecoveryException("El servicio de correo no está configurado.")
        return origin
    }

    fun requireProject(binding: RecoveryBinding) {
        if (!configured || binding.project != origin) {
            throw RecoveryException("Esta versión no tiene la dirección del servicio donde vinculaste tu correo. Contacta a soporte; tus datos locales se conservan.")
        }
    }

    private suspend fun <T> operation(timeoutMs: Long = 35_000, block: suspend () -> T): T {
        if (!configured) throw RecoveryException("El servicio de correo aún no está configurado en esta versión. Tu cuenta local se conserva.")
        return try {
            withTimeout(timeoutMs) { withContext(Dispatchers.IO) { block() } }
        } catch (_: TimeoutCancellationException) {
            throw RecoveryException("La solicitud demoró demasiado. Revisa tu conexión e inténtalo nuevamente.")
        } catch (e: CancellationException) { throw e
        } catch (e: RecoveryException) { throw e
        } catch (_: IOException) {
            throw RecoveryException("No se pudo conectar con el servicio. La recuperación y un nuevo inicio de sesión necesitan internet.")
        }
    }

    private fun request(path: String, body: JSONObject? = null, token: String? = null): JSONObject {
        val connection = URI(origin + path).toURL().openConnection() as HttpURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 8_000
            connection.readTimeout = 8_000
            connection.requestMethod = if (body == null) "GET" else "POST"
            connection.setRequestProperty("Accept", "application/json")
            token?.let { connection.setRequestProperty("Authorization", "Bearer $it") }
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                val bytes = body.toString().toByteArray(Charsets.UTF_8)
                connection.setFixedLengthStreamingMode(bytes.size)
                connection.outputStream.use { it.write(bytes) }
            }
            val status = connection.responseCode
            if (status !in 200..299) {
                // Only known machine-readable reasons are translated. Never expose raw server bodies.
                val problem = runCatching {
                    val raw = connection.errorStream?.bufferedReader(Charsets.UTF_8)?.use { reader ->
                        val result = StringBuilder()
                        val chunk = CharArray(2048)
                        while (result.length < 65_536) {
                            val count = reader.read(chunk, 0, minOf(chunk.size, 65_536 - result.length))
                            if (count < 0) break
                            result.append(chunk, 0, count)
                        }
                        result.toString()
                    }.orEmpty()
                    JSONObject(raw)
                }.getOrNull()
                if (status == 429 && problem?.optString("code") == "MAIL_DAILY_LIMIT") {
                    val seconds = problem.optInt("retryAfterSeconds", 3600).coerceIn(1, 86400)
                    val minutes = (seconds + 59) / 60
                    val wait = if (minutes < 60) "$minutes minutos" else "${(minutes + 59) / 60} horas"
                    throw RecoveryException("Se alcanzó el límite diario de correos. No se envió otro mensaje. Podrás solicitar uno nuevo en aproximadamente $wait. Tu contraseña no cambió por este intento.")
                }
                if (status == 503 && problem?.optString("code") == "MAIL_DELIVERY_UNAVAILABLE") {
                    throw RecoveryException("El servicio de envío no aceptó el correo. Tu contraseña no cambió. Inténtalo más tarde o contacta a soporte.")
                }
                if (status == 401 && path == "/identity/login") {
                    throw RecoveryPolicy.loginFailure(problem?.optString("detail").orEmpty())
                }
                if (status == 400 && path == "/identity/register") {
                    val codes = problem?.optJSONObject("errors")
                    if (codes != null && listOf("PasswordTooShort", "PasswordRequiresDigit", "PasswordRequiresLower", "PasswordRequiresUniqueChars").any { codes.has(it) }) {
                        throw RecoveryException("La contraseña no cumple los requisitos. Usa al menos 8 caracteres, una minúscula (a-z), un número y caracteres distintos.")
                    }
                }
                throw RecoveryException(when (status) {
                    401, 403 -> "No pudimos iniciar sesión. Comprueba el correo completo y usa la última contraseña de KuskaGo. Abre también el enlace de verificación. Si repetiste varios intentos, espera 15 minutos."
                    400, 409 -> "No se pudo activar el correo. Si ya lo usaste en KuskaGo, marca «Ya registré este correo» y reenvía la verificación."
                    429 -> "Hay demasiados intentos. Espera unos minutos antes de volver a intentar."
                    else -> "El servicio no pudo completar la solicitud. Inténtalo más tarde o contacta a soporte."
                })
            }
            val output = ByteArrayOutputStream()
            connection.inputStream.use { input ->
                val chunk = ByteArray(4096)
                while (true) {
                    val count = input.read(chunk)
                    if (count < 0) break
                    if (output.size() + count > 65_536) throw IOException("Respuesta demasiado grande")
                    output.write(chunk, 0, count)
                }
            }
            val text = output.toString("UTF-8")
            return if (text.isBlank()) JSONObject() else JSONObject(text)
        } finally { connection.disconnect() }
    }

    suspend fun sendVerification(email: String, password: String, existing: Boolean) = operation {
        RecoveryPolicy.requireEmail(email)
        if (!existing && (password.length < 8 || password.none { it in 'a'..'z' } || password.none { it in '0'..'9' })) {
            throw RecoveryException("La contraseña necesita 8 caracteres, una letra minúscula (a-z) y un número. Corrígela y vuelve a enviar.")
        }
        if (existing) {
            request("/identity/resendConfirmationEmail", JSONObject().put("email", email))
        } else {
            request("/identity/register", JSONObject().put("email", email).put("password", password))
        }
        Unit
    }

    private suspend fun session(email: String, password: String): Pair<RecoveryIdentity, String> {
        RecoveryPolicy.requireEmail(email)
        val result = request("/identity/login", JSONObject().put("email", email).put("password", password))
        val token = result.optString("accessToken")
        if (token.isBlank()) throw RecoveryException("El servicio no devolvió una sesión válida.")
        currentCoroutineContext().ensureActive()
        val profile = request("/account/me", token = token)
        val identity = RecoveryIdentity(profile.getString("uid"), profile.getString("email"),
            profile.getString("issuer"), profile.optBoolean("verified", false))
        if (identity.project != origin) throw RecoveryException("La respuesta no corresponde al servicio configurado.")
        RecoveryPolicy.requireVerified(identity)
        return identity to token
    }

    suspend fun signIn(email: String, password: String): RecoveryIdentity = operation { session(email, password).first }

    /** Short-lived bearer exists only for the requested operation, never persisted. */
    internal suspend fun <T> authenticated(email: String, password: String,
        block: suspend (RecoveryIdentity, String, String) -> T): T = operation(180_000) {
        val (identity, token) = session(email, password)
        block(identity, origin, token)
    }

    suspend fun requestPasswordReset(email: String, channel: RecoveryChannel = RecoveryChannel.EMAIL) = operation {
        RecoveryPolicy.requireChannel(channel)
        RecoveryPolicy.requireEmail(email)
        request("/identity/forgotPassword", JSONObject().put("email", email))
        Unit
    }

    suspend fun delete(binding: RecoveryBinding, password: String) = operation {
        requireProject(binding)
        val (identity, token) = session(binding.email, password)
        RecoveryPolicy.requireSameAccount(binding, identity)
        currentCoroutineContext().ensureActive()
        request("/account/delete", JSONObject().put("password", password), token)
        Unit
    }
}
