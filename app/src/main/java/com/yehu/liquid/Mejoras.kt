package com.yehu.liquid

import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/* ───────── Leer después, sin internet ───────── */

class Guardada(val id: String, val url: String, val titulo: String, val cuando: Long, val texto: String)

object LeerDespues {
    var version by mutableIntStateOf(0)
        private set
    var verLista by mutableStateOf(false)
    var leyendo by mutableStateOf<Guardada?>(null)

    private fun carpeta(c: Context) = File(c.filesDir, "leer_despues").apply { mkdirs() }

    /* Del modo lectura "about:reader?url=…" saca la dirección real */
    private fun real(url: String): String =
        if (url.startsWith("about:reader")) Uri.parse(url).getQueryParameter("url") ?: url else url

    fun todas(c: Context): List<Guardada> = (carpeta(c).listFiles() ?: emptyArray()).mapNotNull { f ->
        runCatching {
            val o = JSONObject(f.readText())
            Guardada(f.nameWithoutExtension, o.getString("u"), o.optString("t"), o.optLong("c"), o.optString("x"))
        }.getOrNull()
    }.sortedByDescending { it.cuando }

    fun esta(c: Context, url: String) = todas(c).any { it.url == real(url) }

    /* Baja el texto de la página y lo guarda en el teléfono */
    suspend fun guardar(c: Context, url0: String, titulo0: String): Boolean = withContext(Dispatchers.IO) {
        val url = real(url0)
        runCatching {
            val (t, texto, _) = Inteligencia.leer(url, 200_000)
            if (texto.length < 200) error("poco texto")
            val id = System.currentTimeMillis().toString()
            File(carpeta(c), "$id.json").writeText(
                JSONObject().put("u", url).put("t", t.ifBlank { titulo0 }.ifBlank { hostDe(url) }).put("c", System.currentTimeMillis()).put("x", texto).toString()
            )
            withContext(Dispatchers.Main) { version++ }
            true
        }.getOrDefault(false)
    }

    fun borrar(c: Context, g: Guardada) { File(carpeta(c), "${g.id}.json").delete(); version++ }
}

@Composable
fun PantallaLeerDespues(onCerrar: () -> Unit) {
    val ctx = LocalContext.current
    val esquema = MaterialTheme.colorScheme
    val lista = remember(LeerDespues.version) { LeerDespues.todas(ctx) }
    androidx.activity.compose.BackHandler { onCerrar() }
    Column(Modifier.fillMaxSize().background(esquema.background).clickable(interactionSource = null, indication = null) { }.windowInsetsPadding(WindowInsets.statusBars)) {
        Row(Modifier.fillMaxWidth().padding(start = 22.dp, end = 12.dp, top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Para leer después", fontSize = 28.sp, fontWeight = FontWeight.Black, color = esquema.onSurface)
                Text("Se leen aunque no tengas internet", fontSize = 13.sp, color = esquema.onSurface.copy(alpha = 0.6f))
            }
            CirculoVidrio(IC_CERRAR, "Cerrar", null, tamano = 42.dp) { onCerrar() }
        }
        if (lista.isEmpty()) {
            Text("Aún no guardas nada. En una página toca ⋯ → Leer después.", fontSize = 15.sp, color = esquema.onSurface.copy(alpha = 0.6f), modifier = Modifier.padding(24.dp))
        }
        LazyColumn(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.navigationBars)) {
            items(lista, key = { it.id }) { g ->
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).clip(RoundedCornerShape(18.dp))
                        .background(esquema.onSurface.copy(alpha = 0.05f)).clickable { LeerDespues.leyendo = g }.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconoSitio(Iconos.de(ctx, g.url), g.url, g.titulo, 28.dp)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(g.titulo, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = esquema.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text("${hostDe(g.url)} · ${(g.texto.length / 1200).coerceAtLeast(1)} min", fontSize = 12.5.sp, color = esquema.onSurface.copy(alpha = 0.55f), maxLines = 1)
                    }
                    Box(Modifier.size(36.dp).clip(RoundedCornerShape(18.dp)).clickable { LeerDespues.borrar(ctx, g) }, contentAlignment = Alignment.Center) {
                        Icon(IC_BORRAR, "Borrar", Modifier.size(18.dp), tint = esquema.onSurface.copy(alpha = 0.5f))
                    }
                }
            }
        }
    }
}

