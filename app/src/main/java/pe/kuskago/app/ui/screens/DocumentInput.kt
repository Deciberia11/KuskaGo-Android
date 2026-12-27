package pe.kuskago.app.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import pe.kuskago.app.data.translator.DocumentProblem
import pe.kuskago.app.data.translator.DocumentReader
import pe.kuskago.app.ui.components.SecondaryButton
import pe.kuskago.app.ui.theme.K
import java.io.File

@Composable
internal fun DocumentInput(current: String, onImport: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var capture by rememberSaveable { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf("") }
    var parts by remember { mutableStateOf(emptyList<String>()) }
    var index by remember { mutableIntStateOf(0) }
    var preview by remember { mutableStateOf(false) }

    fun read(uri: Uri, photo: File? = null) {
        busy = true
        notice = ""
        scope.launch {
            try {
                val text = DocumentReader.read(context, uri) { notice = it }
                parts = splitDocument(text)
                index = 0
                preview = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: DocumentProblem) {
                notice = e.message.orEmpty()
            } catch (_: Exception) {
                notice = "No se pudo leer el documento. Prueba otro archivo o una foto con buena luz."
            } finally {
                photo?.delete()
                busy = false
            }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) read(uri)
    }
    fun photoUri(file: File) = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val file = capture?.let { File(it) }
        capture = null
        if (file != null) {
            if (ok) read(photoUri(file), file) else file.delete()
        }
    }
    if (busy) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
        Text(notice.ifEmpty { "Leyendo el documento en tu celular…" })
    } else {
        SecondaryButton(":attachfile: Abrir documento o imagen", {
            try { picker.launch(arrayOf("*/*")) }
            catch (_: Exception) { notice = "No se pudo abrir el selector de archivos." }
        }, Modifier.padding(bottom = 8.dp))
        SecondaryButton(":photocamera: Escanear documento", {
            try {
                val dir = File(context.cacheDir, "scans").apply { mkdirs() }
                val file = File.createTempFile("pagina-", ".jpg", dir)
                capture = file.path
                camera.launch(photoUri(file))
            } catch (_: Exception) {
                capture?.let { File(it).delete() }
                capture = null
                notice = "No se pudo abrir la cámara. Puedes importar una foto."
            }
        })
        Text("PDF, Word (.docx), ODT, TXT e imágenes. Hasta 25 MB y 30 páginas por PDF.",
            fontSize = 13.sp, color = K.Muted, modifier = Modifier.padding(vertical = 6.dp))
        if (notice.isNotBlank()) Text(notice, color = K.Ink)
        if (parts.size > 1) TextButton(onClick = { preview = true }) { Text("Elegir otra parte del documento") }
    }
    if (preview && parts.isNotEmpty()) {
        val selected = parts[index]
        fun close() {
            preview = false
            if (parts.size == 1) parts = emptyList()
        }
        AlertDialog(
            onDismissRequest = { close() },
            title = { Text("Revisa el texto") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    if (notice.isNotBlank()) Text(notice)
                    Text("Comprueba nombres, fechas y montos. Puedes corregirlos antes de explicar.")
                    if (parts.size > 1) {
                        Text("Parte " + (index + 1) + " de " + parts.size + ". Solo se usará la parte elegida.")
                        Row {
                            TextButton({ index-- }, enabled = index > 0) { Text("Anterior") }
                            TextButton({ index++ }, enabled = index < parts.lastIndex) { Text("Siguiente") }
                        }
                    }
                    Text(selected, modifier = Modifier.padding(vertical = 10.dp))
                }
            },
            confirmButton = {
                TextButton({ onImport(selected); close() }) {
                    Text(if (current.isBlank()) "Usar texto" else "Reemplazar texto")
                }
            },
            dismissButton = {
                Column {
                    if (current.isNotBlank()) {
                        val joined = current.trimEnd() + "\n\n" + selected
                        TextButton({ onImport(joined); close() }, enabled = joined.length <= 6000) {
                            Text(if (joined.length <= 6000) "Añadir al final" else "No cabe en 6000 caracteres")
                        }
                    }
                    TextButton({ close() }) { Text("Cancelar") }
                }
            }
        )
    }
}

internal fun splitDocument(text: String): List<String> {
    val parts = mutableListOf<String>()
    var start = 0
    while (text.length - start > 6000) {
        val end = start + 6000
        val space = text.lastIndexOfAny(charArrayOf(' ', '\n'), end - 1)
        val cut = when {
            space >= start + 4500 -> space + 1
            text[end - 1].isHighSurrogate() -> end - 1
            else -> end
        }
        parts.add(text.substring(start, cut))
        start = cut
    }
    parts.add(text.substring(start))
    return parts
}
