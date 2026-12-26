package pe.kuskago.app.ui.screens

import android.Manifest
import android.content.Intent
import android.provider.Settings
import android.os.SystemClock
import android.view.MotionEvent
import android.graphics.drawable.GradientDrawable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.runtime.mutableLongStateOf
import pe.kuskago.app.data.maps.NearbyLocation
import pe.kuskago.app.data.maps.NearbyOffices
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.BoundingBox
import androidx.core.view.doOnLayout
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.CopyrightOverlay
import org.osmdroid.views.overlay.Marker
import pe.kuskago.app.data.KuskaStore
import pe.kuskago.app.ui.components.Chip
import pe.kuskago.app.ui.components.KCard
import pe.kuskago.app.ui.components.SecondaryButton
import pe.kuskago.app.ui.components.openUrl
import pe.kuskago.app.ui.theme.K
import pe.kuskago.app.ui.components.KIcon
import java.io.File
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.CancellationException
import pe.kuskago.app.data.identity.LocationAutofill
import pe.kuskago.app.data.maps.OfficePolicy
import pe.kuskago.app.ui.components.OptionChip

/** Oficinas cercanas para el trámite; el perfil no sustituye una ubicación GPS. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RouteMapSection(store: KuskaStore, initialType: String = "dni") {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val types = listOf("dni" to "DNI", "pension65" to "Pensión 65", "terreno" to "Terreno",
        "constancia" to "Constancia", "herencia" to "Herencia", "licencia" to "Licencia")
    var type by remember(initialType) { mutableStateOf(initialType) }
    val entities = when (type) {
        "dni" -> listOf("RENIEC")
        "terreno" -> listOf("COFOPRI", "Municipalidad", "SUNARP")
        "herencia" -> listOf("SUNARP", "Poder Judicial")
        else -> listOf("Municipalidad")
    }
    var entity by remember(type) { mutableStateOf(entities.first()) }
    var center by remember { mutableStateOf<GeoPoint?>(null) }
    var focus by remember { mutableStateOf<GeoPoint?>(null) }
    var offices by remember { mutableStateOf(emptyList<OfficePolicy.Candidate>()) }
    var busy by remember { mutableStateOf(false) }
    var radius by remember { mutableStateOf(15.0) }
    var message by remember { mutableStateOf("Usa tu ubicación y elige la entidad que deseas buscar. No usamos el distrito del perfil como si fuera tu posición actual.") }
    var showMyLocation by remember { mutableStateOf(false) }
    var locationTime by remember { mutableLongStateOf(0L) }
    var mapGesture by remember { mutableStateOf(false) }
    var locationDialog by remember { mutableStateOf(false) }
    var pendingSearch by remember { mutableStateOf(false) }
    var permissionDenied by remember { mutableStateOf(false) }
    var operation by remember { mutableStateOf("") }
    var request by remember { mutableStateOf(0) }
    var activeJob by remember { mutableStateOf<Job?>(null) }

    fun runAction(searchAfter: Boolean) {
        if (busy) return
        if (!NearbyLocation.enabled(context)) { pendingSearch = searchAfter; locationDialog = true; return }
        if (!LocationAutofill.hasPermission(context)) {
            message = "Permite el acceso a la ubicación para continuar."; return
        }
        busy = true
        operation = "Obteniendo ubicación…"
        message = if (searchAfter) "Comprobando ubicación para buscar $entity…" else "Buscando una posición reciente por GPS y red (hasta 10 segundos)…"
        val chosen = entity; val distance = radius; val token = ++request
        activeJob = scope.launch {
            try {
                var point = center
                if (!searchAfter || point == null || SystemClock.elapsedRealtime()-locationTime !in 0..120_000L) {
                    val loc = NearbyLocation.current(context)
                    if (loc == null) {
                        if (!NearbyLocation.enabled(context)) { pendingSearch=searchAfter; locationDialog=true }
                        message = "No se obtuvo una posición reciente. Comprueba la ubicación y el permiso de precisión; cerca de una ventana puede mejorar la señal. Puedes volver a intentarlo."
                        return@launch
                    }
                    point = GeoPoint(loc.latitude,loc.longitude)
                    center = point; focus = point; locationTime = loc.elapsedRealtimeNanos/1_000_000
                    showMyLocation = true; offices = emptyList()
                    message = "Ubicación actualizada (precisión aproximada: ${loc.accuracy.toInt()} m)."
                }
                if (searchAfter && point != null) {
                    operation = "Buscando $chosen…"
                    message = "Buscando oficinas de $chosen dentro de ${distance.toInt()} km…"
                    val found = withTimeout(23_000) { NearbyOffices.search(context,chosen,point.latitude,point.longitude,distance) }
                    if (token == request) {
                        offices = found
                        message = if (found.isEmpty()) "El mapa no tiene oficinas de $chosen registradas dentro de ${distance.toInt()} km. Prueba 30 km, la búsqueda externa o el directorio oficial."
                            else "${found.size} resultado(s) en el mapa. Confirma dirección, trámite, jurisdicción y horario con la entidad."
                    }
                }
            } catch (e: TimeoutCancellationException) {
                message="La búsqueda tardó demasiado y se detuvo. Puedes volver a intentarlo o usar una aplicación de mapas."
            } catch (e: CancellationException) { throw e }
            catch (e: NearbyOffices.SearchFailure) { message = e.message ?: "No se pudo completar la búsqueda." }
            catch (e: Exception) { message = "No se pudo conectar con el mapa. Comprueba Internet o usa la búsqueda externa." }
            finally { if (token == request) { busy=false; operation="" } }
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        permissionDenied = !result.values.any { it }
        if (!permissionDenied) runAction(pendingSearch)
        else message = "Se necesita permiso de ubicación. Puedes concederlo en los ajustes de la aplicación."
    }
    val settings = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (NearbyLocation.enabled(context)) {
            if (LocationAutofill.hasPermission(context)) runAction(pendingSearch)
            else permission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION))
        } else message = "La ubicación continúa apagada. Actívala para buscar oficinas cercanas."
    }
    fun requestAction(searchAfter: Boolean) {
        if (busy) return
        pendingSearch = searchAfter
        if (!NearbyLocation.enabled(context)) locationDialog=true
        else if (LocationAutofill.hasPermission(context)) runAction(searchAfter)
        else permission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION))
    }
    LaunchedEffect(Unit) { if (!NearbyLocation.enabled(context)) locationDialog=true }
    if (locationDialog) AlertDialog(
        onDismissRequest = { locationDialog=false },
        title = { Text("Activa la ubicación") },
        text = { Text("Para mostrar tu posición y buscar entidades cercanas, activa la ubicación del teléfono. Al regresar continuaremos con la acción que elegiste.") },
        confirmButton = { TextButton(onClick={
            locationDialog=false
            try { settings.launch(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }
            catch (e: Exception) { message="Abre Ajustes del teléfono y activa Ubicación para continuar." }
        }) { Text("Abrir ajustes") } },
        dismissButton = { TextButton(onClick={ locationDialog=false; message="Puedes recorrer el mapa sin activar la ubicación. Para buscar oficinas cercanas, actívala." }) { Text("Ahora no") } }
    )
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState(), enabled = !mapGesture).padding(horizontal = 20.dp)) {
        Text("Entidades para tu trámite", color = K.Ink, fontWeight = FontWeight.Bold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            types.forEach { (id, label) -> OptionChip(label, type == id) {
                if (!busy) { type = id; request++; offices = emptyList(); message = "Elige la entidad y pulsa Buscar entidad." }
            } }
        }
        Text("Entidad a consultar", color = K.Ink, modifier = Modifier.padding(top = 12.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            entities.forEach { name -> OptionChip(name, entity == name) {
                if (!busy) { entity = name; request++; offices = emptyList() }
            } }
        }
        Text("La entidad y la sede competente dependen de tu caso y jurisdicción. Pensión 65: consulta la unidad local municipal. Herencia: también puede requerir una notaría.", color = K.Muted, fontSize = 12.sp, modifier = Modifier.padding(vertical = 8.dp))
        SecondaryButton(if (busy) operation else "Actualizar mi ubicación", { requestAction(false) })
        if (permissionDenied) SecondaryButton("Abrir permisos de la aplicación", {
            try { settings.launch(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))) }
            catch (e: Exception) { message="Abre los ajustes de KuskaGo y permite la ubicación." }
        }, Modifier.padding(top=8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
            listOf(15.0, 30.0).forEach { km -> OptionChip("${km.toInt()} km", radius == km) {
                if (!busy) { radius = km; request++; offices = emptyList() }
            } }
        }
        SecondaryButton(if (busy) operation else "Buscar $entity en esta zona", { requestAction(true) })
        if (busy) SecondaryButton("Cancelar operación", {
            request++; activeJob?.cancel(); busy=false; operation=""; message="Operación cancelada. Puedes intentarlo de nuevo."
        }, Modifier.padding(top=8.dp))
        Text(message, color = K.Muted, modifier = Modifier.padding(vertical = 12.dp).semantics { liveRegion=LiveRegionMode.Polite })
        Box(Modifier.fillMaxWidth().height(270.dp).clip(RoundedCornerShape(16.dp))
            .border(1.5.dp, K.Border, RoundedCornerShape(16.dp))) {
            OsmMap(Modifier.fillMaxSize(), center, offices.map { it.name to GeoPoint(it.lat, it.lon) },
                focus, showMyLocation, { mapGesture = it })
        }
        Text("Dentro del mapa: arrastra en cualquier dirección y usa dos dedos para ampliar. Fuera del mapa: desplaza la pantalla.", color = K.Muted2, fontSize = 11.sp)
        Text("© colaboradores de OpenStreetMap · Distancias en línea recta, no de recorrido.", color = K.Muted2, fontSize = 11.sp)
        offices.forEach { office ->
            KCard(Modifier.fillMaxWidth().padding(top = 12.dp)) {
                Text(office.name, color = K.Ink, fontWeight = FontWeight.Bold)
                Text(office.address, color = K.Muted)
                center?.let { p -> Text(String.format(java.util.Locale.getDefault(), "%.1f km en línea recta", OfficePolicy.distanceKm(p.latitude, p.longitude, office.lat, office.lon)), color = K.Green) }
                SecondaryButton("Ver en el mapa", { focus = GeoPoint(office.lat, office.lon) }, Modifier.padding(top = 8.dp))
                SecondaryButton("Cómo llegar", { context.openUrl("https://www.google.com/maps/dir/?api=1&destination=${office.lat},${office.lon}") }, Modifier.padding(top = 8.dp))
            }
        }
        SecondaryButton("Buscar en una aplicación de mapas", {
            val point = center
            if (point == null || SystemClock.elapsedRealtime()-locationTime !in 0..120_000L)
                message="Actualiza tu ubicación antes de abrir una búsqueda cercana."
            else context.openUrl("https://www.google.com/maps/search/?api=1&query=" +
                Uri.encode("$entity cerca de ${point.latitude},${point.longitude}"))
        }, Modifier.padding(top=12.dp))
        SecondaryButton("Consultar directorio oficial", {
            context.openUrl(when (entity) {
                "RENIEC" -> "https://www.gob.pe/institucion/reniec/sedes"
                "SUNARP" -> "https://www.gob.pe/institucion/sunarp/sedes"
                "COFOPRI" -> "https://www.gob.pe/institucion/cofopri/sedes"
                "Poder Judicial" -> "https://www.gob.pe/pj"
                else -> "https://www.gob.pe/"
            })
        }, Modifier.padding(top = 12.dp, bottom = 24.dp))
    }
}

/** MapView de osmdroid dentro de Compose. */
@Composable
internal fun OsmMap(
    modifier: Modifier,
    center: GeoPoint?,
    markers: List<Pair<String, GeoPoint>>,
    focus: GeoPoint?,
    showMyLocation: Boolean,
    onMapGesture: (Boolean) -> Unit,
    selector: ((MapView?) -> Unit)? = null,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    val mapView = remember {
        Configuration.getInstance().apply {
            userAgentValue = context.packageName
            osmdroidBasePath = File(context.cacheDir, "osmdroid")
            osmdroidTileCache = File(osmdroidBasePath, "tiles")
        }
        object : MapView(context) {
            override fun dispatchTouchEvent(event: MotionEvent): Boolean {
                if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                    onMapGesture(true)
                    parent?.requestDisallowInterceptTouchEvent(true)
                }
                if (event.actionMasked == MotionEvent.ACTION_MOVE || event.actionMasked == MotionEvent.ACTION_POINTER_DOWN)
                    parent?.requestDisallowInterceptTouchEvent(true)
                return try { super.dispatchTouchEvent(event) }
                finally {
                    if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
                        onMapGesture(false)
                        parent?.requestDisallowInterceptTouchEvent(false)
                    }
                }
            }
        }.apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.SHOW_AND_FADEOUT)
            controller.setZoom(5.0)
            controller.setCenter(GeoPoint(-9.19, -75.015))
            overlays.add(CopyrightOverlay(context))
        }
    }


    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> {}
            }
        }
        selector?.invoke(mapView)
        lifecycle.addObserver(observer)
        mapView.onResume()
        onDispose {
            selector?.invoke(null)
            lifecycle.removeObserver(observer)
            onMapGesture(false)
            mapView.onPause()
            mapView.onDetach()
        }
    }

    LaunchedEffect(center) {
        center?.let { mapView.controller.setZoom(14.0); mapView.controller.setCenter(it) }
    }
    LaunchedEffect(focus) {
        focus?.let {
            mapView.controller.setZoom(17.0)
            mapView.controller.animateTo(it)
        }
    }

    // Ajustar la vista a todas las sedes: el zoom del GPS no debe dejarlas fuera de pantalla.
    LaunchedEffect(markers) {
        if (selector == null && markers.isNotEmpty()) {
            val points = markers.map { it.second } + listOfNotNull(center)
            mapView.doOnLayout {
                mapView.controller.stopAnimation(false)
                if (points.distinctBy { "${it.latitude},${it.longitude}" }.size > 1)
                    mapView.zoomToBoundingBox(BoundingBox.fromGeoPoints(points), false,
                        (24 * context.resources.displayMetrics.density).toInt())
                else { mapView.controller.setZoom(16.0); mapView.controller.setCenter(points.first()) }
            }
        }
    }
    AndroidView(
        factory = { mapView },
        modifier = modifier,
        update = { mv ->
            mv.overlays.removeAll { it is Marker }
            if (showMyLocation && center != null) {
                mv.overlays.add(Marker(mv).apply {
                    position = center
                    title = "Tu ubicación de referencia"
                    icon = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(android.graphics.Color.rgb(20,100,210))
                        setStroke(3,android.graphics.Color.WHITE)
                        setSize((20*context.resources.displayMetrics.density).toInt(),(20*context.resources.displayMetrics.density).toInt())
                    }
                    setAnchor(Marker.ANCHOR_CENTER,Marker.ANCHOR_CENTER)
                })
            }
            markers.forEach { (title, point) ->
                mv.overlays.add(
                    Marker(mv).apply {
                        position = point
                        this.title = title
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                    }
                )
            }
            mv.invalidate()
        },
    )
}
