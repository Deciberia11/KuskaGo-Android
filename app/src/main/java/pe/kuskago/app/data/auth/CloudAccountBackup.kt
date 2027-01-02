package pe.kuskago.app.data.auth

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import pe.kuskago.app.data.KuskaStore
import pe.kuskago.app.data.db.*
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Explicit snapshots only: no password, session token or other account is included. */
class CloudAccountBackup(context: Context, private val store: KuskaStore) {
    private val app = context.applicationContext
    private val db = KuskaDatabase.get(app)
    private val settings = app.getSharedPreferences("kuskago_settings", Context.MODE_PRIVATE)
    private val state = app.getSharedPreferences("kuskago_backup", Context.MODE_PRIVATE)
    private val http = OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
        .connectTimeout(10, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS).callTimeout(90, TimeUnit.SECONDS).build()

    private fun fail(message: String): Nothing = throw RecoveryException(message)
    private fun hash(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes)
        .joinToString("") { "%02x".format(it.toInt() and 255) }
    private fun key(identity: RecoveryIdentity) = hash((identity.project + ":" + identity.uid).toByteArray())
    private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
    private fun array(values: Iterable<*>): JSONArray = JSONArray().also { out -> values.forEach { out.put(it) } }
    private fun steps(dni: String, id: Long, prefix: String) = array(settings.getString("${prefix}_${dni}_$id", "")
        .orEmpty().split(',').mapNotNull(String::toIntOrNull).filter { it in 1..5 }.distinct())

