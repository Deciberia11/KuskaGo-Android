package pe.kuskago.app.ui.screens

import android.Manifest
import android.graphics.Canvas
import android.graphics.Paint
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import pe.kuskago.app.data.maps.NearbyLocation
import pe.kuskago.app.ui.components.*
import pe.kuskago.app.ui.theme.K
import kotlin.math.*

private val nombres = listOf("Predio", "Referencia A", "Referencia B")
private fun PuntoPredio.geo() = GeoPoint(lat, lon)

@Composable
internal fun SelectorPredio(raw: String, gesto: (Boolean) -> Unit, cambiar: (String) -> Unit) {
    val puntos = puntosPlano(raw)
    val contexto = LocalContext.current
    val scope = rememberCoroutineScope()
    var mapa by remember { mutableStateOf<MapView?>(null) }
    var aviso by remember { mutableStateOf("") }
    var buscando by remember { mutableStateOf(false) }
    val inicial = remember { puntos.firstOrNull()?.geo() }
    fun localizar() {
        scope.launch {
            buscando = true
            try {
                val loc = NearbyLocation.current(contexto)
                if (loc == null) aviso = "Sin ubicación reciente. Puedes mover el mapa manualmente."
                else {
                    mapa?.controller?.setZoom(17.0)
                    mapa?.controller?.setCenter(GeoPoint(loc.latitude, loc.longitude))
                    aviso = "GPS aproximado (±${loc.accuracy.toInt()} m). Verifica la posición antes de marcar."
                }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { aviso = "Usa el mapa manualmente." }
            finally { buscando = false }
        }
    }
    val permiso = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { localizar() }
    Text("Mueve el mapa y coloca la cruz sobre cada lugar. El GPS solo centra la vista. Confirma con la municipalidad si acepta un croquis referencial.", color = K.Ink, fontSize = 13.sp)
    if (puntos.size < 3) {
        GhostButton(if (buscando) "Buscando ubicación…" else "Centrar en mi ubicación", {
            if (!buscando) permiso.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        })
    }
    Box(Modifier.fillMaxWidth().height(260.dp).clipToBounds()) {
        OsmMap(Modifier.fillMaxSize(), inicial, puntos.mapIndexed { i, p -> nombres[i] to p.geo() },
            null, false, gesto, selector = { mapa = it })
        if (puntos.size < 3) {
            val tinta = K.Ink
            androidx.compose.foundation.Canvas(Modifier.size(24.dp).align(Alignment.Center)) {
                val dx = androidx.compose.ui.geometry.Offset(size.width / 2, 0f)
                val dy = androidx.compose.ui.geometry.Offset(0f, size.height / 2)
                drawLine(tinta, center - dx, center + dx, 2.dp.toPx())
                drawLine(tinta, center - dy, center + dy, 2.dp.toPx())
            }
        }
    }
    if (puntos.size < 3) {
        SecondaryButton("Marcar · " + nombres[puntos.size], {
            val vista = mapa ?: return@SecondaryButton
            val centro = vista.mapCenter
            val nuevos = (puntos + PuntoPredio(centro.latitude, centro.longitude)).joinToString(";")
            aviso = when {
                vista.zoomLevelDouble < 15 -> "Acerca el mapa para señalar el lugar con mayor precisión."
                puntosPlano(nuevos).isEmpty() -> "Revisa que el punto esté en Perú."
                puntos.size == 2 && validarPuntos(nuevos) != null -> validarPuntos(nuevos).orEmpty()
                else -> {
                    cambiar(nuevos)
                    ""
                }
            }
        })
    }
    if (aviso.isNotBlank()) Text(aviso, color = K.Muted, fontSize = 13.sp)
    puntos.forEachIndexed { i, p -> Text(nombres[i] + " · " + p.coordenadas(), color = K.Ink, fontSize = 13.sp) }
    if (puntos.isNotEmpty()) GhostButton("Deshacer última marca", {
        aviso = ""
        cambiar(puntos.dropLast(1).joinToString(";"))
    })
}

@Composable
internal fun VistaCroquis(puntos: List<PuntoPredio>) {
    androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().aspectRatio(495f / 275f)) {
        val c = drawContext.canvas.nativeCanvas
        c.save()
        c.scale(size.width / 495f, size.height / 275f)
        dibujarCroquis(c, puntos, Paint(Paint.ANTI_ALIAS_FLAG))
        c.restore()
    }
}

internal fun dibujarCroquis(c: Canvas, puntos: List<PuntoPredio>, base: Paint) {
    val p = Paint(base).apply { style = Paint.Style.STROKE; strokeWidth = 1f }
    c.drawRect(1f, 1f, 494f, 274f, p)
    c.drawLine(460f, 30f, 460f, 65f, p)
    c.drawLine(453f, 42f, 460f, 30f, p)
    c.drawLine(467f, 42f, 460f, 30f, p)
    p.style = Paint.Style.FILL
    p.textAlign = Paint.Align.CENTER
    p.textSize = 14f
    c.drawText("N", 460f, 23f, p)
    val xy = puntos.map { it.desde(puntos.first()) }
    val escala = min(365 / (xy.maxOf { it.first } - xy.minOf { it.first }),
        202 / (xy.maxOf { it.second } - xy.minOf { it.second }))
    val x0 = (xy.maxOf { it.first } + xy.minOf { it.first }) / 2
    val y0 = (xy.maxOf { it.second } + xy.minOf { it.second }) / 2
    xy.forEachIndexed { i, (dx, dy) ->
        val x = 222f + ((dx - x0) * escala).toFloat()
        val y = 137f + ((dy - y0) * escala).toFloat()
        c.drawCircle(x, y, if (i == 0) 6f else 3f, p)
        c.drawText(listOf("Predio", "A", "B")[i], x, y - 10f, p)
    }
    p.textSize = 10f
    c.drawText("Ubicación referencial · WGS 84 · © OpenStreetMap contributors · openstreetmap.org/copyright", 247f, 264f, p)
}
