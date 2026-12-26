package pe.kuskago.app.ui.screens

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import pe.kuskago.app.data.db.KuskaDatabase
import pe.kuskago.app.data.db.RequisitosEntity
import pe.kuskago.app.data.db.descargar

// Solo etiquetas de orientación. El servidor no puede habilitar firmas, enlaces ni generadores.
private val leyendas = mapOf(
    "FORM_1000" to "Formulario oficial para completar",
    "ACTA" to "Emite la municipalidad o la Policía",
    "ACTA_PLANO" to "Prepara el plano y solicita el acta a la autoridad",
    "PLANO" to "Puedes preparar un croquis referencial",
    "FUT" to "Pide el formato de tu municipalidad",
    "ITSE" to "Verifica el anexo de seguridad con la municipalidad",
    "CERT_ITSE" to "Certificado municipal",
    "PODER" to "Verifica la representación del titular",
    "ABOGADO" to "Requiere revisión del abogado",
    "AUTORIDAD" to "Documento notarial o judicial",
    "SUNARP" to "Solicita el certificado en SUNARP",
    "RELACION" to "Prepara la relación de bienes",
    "RENIEC" to "Validación de identidad por RENIEC",
    "COFOPRI" to "Empadronamiento a cargo de COFOPRI",
    "DECLARACION" to "Revisa qué debes declarar y si hay un formato específico",
    "SOLICITUD" to "Consulta el formato de solicitud de tu municipalidad",
    "EXTERNO" to "Documento que debes reunir",
    "REVISAR_DNI" to "Verifica la vigencia de esta indicación municipal"
)

private data class Indice(val version: Int, val etiquetas: Map<String, String>)

private fun leerIndice(raw: String, tipo: String): Indice {
    val json = JSONObject(raw)
    val version = json.get("version") as Int
    require(json.get("schema") == 1 && version > 0 && raw.length <= 512 * 1024)
    val grupos = json.getJSONObject("etiquetas")
    val tipos = setOf("constancia","licencia","terreno","dni","herencia","pension65")
    require(grupos.length() == tipos.size)
    val salida = mutableMapOf<String, String>()
    for (id in tipos) {
        val items = grupos.getJSONObject(id)
        for (texto in items.keys()) {
            require(texto.isNotBlank() && texto.length <= 2048)
            val leyenda = leyendas.getValue(items.get(texto) as String)
            if (tipo == id) salida[texto] = leyenda
        }
    }
    return Indice(version, salida)
}

@Composable
internal fun etiquetasGuia(tipo: String): Map<String, String> {
    val context = LocalContext.current.applicationContext
    return key(tipo) {
        produceState<Map<String, String>>(emptyMap(), tipo) {
            withContext(Dispatchers.IO) {
                val base = context.assets.open("documentos.json").bufferedReader().use { leerIndice(it.readText(), tipo) }
                value = base.etiquetas
                try {
                    val dao = KuskaDatabase.get(context).requisitosDao()
                    val cache = dao.obtener("documentos")
                    val anterior = cache?.takeIf { it.version > base.version }?.let {
                        runCatching { leerIndice(it.contenido, tipo) }.getOrNull()?.takeIf { ficha -> ficha.version == it.version }
                    } ?: base
                    value = anterior.etiquetas
                    val raw = descargar("https://kuskago-requisitos.pages.dev/documentos.json", limite = 512 * 1024)
                    val nuevo = leerIndice(raw, tipo)
                    if (nuevo.version > anterior.version) {
                        dao.actualizar(RequisitosEntity("documentos", nuevo.version, raw))
                        value = nuevo.etiquetas
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Conservar la última copia válida sin interrumpir el formulario.
                }
            }
        }.value
    }
}

internal fun Map<String, String>.orientar(texto: String): String =
    this[texto]?.let { "$it · $texto" } ?: texto
