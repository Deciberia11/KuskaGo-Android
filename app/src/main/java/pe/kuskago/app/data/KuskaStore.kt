package pe.kuskago.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import pe.kuskago.app.data.db.DatoUsuarioEntity
import pe.kuskago.app.data.db.DocumentoEntity
import pe.kuskago.app.data.db.FamiliarEntity
import pe.kuskago.app.data.db.KuskaDatabase
import pe.kuskago.app.data.db.PasoRutaEntity
import pe.kuskago.app.data.db.PreferenciasEntity
import pe.kuskago.app.data.db.SesionEntity
import pe.kuskago.app.data.db.TramiteEntity
import pe.kuskago.app.data.db.UsuarioEntity
import java.security.MessageDigest
import pe.kuskago.app.data.auth.AzureEmailRecovery
import pe.kuskago.app.data.auth.RecoveryBinding
import pe.kuskago.app.data.auth.RecoveryException
import pe.kuskago.app.data.auth.RecoveryPolicy
import pe.kuskago.app.data.auth.PendingRecovery
import pe.kuskago.app.data.auth.RecoveryIdentity
import pe.kuskago.app.data.auth.RecoveryFailure

// ---------- Modelos que usan las pantallas ----------

data class UserAccount(
    val name: String,
    val phone: String,
    val passHash: String,
    val email: String,
)

data class CurrentUser(val dni: String, val name: String)

data class AccessPrefs(
    val big: Boolean = false,
    val listen: Boolean = false,
    val guided: Boolean = false,
    val contrast: Boolean = false,
    val simple: Boolean = false,
    val translate: Boolean = false,
    val textSize: Int = 3,
    val contrastLevel: Int = 2,
)

data class Profile(val name: String, val dni: String, val phone: String, val place: String)

/** Documento guardado. [content] = texto si se creó en la app; [uri] = archivo elegido del teléfono. */
data class StoredDoc(
    val name: String,
    val meta: String,
    val icon: String,
    val content: String = "",
    val uri: String = "",
)

/** Trámite del usuario para la pantalla "Mis trámites". */
data class MyTramite(
    val id: Long,
    val type: String,
    val title: String,
    val entity: String,
    val status: String,
    val progress: Int,
    val documentName: String,
    val updated: Long,
)

data class FamilyMember(val name: String, val relation: String, val dni: String, val icon: String)

/**
 * Repositorio de KuskaGo (patrón Repository).
 *
 * Es el único punto por el que las pantallas leen y escriben datos. Por dentro usa la
 * base de datos SQLite local [KuskaDatabase] (Room) y convierte las entidades de la base
 * de datos a los modelos simples de arriba.
 *
 * Las cuentas antiguas usan un hash local; las vinculadas delegan la contraseña a Azure.
 */
class KuskaStore(context: Context) {

    private val appContext = context.applicationContext
    val emailRecovery by lazy { AzureEmailRecovery(appContext) }
    private val alertRevision = MutableStateFlow(0)
    val alertChanges: StateFlow<Int> = alertRevision.asStateFlow()
    fun refreshAlerts() { alertRevision.value = alertRevision.value + 1 }

    private fun alertKey(id: String): String? {
        val account = currentUser()?.dni ?: return null
        if (id.length > 180 || !id.matches(Regex("t[0-9]+:(GENERADO|PRESENTADO):[0-9]+:(true|false)"))) return null
        return "alert_read_${account}_$id"
    }
    fun isAlertRead(id: String): Boolean = alertKey(id)?.let { settings.getBoolean(it,false) } ?: true
    fun markAlertRead(id: String) { markAlertsRead(listOf(id)) }
    fun markAlertsRead(ids: List<String>) {
        val editor=settings.edit()
        ids.mapNotNull(::alertKey).forEach { editor.putBoolean(it,true) }
        editor.apply(); refreshAlerts()
    }
    fun markAlertUnread(id: String) {
        alertKey(id)?.let { settings.edit().remove(it).apply() }; refreshAlerts()
    }

