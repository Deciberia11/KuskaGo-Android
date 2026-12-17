package pe.kuskago.app.data.db

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import pe.kuskago.app.BuildConfig
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

@Entity(tableName = "requisitos")
data class RequisitosEntity(@PrimaryKey val tipo: String, val version: Int, val contenido: String)

@Dao
interface RequisitosDao {
    @Query("SELECT * FROM requisitos WHERE tipo = :tipo")
    fun obtener(tipo: String): RequisitosEntity?

    @Upsert
    fun guardar(ficha: RequisitosEntity)

    @Transaction
    fun actualizar(ficha: RequisitosEntity) {
        if ((obtener(ficha.tipo)?.version ?: 0) < ficha.version) guardar(ficha)
    }
}

const val MIDIS = "https://www.gob.pe/114811-programa-nacional-de-asistencia-solidaria-pension-65"

data class FichaPension(val version: Int, val requisitos: List<String>)

private fun parseFicha(raw: String): FichaPension {
    val doc = JSONObject(raw)
    require(doc.getString("id") == "pension65" && doc.getString("source") == MIDIS)
    val version = doc.get("version") as? Int ?: error("Versión inválida")
    val items = doc.getJSONArray("requirements")
    require(version > 0 && items.length() in 2..20)
    return FichaPension(version, List(items.length()) {
        val text = items.get(it) as? String ?: error("Requisito inválido")
        require(text.isNotBlank() && text.length <= 800)
        text
    })
}

internal fun descargar(direccion: String = BuildConfig.PENSION65_URL, limite: Int = 65536): String {
    val url = URL(direccion)
    require(url.protocol == "https" || (BuildConfig.DEBUG && url.protocol == "http" &&
        url.host in setOf("10.0.2.2", "127.0.0.1", "localhost")))
    val connection = url.openConnection() as HttpURLConnection
    try {
        connection.instanceFollowRedirects = false
        connection.connectTimeout = 5000
        connection.readTimeout = 5000
        if (connection.responseCode != 200) throw IOException("Ficha no disponible")
        return connection.inputStream.bufferedReader().use { reader ->
            val buffer = CharArray(4096)
            val result = StringBuilder()
            while (true) {
                val n = reader.read(buffer)
                if (n < 0) break
                require(result.length + n <= limite)
                result.append(buffer, 0, n)
            }
            result.toString()
        }
    } finally {
        connection.disconnect()
    }
}

suspend fun fichaPension(context: Context, actualizar: Boolean) = withContext(Dispatchers.IO) {
    val base = context.assets.open("pension65.json").bufferedReader().use { parseFicha(it.readText()) }
    val dao = KuskaDatabase.get(context).requisitosDao()
    if (actualizar) {
        val raw = descargar()
        val ficha = parseFicha(raw)
        val vigente = dao.obtener("pension65")?.takeIf { it.version > base.version }
            ?.let { parseFicha(it.contenido) } ?: base
        require(ficha.version > vigente.version || ficha == vigente)
        if (ficha.version > vigente.version) dao.actualizar(RequisitosEntity("pension65", ficha.version, raw))
    }
    dao.obtener("pension65")?.takeIf { it.version > base.version }?.let { parseFicha(it.contenido) } ?: base
}
