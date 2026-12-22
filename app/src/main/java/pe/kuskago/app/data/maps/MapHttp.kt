package pe.kuskago.app.data.maps

import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Plazo TOTAL: incluye DNS, conexión, envío y lectura. Nunca bloquea el hilo de la pantalla. */
object MapHttp {
    class Failure(val status: Int, message: String) : IOException(message)
    private val workers = Executors.newFixedThreadPool(2) { task -> Thread(task,"KuskaMapHttp").apply { isDaemon=true } }
    private val deadlines = Executors.newSingleThreadScheduledExecutor { task -> Thread(task,"KuskaMapDeadline").apply { isDaemon=true } }

    suspend fun fetch(url: String, body: String? = null, timeoutMillis: Long = 9000): String = suspendCancellableCoroutine { continuation ->
        require(timeoutMillis in 1000..20000)
        val done = AtomicBoolean(false)
        val connection = AtomicReference<HttpURLConnection?>()
        val task = AtomicReference<Future<*>?>()
        fun stopWorker() {
            task.get()?.cancel(true)
            workers.execute { connection.get()?.disconnect() }
        }
        val timeout = deadlines.schedule({
            if (done.compareAndSet(false,true)) {
                continuation.resumeWithException(Failure(0,"La búsqueda superó el tiempo de espera."))
                stopWorker()
            }
        }, timeoutMillis, TimeUnit.MILLISECONDS)
        continuation.invokeOnCancellation {
            done.set(true); timeout.cancel(false); stopWorker()
        }
        task.set(workers.submit {
            try {
                if (done.get()) return@submit
                val conn = URL(url).openConnection() as HttpURLConnection
                connection.set(conn)
                if (done.get()) return@submit
                conn.connectTimeout=5000; conn.readTimeout=6000; conn.instanceFollowRedirects=false
                conn.setRequestProperty("User-Agent","KuskaGo/1.0 (prototipo academico; pe.kuskago.app)")
                conn.setRequestProperty("Accept","application/json")
                if (body != null) {
                    conn.requestMethod="POST"; conn.doOutput=true
                    conn.setRequestProperty("Content-Type","application/x-www-form-urlencoded; charset=UTF-8")
                    val payload=body.toByteArray(Charsets.UTF_8)
                    conn.setFixedLengthStreamingMode(payload.size)
                    conn.outputStream.use { it.write(payload) }
                }
                val status=conn.responseCode
                if (status != 200) throw Failure(status,"El servicio de mapas no está disponible ($status).")
                val bytes=conn.inputStream.use { input ->
                    val output=ByteArrayOutputStream(); val buffer=ByteArray(8192)
                    while (!done.get() && output.size() <= 1_048_576) {
                        val size=input.read(buffer,0,minOf(buffer.size,1_048_577-output.size()))
                        if (size < 0) break
                        output.write(buffer,0,size)
                    }
                    output.toByteArray()
                }
                if (bytes.size > 1_048_576) throw Failure(0,"La respuesta es demasiado grande; reduce el radio.")
                if (done.compareAndSet(false,true)) continuation.resume(bytes.toString(Charsets.UTF_8))
            } catch (e: Exception) {
                if (done.compareAndSet(false,true)) continuation.resumeWithException(e)
            } finally {
                timeout.cancel(false)
                connection.get()?.disconnect()
            }
        })
        if (done.get()) task.get()?.cancel(true)
    }
}