    private val db = KuskaDatabase.get(context)
    private val usuarios = db.usuarioDao()
    private val sesion = db.sesionDao()
    private val preferencias = db.preferenciasDao()
    private val documentos = db.documentoDao()
    private val familiares = db.familiarDao()
    private val pasosRuta = db.pasoRutaDao()
    private val datosUsuario = db.datoUsuarioDao()
    private val tramites = db.tramiteDao()

    // ======================= CUENTAS =======================

    fun getUser(dni: String): UserAccount? =
        usuarios.buscar(dni)
            ?.takeIf { it.passHash.isNotBlank() || it.authUid.isNotBlank() }   // la cuenta demo no tiene contraseña propia
            ?.let { UserAccount(it.nombre, it.celular, it.passHash, it.correo) }

    fun accountExists(dni: String): Boolean = dni == DEMO_DNI || usuarios.buscar(dni) != null

    fun saveUser(dni: String, name: String, phone: String, password: String, email: String) {
        require(!accountExists(dni)) { "Ya existe una cuenta con ese DNI." }
        usuarios.guardar(
            UsuarioEntity(
                dni = dni,
                nombre = name,
                celular = phone,
                passHash = hash(password),
                correo = email,
            )
        )
        prepareFirstUse(dni)
    }

    fun updatePassword(dni: String, newPassword: String): Boolean {
        check(recoveryBinding(dni) == null) { "La contraseña vinculada se cambia mediante el servicio de correo." }
        val updated = usuarios.cambiarPassword(dni, hash(newPassword)) > 0
        if (updated) settings.edit().remove(pendingRecoveryKey(dni)).apply()
        return updated
    }

    /** Solo cuentas locales. Una contraseña antigua no debe eludir el restablecimiento remoto. */
    fun checkPassword(dni: String, password: String): Boolean {
        val u = usuarios.buscar(dni) ?: return false
        return u.authUid.isBlank() && u.passHash.isNotBlank() && u.passHash == hash(password)
    }

    fun recoveryBinding(dni: String): RecoveryBinding? = usuarios.buscar(dni)?.let { u ->
        if (u.authUid.isBlank()) null else RecoveryBinding(u.authUid, u.authEmail, u.authProject)
    }

    private fun pendingRecoveryKey(dni: String) = "pending_recovery_$dni"

    private fun pendingRecovery(dni: String): PendingRecovery? {
        val value = settings.getString(pendingRecoveryKey(dni), null) ?: return null
        return try {
            val json = org.json.JSONObject(value)
            PendingRecovery(json.getString("email"), json.getString("project"), json.getString("localOwnerHash"), json.getLong("expiresAt"))
        } catch (_: Exception) {
            throw RecoveryException("No se pudo leer la vinculación pendiente. Vuelve a vincular tu correo; tus datos locales se conservan.")
        }
    }

    private fun finishPendingRecovery(dni: String, pending: PendingRecovery, identity: RecoveryIdentity) {
        db.runInTransaction {
            val user = usuarios.buscar(dni) ?: throw RecoveryException("La cuenta local ya no está disponible.")
            if (user.authUid.isNotBlank()) {
                RecoveryPolicy.requireSameAccount(RecoveryBinding(user.authUid, user.authEmail, user.authProject), identity)
            } else {
                RecoveryPolicy.requirePendingOwner(pending, user.passHash, identity, System.currentTimeMillis())
                val currentPending = pendingRecovery(dni)
                if (currentPending != pending) throw RecoveryException("La vinculación cambió. Vuelve a intentarlo.")
                val owner = usuarios.buscarIdentidad(identity.uid, identity.project)
                if (owner != null && owner.dni != dni) throw RecoveryException("Ese correo ya está vinculado a otra cuenta en este teléfono.")
                usuarios.guardar(user.copy(correo = identity.email, passHash = "", authUid = identity.uid,
                    authProject = identity.project, authEmail = identity.email))
            }
        }
        settings.edit().remove(pendingRecoveryKey(dni)).apply()
    }