/* El lector: el texto guardado, cómodo, con letra con serifa */
@Composable
fun LectorGuardado(g: Guardada, onCerrar: () -> Unit) {
    val esquema = MaterialTheme.colorScheme
    androidx.activity.compose.BackHandler { onCerrar() }
    Box(Modifier.fillMaxSize().background(esquema.background).clickable(interactionSource = null, indication = null) { }) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars).padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(Modifier.widthIn(max = 640.dp)) {
                Spacer(Modifier.height(64.dp))
                Text(hostDe(g.url), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = esquema.primary)
                Text(g.titulo, fontSize = 27.sp, lineHeight = 33.sp, fontWeight = FontWeight.Black, color = esquema.onSurface, modifier = Modifier.padding(top = 6.dp, bottom = 18.dp))
                g.texto.split("\n").filter { it.isNotBlank() }.forEach { par ->
                    Text(par, fontSize = 18.sp, lineHeight = 29.sp, fontFamily = FontFamily.Serif, color = esquema.onSurface.copy(alpha = 0.9f), modifier = Modifier.padding(bottom = 14.dp))
                }
                TextButton(onClick = { onCerrar(); LeerDespues.verLista = false; Navegador.nueva(false, g.url, escribir = false) }, modifier = Modifier.padding(vertical = 20.dp)) {
                    Text("Abrir la página original", fontWeight = FontWeight.Black)
                }
            }
        }
        CirculoVidrio(IC_CERRAR, "Cerrar", null, Modifier.align(Alignment.TopEnd).windowInsetsPadding(WindowInsets.statusBars).padding(12.dp), tamano = 42.dp) { onCerrar() }
    }
}

/* ───────── Atajos de búsqueda: "w gatos" busca en Wikipedia ───────── */

data class Atajo(val clave: String, val nombre: String, val url: String)

object Atajos {
    private val PREDETERMINADOS = listOf(
        Atajo("w", "Wikipedia", "https://es.wikipedia.org/w/index.php?search=%s"),
        Atajo("ml", "Mercado Libre", "https://listado.mercadolibre.com.mx/%s"),
        Atajo("a", "Amazon", "https://www.amazon.com.mx/s?k=%s"),
        Atajo("m", "Mapas", "https://www.google.com/maps/search/%s"),
        Atajo("i", "Imágenes", "https://duckduckgo.com/?q=%s&ia=images&iax=images")
    )
    var lista by mutableStateOf(PREDETERMINADOS)
        private set
    private fun p(c: Context) = c.getSharedPreferences("liquid_ajustes", Context.MODE_PRIVATE)

    fun iniciar(c: Context) {
        val s = p(c).getString("atajos", null) ?: return
        lista = runCatching {
            val a = JSONArray(s)
            (0 until a.length()).map { val o = a.getJSONObject(it); Atajo(o.getString("k"), o.getString("n"), o.getString("u")) }
        }.getOrDefault(PREDETERMINADOS)
    }

    private fun guardar(c: Context, l: List<Atajo>) {
        lista = l
        val a = JSONArray(); l.forEach { a.put(JSONObject().put("k", it.clave).put("n", it.nombre).put("u", it.url)) }
        p(c).edit().putString("atajos", a.toString()).apply()
    }

    fun agregar(c: Context, x: Atajo) = guardar(c, lista.filterNot { it.clave.equals(x.clave, true) } + x)
    fun quitar(c: Context, x: Atajo) = guardar(c, lista - x)

    /* "w gatos" → (Wikipedia, "gatos") */
    fun de(texto: String): Pair<Atajo, String>? {
        val partes = texto.trim().split(Regex("\\s+"), limit = 2)
        if (partes.size < 2 || partes[1].isBlank()) return null
        val a = lista.firstOrNull { it.clave.equals(partes[0], true) } ?: return null
        return a to partes[1]
    }

    fun direccion(texto: String): String? = de(texto)?.let { (a, q) -> a.url.replace("%s", Uri.encode(q)) }
}