    private fun bounded(input: InputStream, max: Int): ByteArray = input.use {
        val output = java.io.ByteArrayOutputStream(); val buffer = ByteArray(8192)
        while (true) {
            val count = it.read(buffer); if (count < 0) break
            if (output.size() + count > max) fail("La copia supera el límite permitido. No se guardó una copia parcial.")
            output.write(buffer, 0, count)
        }
        output.toByteArray()
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private suspend fun call(request: Request, max: Int, missingAllowed: Boolean = false): ByteArray? {
        val response = suspendCancellableCoroutine<Response> { continuation ->
            val pending = http.newCall(request)
            continuation.invokeOnCancellation { pending.cancel() }
            pending.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) { if (continuation.isActive) continuation.resumeWithException(e) }
                override fun onResponse(call: Call, response: Response) {
                    continuation.resume(response, onCancellation = { response.close() })
                }
            })
        }
        return response.use {
            if (it.code == 404 && missingAllowed) return@use null
            if (!it.isSuccessful) fail(when (it.code) {
                409, 412 -> "Hay otra copia o cambió en otro dispositivo. Restaura y revisa esa copia antes de respaldar nuevamente."
                413 -> "Los archivos superan el límite de la copia (25 MB en total)."
                401, 403 -> "La sesión venció. Vuelve a comprobar tu correo y contraseña."
                429 -> "Demasiadas solicitudes. Espera unos minutos antes de reintentar."
                else -> "No se completó la copia. Tus datos locales se conservan; revisa la conexión e inténtalo después."
            })
            bounded(it.body.byteStream(), max)
        }
    }
    private fun request(origin: String, token: String, path: String) = Request.Builder().url(origin + path)
        .header("Authorization", "Bearer $token").header("Accept", "application/json")

    suspend fun upload(email: String, password: String): String = store.emailRecovery.authenticated(email, password) { identity, origin, token ->
        val dni = store.currentUser()?.dni ?: fail("Inicia sesión en la cuenta que quieres respaldar.")
        val binding = store.recoveryBinding(dni) ?: fail("Primero activa y verifica el correo de esta cuenta.")
        RecoveryPolicy.requireSameAccount(binding, identity)
        applyPendingPreferences(app)
        val attachments = linkedMapOf<String, ByteArray>()
        fun file(bytes: ByteArray): String {
            val id = hash(bytes); attachments[id] = bytes
            if (attachments.size > 40 || attachments.values.sumOf { it.size.toLong() } > 25L * 1024 * 1024)
                fail("Máximo 40 archivos y 25 MB por copia. No se omitirá ningún documento.")
            return id
        }
        val manifest = JSONObject()
        db.runInTransaction {
            val user = db.usuarioDao().buscar(dni) ?: fail("La cuenta ya no está disponible.")
            val p = store.getPrefs(dni) ?: pe.kuskago.app.data.AccessPrefs()
            manifest.put("schemaVersion", 1).put("profile", JSONObject().put("dni", dni).put("name", user.nombre)
                .put("phone", user.celular).put("email", user.correo).put("place", user.distrito))
                .put("prefs", JSONObject().put("big", p.big).put("listen", p.listen).put("guided", p.guided)
                    .put("contrast", p.contrast).put("simple", p.simple).put("translate", p.translate)
                    .put("textSize", p.textSize).put("contrastLevel", p.contrastLevel))
                .put("family", array(db.familiarDao().listar(dni).map { JSONObject().put("name", it.nombre)
                    .put("relation", it.parentesco).put("dni", it.dniFamiliar).put("icon", it.icono) }))
                .put("answers", array(db.datoUsuarioDao().listar(dni).filter { it.clave != JOURNAL }.map {
                    JSONObject().put("key", it.clave).put("value", it.valor).put("updated", it.actualizado) }))
                .put("routes", array(db.pasoRutaDao().completados(dni)))
                .put("tramites", array(db.tramiteDao().listar(dni).map { t ->
                    val prefix = "alert_read_${dni}_t${t.id}:"
                    JSONObject().put("localId", t.id).put("type", t.tipo).put("title", t.titulo)
                        .put("entity", t.entidad).put("status", t.estado).put("progress", t.progreso)
                        .put("documentName", t.documentoNombre).put("created", t.creado).put("updated", t.actualizado)
                        .put("routeSteps", steps(dni, t.id, "route_steps")).put("visitChecks", steps(dni, t.id, "visit_checks"))
                        .put("readAlerts", array(settings.all.filter { it.key.startsWith(prefix) && it.value == true }
                            .keys.map { it.removePrefix(prefix) }))
                }))
                .put("documents", array(db.documentoDao().listar(dni).map { doc ->
                    JSONObject().put("name", doc.nombre).put("meta", doc.meta).put("icon", doc.icono).put("content", doc.contenido).also {
                        if (doc.uri.isNotBlank()) {
                            it.put("mime", app.contentResolver.getType(Uri.parse(doc.uri)).orEmpty().take(100))
                            val input = app.contentResolver.openInputStream(Uri.parse(doc.uri))
                                ?: fail("No se puede abrir un documento. Vuelve a seleccionarlo antes de respaldar.")
                            it.put("fileId", file(bounded(input, 20 * 1024 * 1024)))
                        }
                    }
                }))
            settings.getString("profile_photo_$dni", null)?.takeIf { it.isNotBlank() }?.let { path ->
                val photo = File(path).canonicalFile
                if (photo.parentFile != app.filesDir.canonicalFile || !photo.name.startsWith("profile_")) fail("La foto de perfil no está disponible.")
                manifest.put("profilePhoto", JSONObject().put("fileId", file(bounded(photo.inputStream(), 20 * 1024 * 1024))))
            }
        }
        validate(manifest)
        val text = manifest.toString()
        val body = MultipartBody.Builder().setType(MultipartBody.FORM).addFormDataPart("manifest", text)
        attachments.forEach { (id, data) -> body.addFormDataPart(id, "$id.bin", data.toRequestBody("application/octet-stream".toMediaType())) }
        // A fresh installation starts at revision zero and cannot overwrite an existing cloud copy.
        val revision = state.getLong("revision_${key(identity)}", 0)
        if (store.currentUser()?.dni != dni) fail("La cuenta cambió; vuelve a iniciar la operación.")
        val result = JSONObject(String(call(request(origin, token, "/backup").header("If-Match", "\"$revision\"")
            .put(body.build()).build(), 8192)!!, Charsets.UTF_8))
        state.edit().putLong("revision_${key(identity)}", result.getLong("revision"))
            .putString("date_${key(identity)}", result.getString("createdUtc")).commit()
        "Copia completa guardada: perfil, familiares, trámites, preferencias y documentos. Los cambios posteriores necesitan una nueva copia."
    }

    suspend fun restore(email: String, password: String): String = store.emailRecovery.authenticated(email, password) { identity, origin, token ->
        applyPendingPreferences(app)
        val envelope = JSONObject(String(call(request(origin, token, "/backup").build(), 2 * 1024 * 1024 + 8192, true)
            ?: fail("Este correo todavía no tiene una copia guardada."), Charsets.UTF_8))
        val manifest = envelope.getJSONObject("manifest"); validate(manifest)
        val revision = envelope.getLong("revision")
        if (revision < 1) fail("La revisión de la copia no es válida.")
        val dni = manifest.getJSONObject("profile").getString("dni")
        fun requireOwner() {
            val active = store.currentUser()
            if (active != null && active.dni != dni) fail("Cierra la sesión actual antes de restaurar otra cuenta.")
            val owner = db.usuarioDao().buscar(dni)
            if (owner != null && (owner.authUid != identity.uid || owner.authProject != identity.project))
                fail("Este teléfono tiene otra cuenta con ese DNI. No se reemplazarán sus datos.")
            val linked = db.usuarioDao().buscarIdentidad(identity.uid, identity.project)
            if (linked != null && linked.dni != dni) fail("El correo está vinculado a otro DNI en este teléfono.")
        }
        requireOwner()
        val ids = manifest.getJSONArray("documents").objects().mapNotNull { it.optString("fileId").takeIf(String::isNotBlank) }.toMutableSet()
        manifest.optJSONObject("profilePhoto")?.getString("fileId")?.let(ids::add)
        val created = mutableListOf<File>(); val local = mutableMapOf<String, File>(); var committed = false
        try {
            val directory = File(app.filesDir, "restored_documents").also { check(it.mkdirs() || it.isDirectory) }
            var total = 0L
            for (id in ids) {
                val bytes = call(request(origin, token, "/backup/files/$revision/$id").build(), 20 * 1024 * 1024)!!
                total += bytes.size
                if (total > 25L * 1024 * 1024 || hash(bytes) != id) fail("La copia de archivos está incompleta o dañada. No se reemplazaron tus datos.")
                val mime = manifest.getJSONArray("documents").objects().firstOrNull { it.optString("fileId") == id }?.optString("mime")
                val extension = when (mime) { "application/pdf" -> ".pdf"; "image/jpeg" -> ".jpg"; "image/png" -> ".png"; "text/plain" -> ".txt"; else -> ".bin" }
                val target = File(directory, UUID.randomUUID().toString() + extension)
                created.add(target); target.outputStream().use { it.write(bytes) }; local[id] = target
            }
            val current = JSONObject(String(call(request(origin, token, "/backup").build(), 2 * 1024 * 1024 + 8192)!!, Charsets.UTF_8))
            if (current.getLong("revision") != revision || current.getString("manifestHash") != envelope.getString("manifestHash"))
                fail("La copia cambió durante la descarga. Inténtalo nuevamente.")
            val profile = manifest.getJSONObject("profile"); val prefs = manifest.getJSONObject("prefs")
            val journal = JSONObject().put("contrast_level_$dni", prefs.getInt("contrastLevel"))
                .put("preferences_setup_done_$dni", true)
            manifest.optJSONObject("profilePhoto")?.let { photo ->
                val target = File(app.filesDir, "profile_" + UUID.randomUUID() + ".bin")
                created.add(target); local.getValue(photo.getString("fileId")).copyTo(target)
                journal.put("profile_photo_$dni", target.absolutePath)
            }
            db.runInTransaction {
                requireOwner()
                db.usuarioDao().guardar(UsuarioEntity(dni, profile.getString("name"), profile.getString("phone"), "",
                    identity.email, profile.getString("place"), identity.uid, identity.project, identity.email))
                if (db.sesionDao().actual()?.dni == dni) db.sesionDao().abrir(SesionEntity(dni = dni, nombre = profile.getString("name")))
                db.preferenciasDao().guardar(PreferenciasEntity(dni, prefs.getBoolean("big"), prefs.getBoolean("listen"),
                    prefs.getBoolean("guided"), prefs.getBoolean("contrast"), prefs.getBoolean("simple"),
                    prefs.getBoolean("translate"), prefs.getInt("textSize")))
                db.familiarDao().reemplazarLista(dni, manifest.getJSONArray("family").objects().mapIndexed { index, f ->
                    FamiliarEntity(dniTitular = dni, nombre = f.getString("name"), parentesco = f.getString("relation"),
                        dniFamiliar = f.getString("dni"), icono = f.getString("icon"), orden = index) })
                db.documentoDao().reemplazarLista(dni, manifest.getJSONArray("documents").objects().mapIndexed { index, d ->
                    val uri = d.optString("fileId").takeIf(String::isNotBlank)?.let {
                        FileProvider.getUriForFile(app, app.packageName + ".fileprovider", local.getValue(it)).toString()
                    }.orEmpty()
                    DocumentoEntity(dni = dni, nombre = d.getString("name"), meta = d.getString("meta"), icono = d.getString("icon"),
                        contenido = d.getString("content"), uri = uri, orden = index) })
                db.datoUsuarioDao().borrarDeUsuario(dni)
                db.datoUsuarioDao().guardarTodos(manifest.getJSONArray("answers").objects().map {
                    DatoUsuarioEntity(dni, it.getString("key"), it.getString("value"), it.getLong("updated")) })
                db.pasoRutaDao().reemplazar(dni, integers(manifest.getJSONArray("routes")).map { PasoRutaEntity(dni, it) })
                db.tramiteDao().borrarDeUsuario(dni)
                manifest.getJSONArray("tramites").objects().forEach { t ->
                    val id = db.tramiteDao().insertar(TramiteEntity(dni = dni, tipo = t.getString("type"), titulo = t.getString("title"),
                        entidad = t.getString("entity"), estado = t.getString("status"), progreso = t.getInt("progress"),
                        documentoNombre = t.getString("documentName"), creado = t.getLong("created"), actualizado = t.getLong("updated")))
                    journal.put("route_steps_${dni}_$id", integers(t.getJSONArray("routeSteps")).joinToString(","))
                        .put("visit_checks_${dni}_$id", integers(t.getJSONArray("visitChecks")).joinToString(","))
                    val read = t.getJSONArray("readAlerts")
                    for (i in 0 until read.length()) journal.put("alert_read_${dni}_t$id:" + read.getString(i), true)
                }
                // Redo journal makes Room + SharedPreferences restoration restartable after process death.
                db.datoUsuarioDao().guardarTodos(listOf(DatoUsuarioEntity(dni, JOURNAL, journal.toString())))
            }
            committed = true
            applyPendingPreferences(app)
            state.edit().putLong("revision_${key(identity)}", revision).putString("date_${key(identity)}", envelope.getString("createdUtc")).commit()
            store.refreshAlerts()
            "Copia restaurada. Inicia sesión con el DNI $dni y tu contraseña de KuskaGo."
        } finally { if (!committed) created.forEach { it.delete() } }
    }

    private fun integers(a: JSONArray): List<Int> = (0 until a.length()).map { a.getInt(it).also { n -> require(n in 1..5) } }.distinct()
    private fun validate(root: JSONObject) {
        require(root.toString().toByteArray().size <= 2 * 1024 * 1024 && root.getInt("schemaVersion") == 1)
        fun text(o: JSONObject, key: String, max: Int = 4000) { require(o.get(key) is String && o.getString(key).length <= max) }
        val p = root.getJSONObject("profile"); require(p.getString("dni").matches(Regex("[0-9]{8}")))
        listOf("name", "phone", "email", "place").forEach { text(p, it) }
        val prefs = root.getJSONObject("prefs")
        listOf("big", "listen", "guided", "contrast", "simple", "translate").forEach { require(prefs.get(it) is Boolean) }
        require(prefs.getInt("textSize") in 1..5 && prefs.getInt("contrastLevel") in 1..2)
        fun rows(name: String, max: Int): List<JSONObject> = root.getJSONArray(name).also { require(it.length() <= max) }.objects()
        rows("family", 200).forEach { f -> listOf("name", "relation", "dni", "icon").forEach { text(f, it) } }
        val ids = mutableSetOf<String>()
        fun reference(o: JSONObject) { if (o.has("fileId")) ids.add(o.getString("fileId").also { require(it.matches(Regex("[0-9a-f]{64}"))) }) }
        rows("documents", 200).forEach { d -> listOf("name", "meta", "icon").forEach { text(d, it) }; text(d, "content", 1_000_000); reference(d) }
        root.optJSONObject("profilePhoto")?.let(::reference); require(ids.size <= 40)
        val answers = rows("answers", 1000)
        answers.forEach { text(it, "key", 200); text(it, "value", 20000); require(it.getString("key") != JOURNAL && it.getLong("updated") >= 0) }
        require(answers.map { it.getString("key") }.distinct().size == answers.size)
        integers(root.getJSONArray("routes")); require(root.getJSONArray("routes").length() <= 5)
        rows("tramites", 1000).forEach { t ->
            listOf("type", "title", "entity", "status", "documentName").forEach { text(t, it) }
            require(t.getString("status") in setOf("EN_CURSO", "GENERADO", "PRESENTADO", "FINALIZADO"))
            require(t.getInt("progress") in 0..100 && t.getLong("created") >= 0 && t.getLong("updated") >= 0)
            integers(t.getJSONArray("routeSteps")); integers(t.getJSONArray("visitChecks"))
            val read = t.getJSONArray("readAlerts"); require(read.length() <= 100)
            for (i in 0 until read.length()) require(read.getString(i).matches(Regex("(GENERADO|PRESENTADO):[0-9]+:(true|false)")))
        }
    }

    companion object {
        private const val JOURNAL = "__kuskago_restore_preferences_v1"
        /** Only journals committed in Room by this app are interpreted, never arbitrary server preference keys. */
        fun applyPendingPreferences(context: Context) {
            val db = KuskaDatabase.get(context)
            val pending = db.datoUsuarioDao().restauracionesPendientes()
            for (row in pending) {
                val values = JSONObject(row.valor)
                val settings = context.getSharedPreferences("kuskago_settings", Context.MODE_PRIVATE)
                val editor = settings.edit()
                settings.all.keys.filter { it.startsWith("route_steps_${row.dni}_") || it.startsWith("visit_checks_${row.dni}_") ||
                    it.startsWith("alert_read_${row.dni}_") || it == "profile_photo_${row.dni}" }.forEach(editor::remove)
                values.keys().forEach { name -> when (val value = values.get(name)) {
                    is Boolean -> editor.putBoolean(name, value)
                    is Int -> editor.putInt(name, value)
                    is String -> editor.putString(name, value)
                    else -> error("Formato interno de restauración no válido")
                } }
                check(editor.commit()) { "No se guardaron las preferencias. Se reintentará al abrir KuskaGo." }
                db.datoUsuarioDao().borrar(row.dni, JOURNAL)
            }
        }
    }
}