    suspend fun authenticateAccount(dni: String, password: String): Boolean {
        val binding = recoveryBinding(dni)
        if (binding != null) {
            emailRecovery.requireProject(binding)
            RecoveryPolicy.requireSameAccount(binding, emailRecovery.signIn(binding.email, password))
            return true
        }
        val pending = pendingRecovery(dni) ?: return checkPassword(dni, password)
        if (pending.expiresAt <= System.currentTimeMillis()) {
            throw RecoveryException("La vinculación pendiente venció. Abre Vincular mi correo y repite el proceso con tu contraseña local. Tus datos se conservan.")
        }
        emailRecovery.requireProject(RecoveryBinding("pending", pending.email, pending.project))
        try {
            val identity = emailRecovery.signIn(pending.email, password)
            finishPendingRecovery(dni, pending, identity)
            return true
        } catch (e: RecoveryException) {
            // Before email confirmation only, the previously proven local password remains usable.
            // Once the server permits login, failed credentials never fall back to the old local hash.
            if (e.failure == RecoveryFailure.UNVERIFIED && checkPassword(dni, password)) return true
            throw e
        }
    }

    private fun requireLocalOwner(dni: String, password: String) {
        if (dni == DEMO_DNI || !checkPassword(dni, password)) {
            throw RecoveryException("Para activar el correo necesitas el DNI y la contraseña actual de tu cuenta local.")
        }
    }

    suspend fun sendRecoveryVerification(dni: String, localPassword: String, email: String,
                                        emailPassword: String, existing: Boolean) {
        requireLocalOwner(dni, localPassword)
        emailRecovery.sendVerification(email.trim(), emailPassword, existing)
        // Save only an ownership snapshot after a successful request; never save the entered passwords.
        requireLocalOwner(dni, localPassword)
        val user = usuarios.buscar(dni) ?: throw RecoveryException("La cuenta local ya no está disponible.")
        val pending = org.json.JSONObject().put("email", email.trim()).put("project", emailRecovery.originForBinding())
            .put("localOwnerHash", user.passHash).put("expiresAt", System.currentTimeMillis() + 24 * 60 * 60_000L)
        if (!settings.edit().putString(pendingRecoveryKey(dni), pending.toString()).commit()) {
            throw RecoveryException("El correo se solicitó, pero no se guardó la vinculación pendiente. Vuelve a intentarlo sin borrar tus datos.")
        }
    }

    suspend fun completeRecoveryLink(dni: String, localPassword: String, email: String, emailPassword: String) {
        recoveryBinding(dni)?.let { binding ->
            emailRecovery.requireProject(binding)
            RecoveryPolicy.requireSameAccount(binding, emailRecovery.signIn(email.trim(), emailPassword))
            settings.edit().remove(pendingRecoveryKey(dni)).apply()
            return
        }
        requireLocalOwner(dni, localPassword)
        val identity = emailRecovery.signIn(email.trim(), emailPassword)
        RecoveryPolicy.requireVerified(identity)
        db.runInTransaction {
            // Recheck ownership after network I/O; never overwrite an account linked meanwhile.
            requireLocalOwner(dni, localPassword)
            val owner = usuarios.buscarIdentidad(identity.uid, identity.project)
            if (owner != null && owner.dni != dni) throw RecoveryException("Ese correo ya está vinculado a otra cuenta en este teléfono.")
            val user = usuarios.buscar(dni) ?: throw RecoveryException("La cuenta local ya no está disponible.")
            usuarios.guardar(user.copy(correo = identity.email, passHash = "",
                authUid = identity.uid, authProject = identity.project, authEmail = identity.email))
        }
        settings.edit().remove(pendingRecoveryKey(dni)).apply()
    }

    /** Una cuenta recién creada debe configurar sus preferencias antes de llegar a Inicio. */
    private fun prepareFirstUse(dni: String) {
        clearAccountGuideState(dni)
        settings.edit().putBoolean("preferences_setup_done_$dni", false).apply()
    }

