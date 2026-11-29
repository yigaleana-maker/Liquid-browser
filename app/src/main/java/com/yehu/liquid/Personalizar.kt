package com.yehu.liquid

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.WebExtension

/* Personalizar un sitio (como los Boosts de Arc): su letra, tamaño de texto, tono de color y quitarle
   las barras pegajosas. Se guarda por sitio y lo aplica una extensión interna en cada página. */
data class Boost(val fuente: Int = 0, val texto: Int = 100, val tono: Int = 0, val ocultarFijos: Boolean = false) {
    val activo get() = fuente != 0 || texto != 100 || tono != 0 || ocultarFijos
}

val FUENTES = listOf("Original" to "", "Con serifa" to "Georgia, 'Noto Serif', serif", "Redondeada" to "'Nunito', 'Quicksand', system-ui, sans-serif", "Máquina" to "'Courier New', 'Noto Sans Mono', monospace")
val TONOS = listOf("Original" to "", "Cálido" to "sepia(0.35) saturate(1.1)", "Grises" to "grayscale(1)", "Vivo" to "saturate(1.45) contrast(1.05)", "Suave" to "saturate(0.7) brightness(1.03)")

object Personalizar {
    private var extension: WebExtension? = null
    private var ctx: Context? = null
    var version by mutableIntStateOf(0)
        private set

    private fun p(c: Context) = c.getSharedPreferences("liquid_boosts", Context.MODE_PRIVATE)

    fun de(c: Context, host: String): Boost = runCatching {
        val o = JSONObject(p(c).getString(host, null) ?: return Boost())
        Boost(o.optInt("f"), o.optInt("t", 100), o.optInt("c"), o.optBoolean("o"))
    }.getOrDefault(Boost())

    fun guardar(c: Context, host: String, b: Boost) {
        if (b.activo) p(c).edit().putString(host, JSONObject().put("f", b.fuente).put("t", b.texto).put("c", b.tono).put("o", b.ocultarFijos).toString()).apply()
        else p(c).edit().remove(host).apply()
        version++
    }

    /* La respuesta a la página: lo que eligió la persona para este sitio */
    private val delegado = object : WebExtension.MessageDelegate {
        override fun onMessage(nativeApp: String, message: Any, sender: WebExtension.MessageSender): GeckoResult<Any>? {
            val c = ctx ?: return null
            val host = (message as? JSONObject)?.optString("host").orEmpty()
            val b = de(c, host)
            val r = JSONObject().put("activo", b.activo).put("cookies", Preferencias.quitarCookies)
                .put("fuente", FUENTES.getOrNull(b.fuente)?.second.orEmpty())
                .put("texto", b.texto)
                .put("filtro", TONOS.getOrNull(b.tono)?.second.orEmpty())
                .put("ocultarFijos", b.ocultarFijos)
            return GeckoResult.fromValue(r)
        }
    }

    /* Instala la extensión interna una vez */
    fun iniciar(c: Context, rt: GeckoRuntime) {
        ctx = c.applicationContext
        runCatching {
            rt.webExtensionController.ensureBuiltIn("resource://android/assets/boost/", "boost@liquid").accept({ e ->
                extension = e
                Navegador.pestanas.forEach { it.sesion?.let { s -> conectar(s) } }
            }, { })
        }
    }

    /* Cada pestaña necesita poder hablar con la extensión */
    fun conectar(s: GeckoSession) {
        val e = extension ?: return
        runCatching { s.webExtensionController.setMessageDelegate(e, delegado, "liquid") }
    }
}

