package pe.kuskago.app.ui.screens

import java.text.Collator
import java.text.Normalizer
import java.util.Locale

// INEI, cuadro distrital 2018-2026, publicación 6894980. Provincia 1501 rotulada Lima.
internal class UbigeoPension65(lineas: Sequence<String>) {
    private val orden = Collator.getInstance(Locale.forLanguageTag("es-PE"))
    private val zonas = lineas.map { it.split('\t') }.toList()
        .groupBy { it[0] }.mapValues { (_, filas) ->
            filas.groupBy({ it[1] }, { it[2] }).mapValues { it.value.sortedWith(orden) }
        }

    val departamentos = zonas.keys.sortedWith(orden)
    fun provincias(dep: String) = zonas[dep]?.keys?.sortedWith(orden).orEmpty()
    fun distritos(dep: String, prov: String) = zonas[dep]?.get(prov).orEmpty()

    // No deducir una provincia si varias tienen un distrito con el mismo nombre.
    fun inicial(datos: Map<String, String>): Map<String, String> {
        fun normal(s: String) = Normalizer.normalize(s.trim().lowercase(), Normalizer.Form.NFD)
            .replace("\u0301", "")
        val claves = listOf("departamento", "provincia", "distrito")
        val base = claves.map { normal(datos[it].orEmpty()) }
        if (base.all { it.isBlank() }) return emptyMap()
        val coincidencias = zonas.flatMap { (d, provincias) ->
            provincias.flatMap { (p, distritos) -> distritos.map { listOf(d, p, it) } }
        }.filter { fila -> base.indices.all { base[it].isEmpty() || normal(fila[it]) == base[it] } }
        return buildMap {
            for (i in claves.indices) {
                val valor = coincidencias.map { it[i] }.distinct().singleOrNull() ?: break
                if (base.drop(i).all { it.isEmpty() }) break
                put(claves[i], valor)
            }
        }
    }
}