    private fun clearAccountGuideState(dni: String) {
        val editor = settings.edit()
        settings.all.keys.filter { key ->
            key == "preferences_setup_done_$dni" || key.startsWith("route_steps_${dni}_") || key.startsWith("visit_checks_${dni}_") || key.startsWith("alert_read_${dni}_") ||
                (key.startsWith("tutorial_") && key.endsWith("_$dni"))
        }.forEach { editor.remove(it) }
        editor.apply()
        val guide = appContext.getSharedPreferences("preference_tutorial", Context.MODE_PRIVATE)
        guide.edit().remove("done_$dni").remove("step_$dni")
            .remove("spotlight_done_$dni").remove("spotlight_step_$dni").apply()
    }

    /** Se llama solo después de la confirmación explícita desde Mi perfil. */
    suspend fun deleteCurrentAccount(emailPassword: String = ""): Boolean {
        val dni = dniActual() ?: return false
        recoveryBinding(dni)?.let { binding ->
            if (emailPassword.isBlank()) throw RecoveryException("Confirma la contraseña del correo vinculado.")
            emailRecovery.delete(binding, emailPassword)
        }
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val photo = settings.getString("profile_photo_$dni", null)
            db.runInTransaction {
                check(usuarios.eliminar(dni) == 1) { "No se encontró la cuenta." }
                sesion.cerrar()
            }
            clearAccountGuideState(dni)
            settings.edit().remove(pendingRecoveryKey(dni)).remove("contrast_level_$dni").remove("profile_photo_$dni").putBoolean("remember_session", false).apply()
            // Solo borra la copia privada creada por la app, nunca un archivo de la galería.
            photo?.let { path ->
                runCatching {
                    val file = java.io.File(path).canonicalFile
                    if (file.parentFile == appContext.filesDir.canonicalFile && file.name.startsWith("profile_")) {
                        file.delete()
                    }
                }
            }
            true
        }
    }

    // ======================= SESIÓN =======================

    private val settings = context.applicationContext.getSharedPreferences("kuskago_settings", Context.MODE_PRIVATE)
    init { runCatching { pe.kuskago.app.data.auth.CloudAccountBackup.applyPendingPreferences(appContext) } }

    /** "Recordarme" del inicio de sesión: si es true, la app abre directo en Inicio. */
    fun rememberSession(): Boolean = settings.getBoolean("remember_session", false)

    fun setRememberSession(value: Boolean) {
        settings.edit().putBoolean("remember_session", value).apply()
    }

    // Cada modo completa su propio recorrido. Esta versión vuelve a presentar el
    // tutorial destacado una vez, sin borrar preferencias ni el historial anterior.
    private fun tutorialKey(dni: String, simple: Boolean): String =
        "spotlight_v2_${if (simple) "simple" else "normal"}_$dni"

    fun tutorialStep(dni: String, simple: Boolean): Int =
        settings.getInt("tutorial_step_${tutorialKey(dni, simple)}", 0)

    fun tutorialCompleted(dni: String, simple: Boolean): Boolean {
        if (settings.getBoolean("tutorial_replay_${tutorialKey(dni, simple)}", false)) return false
        return settings.getBoolean("tutorial_completed_${tutorialKey(dni, simple)}", false)
    }

    fun saveTutorialStep(dni: String, simple: Boolean, step: Int) {
        settings.edit().putInt("tutorial_step_${tutorialKey(dni, simple)}", step).apply()
    }

    fun completeTutorial(dni: String, simple: Boolean) {
        settings.edit()
            .putBoolean("tutorial_completed_${tutorialKey(dni, simple)}", true)
            .putBoolean("tutorial_replay_${tutorialKey(dni, simple)}", false)
            .apply()
    }

    fun restartTutorial(simple: Boolean) {
        val dni = dniActual() ?: return
        val key = tutorialKey(dni, simple)
        settings.edit()
            .putInt("tutorial_step_$key", 0)
            .putBoolean("tutorial_replay_$key", true)
            .apply()
    }

    fun currentUser(): CurrentUser? =
        sesion.actual()?.let { CurrentUser(it.dni, it.nombre) }

    /**
     * Abre (o cierra con null) la sesión. Si el usuario aún no existe en la tabla
     * (caso de la cuenta de prueba 12345678) se crea con sus datos de ejemplo.
     */
    fun setCurrentUser(user: CurrentUser?) {
        if (user == null) {
            sesion.cerrar()
            return
        }
        if (usuarios.buscar(user.dni) == null) {
            val demo = user.dni == DEMO_DNI
            usuarios.guardar(UsuarioEntity(dni = user.dni, nombre = user.name, distrito = if (demo) "Puno" else ""))
            if (demo) sembrarDatosIniciales(user.dni)
            prepareFirstUse(user.dni)
        }
        sesion.abrir(SesionEntity(dni = user.dni, nombre = user.name))
    }

    /** DNI del usuario con sesión, o null si no hay sesión (no se guarda nada en ese caso). */
    private fun dniActual(): String? = currentUser()?.dni?.takeIf { it.isNotBlank() }

    // ======================= PREFERENCIAS =======================

    /** Solo una finalización explícita permite saltar la configuración inicial. */
    fun preferencesSetupCompleted(dni: String): Boolean {
        if (dni.isBlank()) return false
        val key = "preferences_setup_done_$dni"
        return settings.getBoolean(key, false)
    }

    /** Guardar una opción no completa la configuración: debe pulsar Continuar u omitirla. */
    fun beginPreferencesSetup(dni: String) {
        if (dni.isNotBlank() && !settings.contains("preferences_setup_done_$dni")) {
            settings.edit().putBoolean("preferences_setup_done_$dni", false).apply()
        }
    }

    fun completePreferencesSetup(dni: String) {
        if (dni.isNotBlank()) settings.edit().putBoolean("preferences_setup_done_$dni", true).apply()
    }

    fun getPrefs(dni: String): AccessPrefs? {
        if (dni.isBlank()) return null
        val p = preferencias.buscar(dni) ?: return null
        return AccessPrefs(
            big = p.textoGrande,
            listen = p.escuchar,
            guided = p.pasoAPaso,
            contrast = p.altoContraste,
            contrastLevel = settings.getInt("contrast_level_$dni", 2).coerceIn(1, 2),
            simple = p.lenguajeSencillo,
            translate = p.traducir,
            textSize = if (p.tamanoTexto in 1..5) p.tamanoTexto else 3,
        )
    }

    fun savePrefs(dni: String, p: AccessPrefs) {
        if (dni.isBlank() || usuarios.buscar(dni) == null) return
        settings.edit().putInt("contrast_level_$dni", p.contrastLevel.coerceIn(1, 2)).apply()
        preferencias.guardar(
            PreferenciasEntity(
                dni = dni,
                textoGrande = p.big,
                escuchar = p.listen,
                pasoAPaso = p.guided,
                altoContraste = p.contrast,
                lenguajeSencillo = p.simple,
                traducir = p.translate,
                tamanoTexto = p.textSize,
            )
        )
    }

    // ======================= PERFIL =======================

    fun profilePhoto(): String? = dniActual()?.let { settings.getString("profile_photo_$it", null) }

    suspend fun saveProfilePhoto(uri: android.net.Uri): String? {
        val dni = dniActual() ?: return null
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            ProfilePhotos.save(appContext, dni, uri)
        }
    }

    fun getProfile(): Profile {
        val cur = currentUser()
        val u = cur?.let { usuarios.buscar(it.dni) }
        return Profile(
            name = u?.nombre?.takeIf { it.isNotBlank() } ?: cur?.name?.takeIf { it.isNotBlank() } ?: "",
            dni = cur?.dni?.takeIf { it.isNotBlank() } ?: "----",
            phone = u?.celular.orEmpty(),
            place = u?.distrito.orEmpty(),
        )
    }

    fun saveProfile(name: String, phone: String, place: String) {
        val cur = currentUser() ?: return
        usuarios.actualizarPerfil(cur.dni, name, phone, place)
        sesion.abrir(SesionEntity(dni = cur.dni, nombre = name))
    }

    // ======================= DOCUMENTOS =======================

    fun getDocs(): List<StoredDoc> {
        val dni = dniActual() ?: return emptyList()
        return documentos.listar(dni).map { StoredDoc(it.nombre, it.meta, it.icono, it.contenido, it.uri) }
    }

    /** Guarda la lista completa en el orden recibido (el primero se muestra arriba). */
    fun saveDocs(docs: List<StoredDoc>) {
        val dni = dniActual() ?: return
        documentos.reemplazarLista(
            dni,
            docs.mapIndexed { i, d ->
                DocumentoEntity(dni = dni, nombre = d.name, meta = d.meta, icono = d.icon, contenido = d.content, uri = d.uri, orden = i)
            },
        )
    }

    fun addDoc(doc: StoredDoc) = saveDocs(listOf(doc) + getDocs())

    // ======================= FAMILIA =======================

    fun getFamily(): List<FamilyMember> {
        val dni = dniActual() ?: return emptyList()
        return familiares.listar(dni).map { FamilyMember(it.nombre, it.parentesco, it.dniFamiliar, it.icono) }
    }

    fun saveFamily(list: List<FamilyMember>) {
        val dni = dniActual() ?: return
        familiares.reemplazarLista(
            dni,
            list.mapIndexed { i, m ->
                FamiliarEntity(dniTitular = dni, nombre = m.name, parentesco = m.relation, dniFamiliar = m.dni, icono = m.icon, orden = i)
            },
        )
    }

    // ======================= RUTA CIUDADANA =======================

    fun getRouteDone(): Set<Int> {
        val dni = dniActual() ?: return emptySet()
        return pasosRuta.completados(dni).toSet()
    }

    fun saveRouteDone(done: Set<Int>) {
        val dni = dniActual() ?: return
        pasosRuta.reemplazar(dni, done.sorted().map { PasoRutaEntity(dni, it) })
    }

    /** Avance manual independiente por cuenta y por trámite; no altera los registros antiguos. */
    fun getRouteDone(tramiteId: Long): Set<Int> {
        val dni = dniActual() ?: return emptySet()
        if (getTramites().none { it.id == tramiteId }) return emptySet()
        return settings.getString("route_steps_${dni}_$tramiteId", "").orEmpty().split(",")
            .mapNotNull { it.toIntOrNull() }.filter { it in 1..5 }.toSet()
    }

    fun saveRouteDone(tramiteId: Long, done: Set<Int>) {
        val dni = dniActual() ?: return
        if (getTramites().none { it.id == tramiteId }) return
        settings.edit().putString("route_steps_${dni}_$tramiteId",
            done.filter { it in 1..5 }.sorted().joinToString(",")).apply()
    }

    fun getVisitChecks(id: Long): Set<Int> {
        val dni = dniActual() ?: return emptySet()
        if (getTramites().none { it.id == id }) return emptySet()
        return settings.getString("visit_checks_${dni}_$id", "").orEmpty().split(",")
            .mapNotNull { it.toIntOrNull() }.filter { it in 1..5 }.toSet()
    }
    fun saveVisitChecks(id: Long, checks: Set<Int>) {
        val dni = dniActual() ?: return
        if (getTramites().none { it.id == id }) return
        settings.edit().putString("visit_checks_${dni}_$id", checks.filter { it in 1..5 }.sorted().joinToString(",")).apply()
    }

    // ======================= MEMORIA DE DATOS PARA TRÁMITES =======================

    /**
     * Todo lo que ya sabemos del usuario: datos de su cuenta (nombre, DNI, celular, distrito)
     * más lo que respondió en trámites anteriores (tabla dato_usuario).
     * Las claves son las de [PERSONAL_LABELS].
     */
    fun getPersonalData(): Map<String, String> {
        val cur = currentUser() ?: return emptyMap()
        val u = usuarios.buscar(cur.dni)
        val base = buildMap {
            put("dni", cur.dni)
            u?.nombre?.takeIf { it.isNotBlank() }?.let { put("nombre", it) }
            u?.celular?.takeIf { it.isNotBlank() }?.let { put("celular", it) }
            u?.distrito?.takeIf { it.isNotBlank() }?.let { put("distrito", it) }
            u?.correo?.takeIf { it.isNotBlank() }?.let { put("correo", it) }
        }
        val extra = datosUsuario.listar(cur.dni).associate { it.clave to it.valor }
        return base + extra.filterValues { it.isNotBlank() }
    }

    /**
     * Guarda las respuestas para no volver a pedirlas.
     * Nombre, celular y distrito actualizan la cuenta; el DNI no se cambia (es el usuario).
     */
    fun savePersonalData(values: Map<String, String>) {
        val cur = currentUser() ?: return
        val clean = values.mapValues { it.value.trim() }.filterValues { it.isNotBlank() }
        if (clean.isEmpty()) return
        val u = usuarios.buscar(cur.dni)
        if (u != null && (clean.containsKey("nombre") || clean.containsKey("celular") || clean.containsKey("distrito"))) {
            usuarios.actualizarPerfil(
                cur.dni,
                clean["nombre"] ?: u.nombre,
                clean["celular"] ?: u.celular,
                clean["distrito"] ?: u.distrito,
            )
            clean["nombre"]?.let { sesion.abrir(SesionEntity(dni = cur.dni, nombre = it)) }
        }
        val otros = clean.filterKeys { it !in ACCOUNT_KEYS }
        if (otros.isNotEmpty()) {
            datosUsuario.guardarTodos(otros.map { (k, v) -> DatoUsuarioEntity(cur.dni, k, v) })
        }
    }

    /** Guarda dirección y distrito de una cuenta recién creada (por ejemplo, leídos del DNI). */
    fun saveAddressFor(dni: String, address: String, district: String) {
        val u = usuarios.buscar(dni) ?: return
        if (district.isNotBlank()) usuarios.actualizarPerfil(dni, u.nombre, u.celular, district.trim())
        if (address.isNotBlank()) datosUsuario.guardarTodos(listOf(DatoUsuarioEntity(dni, "domicilio", address.trim())))
    }

    /** Datos guardados de trámites (para verlos y borrarlos en "Editar datos"). */
    fun getSavedTramiteData(): List<Pair<String, String>> {
        val cur = currentUser() ?: return emptyList()
        return datosUsuario.listar(cur.dni).map { it.clave to it.valor }
    }

    fun deletePersonalData(key: String) {
        val cur = currentUser() ?: return
        datosUsuario.borrar(cur.dni, key)
    }

    // ======================= MIS TRÁMITES =======================

    fun getTramites(): List<MyTramite> {
        val dni = dniActual() ?: return emptyList()
        return tramites.listar(dni).map {
            MyTramite(it.id, it.tipo, it.titulo, it.entidad, it.estado, it.progreso, it.documentoNombre, it.actualizado)
        }
    }

    /** Registra un trámite cuando el usuario genera su documento. */
    fun addTramite(type: String, title: String, entity: String, documentName: String): Long {
        val dni = dniActual() ?: return -1
        return tramites.insertar(
            TramiteEntity(
                dni = dni, tipo = type, titulo = title, entidad = entity,
                estado = STATUS_GENERATED, progreso = 50, documentoNombre = documentName,
            )
        )
    }

    fun setTramiteStatus(id: Long, status: String) {
        val progress = when (status) {
            STATUS_GENERATED -> 50
            STATUS_SUBMITTED -> 80
            STATUS_DONE -> 100
            else -> 60
        }
        tramites.cambiarEstado(id, status, progress, System.currentTimeMillis())
    }

    fun deleteTramite(id: Long) = tramites.borrar(id)

    // ======================= DATOS DE EJEMPLO =======================

    /** Solo la cuenta de demostración recibe los ejemplos del prototipo. */
    private fun sembrarDatosIniciales(dni: String) {
        documentos.reemplazarLista(
            dni,
            DEFAULT_DOCS.mapIndexed { i, d -> DocumentoEntity(dni = dni, nombre = d.name, meta = d.meta, icono = d.icon, orden = i) },
        )
        familiares.reemplazarLista(
            dni,
            DEFAULT_FAMILY.mapIndexed { i, m ->
                FamiliarEntity(dniTitular = dni, nombre = m.name, parentesco = m.relation, dniFamiliar = m.dni, icono = m.icon, orden = i)
            },
        )
        pasosRuta.reemplazar(dni, listOf(PasoRutaEntity(dni, 1), PasoRutaEntity(dni, 2)))
        tramites.insertar(
            TramiteEntity(
                dni = dni, tipo = "terreno", titulo = "Registro de terreno", entidad = "COFOPRI",
                estado = STATUS_IN_PROGRESS, progreso = 60,
            )
        )
    }

    companion object {
        const val STATUS_IN_PROGRESS = "EN_CURSO"
        const val STATUS_GENERATED = "GENERADO"
        const val STATUS_SUBMITTED = "PRESENTADO"
        const val STATUS_DONE = "FINALIZADO"

        /** Datos que viven en la tabla usuario (el resto va a dato_usuario). */
        private val ACCOUNT_KEYS = setOf("nombre", "dni", "celular", "distrito", "correo")

        /** Nombre visible de cada dato que la app recuerda. */
        val PERSONAL_LABELS = mapOf(
            "pension65_nombre" to "Pensión 65 · Nombres y apellidos",
            "pension65_nacimiento" to "Pensión 65 · Fecha de nacimiento",
            "pension65_departamento" to "Pensión 65 · Departamento",
            "pension65_provincia" to "Pensión 65 · Provincia",
            "pension65_distrito" to "Pensión 65 · Distrito",
            "pension65_centro" to "Pensión 65 · Centro poblado",
            "pension65_caserio" to "Pensión 65 · Caserío o anexo",
            "pension65_tipo" to "Pensión 65 · Tipo de vía",
            "pension65_via" to "Pensión 65 · Nombre de vía",
            "pension65_puerta" to "Pensión 65 · Número de puerta",
            "pension65_interior" to "Pensión 65 · Interior",
            "pension65_urbanizacion" to "Pensión 65 · Urbanización",
            "pension65_manzana" to "Pensión 65 · Manzana y lote",
            "pension65_referencia" to "Pensión 65 · Referencia",
            "nombre" to "Nombre completo",
            "dni" to "DNI",
            "celular" to "Celular",
            "correo" to "Correo",
            "distrito" to "Distrito donde vives",
            "domicilio" to "Dirección de tu casa",
            "edad" to "Edad",
            "predio_ubicacion" to "Ubicación del terreno",
            "predio_area" to "Área del terreno",
            "predio_direccion" to "Dirección del predio",
            "predio_distrito" to "Distrito del predio",
            "posesion_tiempo" to "Tiempo de posesión",
            "negocio_nombre" to "Nombre del negocio",
            "negocio_direccion" to "Dirección del local",
            "negocio_giro" to "Giro del negocio",
        )

        /** Cuenta de prueba del prototipo: DNI 12345678 con cualquier contraseña. */
        const val DEMO_DNI = "12345678"
        const val DEMO_NAME = "Juan Quispe"

        val DEFAULT_DOCS = listOf(
            StoredDoc("DNI.pdf", "Subido 12 nov. 2024", ":badge:"),
            StoredDoc("Croquis.jpg", "Subido 12 nov. 2024", ":map:"),
            StoredDoc("Constancia_posesion.pdf", "Subido 2 sep. 2025", ":historyedu:"),
        )
        val DEFAULT_FAMILY = listOf(
            FamilyMember("Rosa Quispe M.", "Madre", "4562xxxx", ":elderly:"),
            FamilyMember("Luis Quispe F.", "Hijo", "7781xxxx", ":face:"),
        )

        fun hash(text: String): String =
            MessageDigest.getInstance("SHA-256")
                .digest(text.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
    }
}
