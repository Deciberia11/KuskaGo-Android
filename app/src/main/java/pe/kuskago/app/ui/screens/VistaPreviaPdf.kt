package pe.kuskago.app.ui.screens

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import pe.kuskago.app.ui.components.GhostButton
import pe.kuskago.app.ui.components.KCard
import pe.kuskago.app.ui.theme.K
import java.io.File

// PdfRenderer necesita un descriptor con acceso aleatorio. El archivo se desvincula
// al abrirlo y se cierra antes de mostrar la imagen, incluso al cancelar la vista.
private fun paginaPdf(dir: File, datos: ByteArray, numero: Int): Pair<Bitmap, Int> {
    val archivo = File.createTempFile("vista-", ".pdf", dir)
    try {
        archivo.writeBytes(datos)
        val descriptor = ParcelFileDescriptor.open(archivo, ParcelFileDescriptor.MODE_READ_ONLY)
        archivo.delete()
        val lector = try {
            PdfRenderer(descriptor)
        } catch (e: Exception) {
            descriptor.close()
            throw e
        }
        return lector.use {
            val total = it.pageCount
            it.openPage(numero).use { hoja ->
                val escala = minOf(1440f / hoja.width, 2048f / hoja.height)
                val imagen = Bitmap.createBitmap((hoja.width * escala).toInt(),
                    (hoja.height * escala).toInt(), Bitmap.Config.ARGB_8888)
                imagen.eraseColor(Color.WHITE)
                hoja.render(imagen, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                imagen to total
            }
        }
    } finally {
        archivo.delete()
    }
}

@Composable
internal fun VistaPreviaPdf(generar: () -> ByteArray, etiqueta: String = "Vista previa del PDF") {
    val contexto = LocalContext.current
    var abierta by remember { mutableStateOf(false) }
    GhostButton(etiqueta, { abierta = true })
    if (!abierta) return
    var datos by remember { mutableStateOf<ByteArray?>(null) }
    var pagina by remember { mutableIntStateOf(0) }
    var total by remember { mutableIntStateOf(0) }
    var ampliada by remember { mutableStateOf(false) }
    var imagen by remember(pagina) { mutableStateOf<Bitmap?>(null) }
    var fallo by remember(pagina) { mutableStateOf(false) }
    LaunchedEffect(pagina) {
        try {
            val pdf = datos ?: withContext(Dispatchers.IO) { generar() }.also { datos = it }
            val resultado = withContext(Dispatchers.IO) { paginaPdf(contexto.cacheDir, pdf, pagina) }
            total = resultado.second
            imagen = resultado.first
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            fallo = true
        }
    }
    Dialog(onDismissRequest = { abierta = false }, properties = DialogProperties(
        usePlatformDefaultWidth = false, securePolicy = SecureFlagPolicy.SecureOn)) {
        KCard(Modifier.fillMaxWidth().padding(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(if (total > 0) "Página ${pagina + 1} de $total" else "Vista previa",
                    modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold, color = K.Ink)
                TextButton(onClick = { abierta = false }) { Text("Cerrar", color = K.SkyText) }
            }
            if (fallo) Text("No se pudo mostrar esta página. Revisa los datos e inténtalo otra vez.", color = K.ErrorTitle)
            else if (imagen == null) Text("Preparando la página…", color = K.Ink)
            else key(pagina, ampliada) {
                val bitmap = checkNotNull(imagen)
                BoxWithConstraints(Modifier.fillMaxWidth().weight(1f, fill = false)) {
                    val ancho = maxWidth * (if (ampliada) 2f else 1f)
                    Box(Modifier.verticalScroll(rememberScrollState()).horizontalScroll(rememberScrollState())) {
                        Image(bitmap.asImageBitmap(), "Página ${pagina + 1} del PDF",
                            Modifier.width(ancho).aspectRatio(bitmap.width.toFloat() / bitmap.height))
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                if (pagina > 0) TextButton(onClick = { pagina-- }) { Text("Anterior", color = K.SkyText) }
                if (imagen != null) TextButton(onClick = { ampliada = !ampliada }) {
                    Text(if (ampliada) "Ajustar" else "Ampliar", color = K.SkyText)
                }
                if (pagina + 1 < total) TextButton(onClick = { pagina++ }) { Text("Siguiente", color = K.SkyText) }
            }
        }
    }
}