@Composable
fun DialogoAtajo(onCerrar: () -> Unit) {
    val ctx = LocalContext.current
    var clave by remember { mutableStateOf("") }
    var nombre by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("https://") }
    val valido = clave.isNotBlank() && !clave.contains(' ') && nombre.isNotBlank() && url.contains("%s") && url.startsWith("http")
    AlertDialog(
        onDismissRequest = onCerrar,
        title = { Text("Nuevo atajo", fontWeight = FontWeight.Black) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(clave, { clave = it.trim().lowercase() }, label = { Text("Letras del atajo (ej. yt)") }, singleLine = true)
                OutlinedTextField(nombre, { nombre = it }, label = { Text("Nombre") }, singleLine = true)
                OutlinedTextField(url, { url = it.trim() }, label = { Text("Dirección de búsqueda") }, singleLine = true)
                Text("Pon %s donde va lo que buscas. Ej.: https://sitio.com/buscar?q=%s", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
            }
        },
        confirmButton = { TextButton(enabled = valido, onClick = { Atajos.agregar(ctx, Atajo(clave, nombre.trim(), url)); onCerrar() }) { Text("Guardar", fontWeight = FontWeight.Black) } },
        dismissButton = { TextButton(onClick = onCerrar) { Text("Cancelar") } }
    )
}

/* ───────── Captura de la página ───────── */

object Captura {
    fun tomar(a: Activity) {
        val v = Navegador.vistaActual ?: return
        runCatching {
            v.capturePixels().accept({ bmp -> if (bmp != null) guardarYCompartir(a, bmp) }, { Toast.makeText(a, "No se pudo tomar la captura", Toast.LENGTH_SHORT).show() })
        }
    }

    private fun guardarYCompartir(a: Activity, b: Bitmap) {
        val nombre = "Liquid_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".png"
        val valores = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, nombre)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            if (android.os.Build.VERSION.SDK_INT >= 29) put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Liquid")
        }
        val uri = runCatching {
            val u = a.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, valores) ?: return@runCatching null
            a.contentResolver.openOutputStream(u)?.use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            u
        }.getOrNull()
        if (uri == null) { Toast.makeText(a, "No se pudo guardar la captura", Toast.LENGTH_SHORT).show(); return }
        Vibra.clic()
        Toast.makeText(a, "Captura guardada en Fotos › Liquid", Toast.LENGTH_SHORT).show()
        val i = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        a.startActivity(Intent.createChooser(i, "Compartir captura"))
    }
}

/* ───────── Pestañas privadas con huella ───────── */

object BloqueoPrivadas {
    var activo by mutableStateOf(false)
        private set
    var bloqueado by mutableStateOf(false)
    private fun p(c: Context) = c.getSharedPreferences("liquid_ajustes", Context.MODE_PRIVATE)
    fun iniciar(c: Context) { activo = p(c).getBoolean("bloquear_privadas", false) }
    fun poner(c: Context, v: Boolean) { activo = v; p(c).edit().putBoolean("bloquear_privadas", v).apply() }

    /* Al salir de Liquid se cierran con llave (si hay alguna abierta) */
    fun alSalir() { if (activo && Navegador.privadas().isNotEmpty()) bloqueado = true }

    /* ¿Se está viendo algo privado? */
    val tapando get() = bloqueado && (Navegador.actual?.privada == true || (Navegador.verPestanas && Navegador.cuadriculaPrivada))
}

@Composable
fun CandadoPrivadas() {
    val ctx = LocalContext.current
    fun abrir() { (ctx as? Activity)?.let { a -> conHuella(a, "Ver tus pestañas privadas") { BloqueoPrivadas.bloqueado = false } } }
    LaunchedEffect(Unit) { abrir() }
    androidx.activity.compose.BackHandler {
        BloqueoPrivadas.bloqueado = true
        Navegador.verPestanas = false
        Navegador.normales().lastOrNull()?.let { Navegador.seleccionar(it) } ?: Navegador.nueva(false, escribir = false)
    }
    Box(Modifier.fillMaxSize().background(Color(0xFF140A2E)).clickable(interactionSource = null, indication = null) { abrir() }, contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
            Icon(IC_CANDADO, null, Modifier.size(56.dp), tint = Color.White)
            Text("Pestañas privadas", fontSize = 24.sp, fontWeight = FontWeight.Black, color = Color.White, modifier = Modifier.padding(top = 16.dp))
            Text("Toca para abrirlas con tu huella", fontSize = 15.sp, color = Color.White.copy(alpha = 0.7f), textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
        }
    }
}
