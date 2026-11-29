package com.yehu.liquid

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import org.json.JSONArray
import org.json.JSONObject

/* Espacios (como en Arc): grupos de pestañas, cada uno con su nombre y su degradado.
   Cambias de espacio en la vista de pestañas y todo el navegador toma su color. */
data class Espacio(val id: Int, val nombre: String, val paleta: Int)

val PALETAS: List<Pair<String, List<Color>>> = listOf(
    "Algodón" to listOf(Color(0xFFFF8FB1), Color(0xFF8F7BFF), Color(0xFFFFB36B), Color(0xFF6BE3C9)),
    "Océano" to listOf(Color(0xFF3FA9F5), Color(0xFF6BE3C9), Color(0xFF7A7BFF), Color(0xFF9FE7FF)),
    "Atardecer" to listOf(Color(0xFFFF7A59), Color(0xFFFFC15E), Color(0xFFE8579B), Color(0xFFFF9E7A)),
    "Bosque" to listOf(Color(0xFF3DBE7A), Color(0xFFB4E05C), Color(0xFF2FA3A0), Color(0xFF8FD6A5)),
    "Lavanda" to listOf(Color(0xFFB79BFF), Color(0xFFFF9BE0), Color(0xFF8FB8FF), Color(0xFFE0C3FF)),
    "Medianoche" to listOf(Color(0xFF3A3FD9), Color(0xFF7A3FD9), Color(0xFF1F7AD9), Color(0xFF5A2FA8))
)

object Espacios {
    val lista = mutableStateListOf<Espacio>()
    var actual by mutableIntStateOf(1)
        private set
    private var ctx: Context? = null

    fun cargar(c: Context) {
        if (ctx != null) return
        ctx = c.applicationContext
        val p = c.getSharedPreferences("liquid_espacios", Context.MODE_PRIVATE)
        runCatching {
            val a = JSONArray(p.getString("lista", "[]"))
            for (i in 0 until a.length()) { val o = a.getJSONObject(i); lista.add(Espacio(o.getInt("id"), o.getString("nombre"), o.optInt("paleta"))) }
        }
        if (lista.isEmpty()) lista.add(Espacio(1, "Personal", 0))
        actual = p.getInt("actual", lista.first().id).takeIf { id -> lista.any { it.id == id } } ?: lista.first().id
    }

    private fun guardar() {
        val c = ctx ?: return
        val a = JSONArray()
        lista.forEach { a.put(JSONObject().put("id", it.id).put("nombre", it.nombre).put("paleta", it.paleta)) }
        c.getSharedPreferences("liquid_espacios", Context.MODE_PRIVATE).edit().putString("lista", a.toString()).putInt("actual", actual).apply()
    }

    fun de(id: Int): Espacio = lista.firstOrNull { it.id == id } ?: lista.first()
    fun paleta(): List<Color> = PALETAS[de(actual).paleta.coerceIn(0, PALETAS.size - 1)].second

    fun crear(nombre: String, paleta: Int): Espacio {
        val e = Espacio((lista.maxOfOrNull { it.id } ?: 0) + 1, nombre.trim().ifBlank { "Espacio" }.take(24), paleta)
        lista.add(e)
        guardar()
        return e
    }

    fun editar(id: Int, nombre: String, paleta: Int) {
        val i = lista.indexOfFirst { it.id == id }.takeIf { it >= 0 } ?: return
        lista[i] = lista[i].copy(nombre = nombre.trim().ifBlank { lista[i].nombre }.take(24), paleta = paleta)
        guardar()
    }

    /* Borrar un espacio: sus pestañas pasan al primero */
    fun borrar(id: Int) {
        if (lista.size <= 1) return
        lista.removeAll { it.id == id }
        val destino = lista.first().id
        Navegador.pestanas.filter { it.espacio == id }.forEach { it.espacio = destino }
        if (actual == id) actual = destino
        guardar()
        Navegador.guardar()
    }

    /* Pasar a otro espacio: se abre su última pestaña (o una nueva) */
    fun cambiar(id: Int) {
        if (lista.none { it.id == id }) return
        if (actual != id) Vibra.tic()
        actual = id
        guardar()
        val suyas = Navegador.normales()
        val act = Navegador.actual
        if (act == null || act.privada || act.espacio != id) {
            suyas.maxByOrNull { it.ultimaVez }?.let { Navegador.seleccionar(it) } ?: Navegador.nueva(false, escribir = false)
        }
    }

    fun siguiente(dir: Int) {
        val i = lista.indexOfFirst { it.id == actual }
        val j = i + dir
        if (j in lista.indices) cambiar(lista[j].id)
    }
}
