package pe.kuskago.app.data.maps

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/** Solo para el mapa: no modifica el autocompletado de documentos. */
object NearbyLocation {
    fun enabled(context: Context): Boolean = LocationManagerCompat.isLocationEnabled(
        context.getSystemService(Context.LOCATION_SERVICE) as LocationManager)

    fun ageMillis(location: Location): Long = (SystemClock.elapsedRealtimeNanos() - location.elapsedRealtimeNanos) / 1_000_000

    fun usable(location: Location): Boolean = location.hasAccuracy() &&
        LocationPolicy.usable(ageMillis(location), location.accuracy.toDouble(), location.latitude, location.longitude)

    @SuppressLint("MissingPermission")
    suspend fun current(context: Context): Location? {
        val fine = ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if ((!fine && !coarse) || !enabled(context)) return null
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val providers = manager.getProviders(true).filter {
            it == LocationManager.NETWORK_PROVIDER || (fine && it == LocationManager.GPS_PROVIDER) || it == "fused"
        }
        // Una posición reciente evita esperar otro ciclo GPS al pulsar repetidamente.
        providers.mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
            .filter { usable(it) && ageMillis(it) <= 60_000 }
            .minByOrNull { ageMillis(it) }?.let { return it }
        if (providers.isEmpty()) return null
        return withTimeoutOrNull(10_000) {
            suspendCancellableCoroutine { cont ->
                val signals = mutableListOf<CancellationSignal>()
                var remaining = providers.size
                cont.invokeOnCancellation { signals.forEach { it.cancel() } }
                providers.forEach { provider ->
                    if (!cont.isActive) return@forEach
                    val cancel = CancellationSignal(); signals += cancel
                    fun receive(location: Location?) {
                        if (!cont.isActive) return
                        remaining--
                        if (location != null && usable(location)) {
                            cont.resume(location)
                            signals.forEach { it.cancel() }
                        } else if (remaining == 0) cont.resume(null)
                    }
                    try {
                        LocationManagerCompat.getCurrentLocation(manager, provider, cancel,
                            ContextCompat.getMainExecutor(context)) { receive(it) }
                    } catch (e: SecurityException) { receive(null) }
                    catch (e: IllegalArgumentException) { receive(null) }
                }
            }
        }
    }
}
