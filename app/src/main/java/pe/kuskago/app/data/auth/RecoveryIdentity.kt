package pe.kuskago.app.data.auth

enum class RecoveryChannel { EMAIL, SMS }

data class RecoveryIdentity(val uid: String, val email: String, val project: String, val verified: Boolean)

data class RecoveryBinding(val uid: String, val email: String, val project: String)

enum class RecoveryFailure { UNVERIFIED, INVALID_CREDENTIALS, LOCKED_OUT, UNKNOWN }

class RecoveryException(message: String, val failure: RecoveryFailure? = null) : Exception(message)

/** The UID and project, never a typed DNI or email alone, identify a linked account. */
object RecoveryPolicy {
    fun loginFailure(detail: String): RecoveryException = when (detail) {
        "NotAllowed" -> RecoveryException("El servidor aún no permite acceder a esta cuenta. Abre el correo de verificación más reciente; comprobará la cuenta al terminar. Si la página dice que está verificada y este aviso continúa, contacta a soporte.", RecoveryFailure.UNVERIFIED)
        "LockedOut" -> RecoveryException("El acceso está bloqueado temporalmente por varios intentos. Espera 15 minutos. Puedes recuperar tu contraseña sin seguir probando aquí.", RecoveryFailure.LOCKED_OUT)
        "Failed" -> RecoveryException("El correo y la contraseña no coinciden. Reenviar la verificación no cambia la contraseña que ya tenías. Si no la recuerdas, elige Cambiar mi contraseña.", RecoveryFailure.INVALID_CREDENTIALS)
        else -> RecoveryException("No se pudo iniciar sesión. El servidor no indicó una causa reconocida. Contacta a soporte sin compartir tu contraseña.", RecoveryFailure.UNKNOWN)
    }

    fun requireEmail(email: String) {
        if (email.length > 254 || !Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$").matches(email)) {
            throw RecoveryException("Ingresa un correo válido.")
        }
    }

    fun requireVerified(identity: RecoveryIdentity) {
        if (identity.uid.isBlank() || identity.project.isBlank() || !identity.verified) {
            throw RecoveryException("Primero abre el enlace de verificación que enviamos a tu correo.")
        }
        requireEmail(identity.email)
    }

    fun requireSameAccount(binding: RecoveryBinding, identity: RecoveryIdentity) {
        requireVerified(identity)
        if (binding.uid != identity.uid || binding.project != identity.project) {
            throw RecoveryException("Ese correo no corresponde a la cuenta vinculada en este teléfono.")
        }
    }

    fun requireChannel(channel: RecoveryChannel) {
        if (channel != RecoveryChannel.EMAIL) {
            throw RecoveryException("La recuperación por SMS aún no está habilitada. Usa tu correo verificado.")
        }
    }
}