/* La ventanita para personalizar el sitio que estás viendo */
@Composable
fun DialogoPersonalizar(p: Pestana, onCerrar: () -> Unit) {
    val ctx = LocalContext.current
    val host = hostDe(p.url)
    val inicial = remember(host) { Personalizar.de(ctx, host) }
    var fuente by remember { mutableIntStateOf(inicial.fuente) }
    var texto by remember { mutableIntStateOf(inicial.texto) }
    var tono by remember { mutableIntStateOf(inicial.tono) }
    var ocultar by remember { mutableStateOf(inicial.ocultarFijos) }
    fun aplicar(b: Boost) { Personalizar.guardar(ctx, host, b); p.sesion?.reload() }
    AlertDialog(
        onDismissRequest = onCerrar,
        title = { Text("Personalizar $host", fontWeight = FontWeight.Black) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Letra", fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                    FUENTES.forEachIndexed { i, (n, _) -> FilterChip(fuente == i, { fuente = i }, label = { Text(n, fontSize = 12.sp) }) }
                }
                Text("Tamaño del texto · $texto%", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
                Slider(texto.toFloat(), { texto = ((it / 10).toInt() * 10) }, valueRange = 80f..160f)
                Text("Tono", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                    TONOS.take(3).forEachIndexed { i, (n, _) -> FilterChip(tono == i, { tono = i }, label = { Text(n, fontSize = 12.sp) }) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TONOS.drop(3).forEachIndexed { i, (n, _) -> FilterChip(tono == i + 3, { tono = i + 3 }, label = { Text(n, fontSize = 12.sp) }) }
                }
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Quitar barras pegajosas", fontWeight = FontWeight.Bold)
                        Text("Avisos y barras que se quedan pegados al bajar", fontSize = 12.5.sp)
                    }
                    Switch(ocultar, { ocultar = it })
                }
            }
        },
        confirmButton = { TextButton(onClick = { aplicar(Boost(fuente, texto, tono, ocultar)); onCerrar() }) { Text("Aplicar", fontWeight = FontWeight.Black) } },
        dismissButton = {
            TextButton(onClick = { aplicar(Boost()); onCerrar() }) { Text("Como era") }
        }
    )
}

/* Pestañas fijadas (como en Arc): tus sitios de siempre arriba de las pestañas de cada espacio, que nunca se archivan */
object Fijadas {
    var version by mutableIntStateOf(0)
        private set
    private fun clave(espacio: Int) = "fijadas_$espacio"

    fun de(c: Context, espacio: Int = Espacios.actual): List<Sitio> = runCatching {
        val a = JSONArray(c.getSharedPreferences("liquid", Context.MODE_PRIVATE).getString(clave(espacio), "[]"))
        (0 until a.length()).map { val o = a.getJSONObject(it); Sitio(o.getString("u"), o.optString("t")) }
    }.getOrDefault(emptyList())

    private fun poner(c: Context, l: List<Sitio>) {
        val a = JSONArray(); l.forEach { a.put(JSONObject().put("u", it.url).put("t", it.titulo)) }
        c.getSharedPreferences("liquid", Context.MODE_PRIVATE).edit().putString(clave(Espacios.actual), a.toString()).apply()
        version++
    }

    fun esta(c: Context, url: String) = de(c).any { hostDe(it.url) == hostDe(url) }
    fun alternar(c: Context, url: String, titulo: String): Boolean {
        Vibra.clic()
        val l = de(c)
        return if (esta(c, url)) { poner(c, l.filterNot { hostDe(it.url) == hostDe(url) }); false }
        else { poner(c, (l + Sitio(url, titulo)).take(12)); true }
    }

    /* ¿Algún espacio tiene fijado este sitio? (esas pestañas no se archivan) */
    fun algunaVez(c: Context, url: String) = Espacios.lista.any { e -> de(c, e.id).any { hostDe(it.url) == hostDe(url) } }

    /* Tocar una fijada: si ya hay pestaña de ese sitio en el espacio, se va a ella; si no, la abre */
    fun abrir(s: Sitio) {
        val ya = Navegador.normales().firstOrNull { hostDe(it.url) == hostDe(s.url) }
        Navegador.verPestanas = false
        if (ya != null) Navegador.seleccionar(ya) else Navegador.nueva(false, s.url, escribir = false)
    }
}
