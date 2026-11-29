package com.yehu.liquid

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/* La IA gratuita (Pollinations, la misma de WhyType): sin cuenta ni llave. Lee páginas y las resume,
   o busca por ti en varios sitios y te arma una página con la respuesta. */
object Inteligencia {
    private const val NAVEGADOR = "Mozilla/5.0 (Android 14; Mobile; rv:132.0) Gecko/132.0 Firefox/132.0"

    /* Pregunta a la IA y devuelve su texto */
    fun preguntar(sistema: String, usuario: String): String {
        val c = URL("https://text.pollinations.ai/openai").openConnection() as HttpURLConnection
        c.requestMethod = "POST"
        c.doOutput = true
        c.connectTimeout = 20_000
        c.readTimeout = 90_000
        c.setRequestProperty("Content-Type", "application/json")
        val cuerpo = JSONObject()
            .put("model", "openai")
            .put("messages", JSONArray()
                .put(JSONObject().put("role", "system").put("content", sistema))
                .put(JSONObject().put("role", "user").put("content", usuario)))
        try {
            c.outputStream.use { it.write(cuerpo.toString().toByteArray()) }
            if (c.responseCode !in 200..299) error("La IA no respondió (${c.responseCode})")
            val t = c.inputStream.bufferedReader().readText()
            return runCatching { JSONObject(t).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content") }.getOrDefault(t).trim()
        } finally {
            c.disconnect()
        }
    }

    /* El texto que se lee en una página (sin código, menús ni scripts) */
    fun textoDe(url: String, maximo: Int = 9000): Pair<String, String> {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 15_000
        c.instanceFollowRedirects = true
        c.setRequestProperty("User-Agent", NAVEGADOR)
        c.setRequestProperty("Accept-Language", "es-MX,es;q=0.9,en;q=0.7")
        val html = try { c.inputStream.bufferedReader().use { it.readText() } } finally { c.disconnect() }
        val titulo = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).find(html)?.groupValues?.get(1)?.let { limpiar(it) }.orEmpty()
        val cuerpo = html
            .replace(Regex("<(script|style|noscript|svg|nav|footer|header|form)[^>]*>.*?</\\1>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
            .replace(Regex("<(br|p|div|li|h[1-6]|tr)[^>]*>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("<[^>]+>"), " ")
        return titulo to limpiar(cuerpo).lines().map { it.trim() }.filter { it.length > 30 }.joinToString("\n").take(maximo)
    }

    private fun limpiar(t: String) = t
        .replace("&nbsp;", " ").replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'").replace("&lt;", "<").replace("&gt;", ">")
        .replace(Regex("&#(\\d+);")) { m -> m.groupValues[1].toIntOrNull()?.toChar()?.toString() ?: "" }
        .replace(Regex("[ \\t]+"), " ").trim()

    /* Resumir la página que estás viendo */
    suspend fun resumir(url: String): String = withContext(Dispatchers.IO) {
        val (titulo, texto) = textoDe(url)
        if (texto.length < 200) error("Esta página no tiene suficiente texto para resumir")
        preguntar(
            "Eres un asistente que resume páginas web en español de México, claro y breve. Responde con: una línea de resumen en negritas, " +
                "luego 4 a 7 viñetas con lo más importante (empieza cada una con '• '), y si aplica una sección 'Para recordar' con un dato clave. No inventes nada que no esté en el texto.",
            "Título: $titulo\nDirección: $url\n\nTexto de la página:\n$texto"
        )
    }

    class Fuente(val titulo: String, val url: String)
    class Respuesta(val texto: String, val fuentes: List<Fuente>)

    /* Navegar por mí: busca, lee los primeros resultados y arma una página con la respuesta */
    suspend fun navegarPorMi(pregunta: String): Respuesta = withContext(Dispatchers.IO) {
        val c = URL("https://html.duckduckgo.com/html/?q=" + URLEncoder.encode(pregunta, "UTF-8") + "&kl=mx-es").openConnection() as HttpURLConnection
        c.setRequestProperty("User-Agent", NAVEGADOR)
        c.connectTimeout = 10_000; c.readTimeout = 15_000
        val html = try { c.inputStream.bufferedReader().use { it.readText() } } finally { c.disconnect() }
        val enlaces = Regex("class=\"result__a\" href=\"([^\"]+)\"[^>]*>(.*?)</a>", RegexOption.DOT_MATCHES_ALL).findAll(html).mapNotNull { m ->
            var u = m.groupValues[1].replace("&amp;", "&")
            Regex("uddg=([^&]+)").find(u)?.let { u = URLDecoder.decode(it.groupValues[1], "UTF-8") }
            if (u.startsWith("//")) u = "https:$u"
            if (!u.startsWith("http") || u.contains("duckduckgo.com/y.js")) null
            else Fuente(limpiar(m.groupValues[2].replace(Regex("<[^>]+>"), "")), u)
        }.distinctBy { hostDe(it.url) }.take(5).toList()
        if (enlaces.isEmpty()) error("No encontré resultados para eso")
        val leidas = coroutineScope {
            enlaces.map { f -> async { runCatching { f to textoDe(f.url, 3500).second }.getOrNull() } }.awaitAll().filterNotNull().filter { it.second.length > 150 }
        }
        val fuentes = if (leidas.isEmpty()) enlaces else leidas.map { it.first }
        val material = leidas.mapIndexed { i, (f, t) -> "[${i + 1}] ${f.titulo} (${f.url})\n$t" }.joinToString("\n\n---\n\n")
        val texto = preguntar(
            "Eres Liquid, un navegador que busca por la persona. Con las fuentes que te doy, responde en español de México una página clara y útil: " +
                "empieza con la respuesta directa en 1 o 2 frases; luego secciones con títulos que empiecen con '## ' y viñetas que empiecen con '• '. " +
                "Si piden comparar o recomendar lugares/productos, haz una lista con lo mejor de cada uno. Cita las fuentes con [1], [2]. No inventes datos que no estén en las fuentes.",
            "Pregunta: $pregunta\n\nFuentes:\n" + material.ifBlank { enlaces.mapIndexed { i, f -> "[${i + 1}] ${f.titulo} ${f.url}" }.joinToString("\n") }
        )
        Respuesta(texto, fuentes)
    }
}

/* Lo que pidió la persona: un resumen de la página o "navegar por mí" */
object PedidoIA {
    var resumen by mutableStateOf<String?>(null)        // url que se está resumiendo
    var navegar by mutableStateOf<String?>(null)        // pregunta
}

/* Texto con formato sencillo: **negritas**, "## títulos" y viñetas */
@Composable
fun TextoIA(t: String, onFuente: ((Int) -> Unit)? = null) {
    val esquema = MaterialTheme.colorScheme
    Column {
        t.lines().forEach { l0 ->
            val l = l0.trimEnd()
            when {
                l.isBlank() -> Box(Modifier.height(8.dp))
                l.startsWith("#") -> Text(l.trimStart('#').trim().replace("**", ""), fontSize = 18.sp, fontWeight = FontWeight.Black, color = esquema.onSurface, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
                else -> {
                    val vineta = l.trimStart().let { it.startsWith("• ") || it.startsWith("- ") || it.startsWith("* ") }
                    val cuerpo = if (vineta) l.trimStart().drop(2) else l
                    val anotado = buildAnnotatedString {
                        var negrita = false
                        cuerpo.split("**").forEach { trozo ->
                            if (negrita) withStyle(SpanStyle(fontWeight = FontWeight.Black)) { append(trozo) } else append(trozo)
                            negrita = !negrita
                        }
                    }
                    Row(Modifier.padding(vertical = 2.dp)) {
                        if (vineta) Text("•", fontSize = 16.sp, fontWeight = FontWeight.Black, color = esquema.primary, modifier = Modifier.padding(end = 8.dp))
                        Text(anotado, fontSize = 15.5.sp, lineHeight = 22.sp, color = esquema.onSurface)
                    }
                }
            }
        }
    }
}

/* Mientras piensa: una gota que respira con los colores del degradado */
@Composable
fun PensandoIA(texto: String) {
    val ola = rememberInfiniteTransition(label = "pensando")
    val k by ola.animateFloat(0f, 1f, infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "k")
    val esquema = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(vertical = 30.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(56.dp).graphicsLayer { val e = 0.85f + 0.15f * kotlin.math.sin(k * 6.283f); scaleX = e; scaleY = e; rotationZ = k * 360f }
                .clip(RoundedCornerShape(50))
                .background(Brush.sweepGradient(listOf(Color(0xFFFF8FB1), Color(0xFF8F7BFF), Color(0xFF6BE3C9), Color(0xFFFFB36B), Color(0xFFFF8FB1))))
        )
        Text(texto, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = esquema.onSurface.copy(alpha = 0.7f), modifier = Modifier.padding(top = 14.dp))
    }
}

/* Resumen de la página: una hoja de cristal que sube desde abajo */
@Composable
fun HojaResumen(url: String, onCerrar: () -> Unit) {
    var texto by remember(url) { mutableStateOf<String?>(null) }
    var error by remember(url) { mutableStateOf<String?>(null) }
    LaunchedEffect(url) {
        runCatching { Inteligencia.resumir(url) }.onSuccess { texto = it }.onFailure { error = it.message ?: "No se pudo resumir" }
    }
    HojaIA("Resumen", hostDe(url), onCerrar) {
        when {
            error != null -> Text(error!!, fontSize = 15.sp, color = MaterialTheme.colorScheme.error)
            texto == null -> PensandoIA("Leyendo la página…")
            else -> TextoIA(texto!!)
        }
    }
}

/* Navegar por mí: una página armada con lo que encontró, con sus fuentes */
@Composable
fun PantallaNavegarPorMi(pregunta: String, onCerrar: () -> Unit) {
    var r by remember(pregunta) { mutableStateOf<Inteligencia.Respuesta?>(null) }
    var error by remember(pregunta) { mutableStateOf<String?>(null) }
    LaunchedEffect(pregunta) {
        runCatching { Inteligencia.navegarPorMi(pregunta) }.onSuccess { r = it }.onFailure { error = it.message ?: "No se pudo" }
    }
    val esquema = MaterialTheme.colorScheme
    HojaIA("Navegar por mí", pregunta, onCerrar) {
        when {
            error != null -> Text(error!!, fontSize = 15.sp, color = esquema.error)
            r == null -> PensandoIA("Buscando y leyendo por ti…")
            else -> {
                TextoIA(r!!.texto)
                Text("FUENTES", fontSize = 12.sp, fontWeight = FontWeight.Black, color = esquema.onSurface.copy(alpha = 0.55f), modifier = Modifier.padding(top = 20.dp, bottom = 6.dp))
                r!!.fuentes.forEachIndexed { i, f ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { onCerrar(); Navegador.nueva(false, f.url) }.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("${i + 1}", fontSize = 13.sp, fontWeight = FontWeight.Black, color = esquema.primary, modifier = Modifier.padding(end = 10.dp))
                        Column {
                            Text(f.titulo.ifBlank { hostDe(f.url) }, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = esquema.onSurface, maxLines = 1)
                            Text(hostDe(f.url), fontSize = 12.5.sp, color = esquema.onSurface.copy(alpha = 0.6f), maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HojaIA(titulo: String, detalle: String, onCerrar: () -> Unit, contenido: @Composable () -> Unit) {
    val esquema = MaterialTheme.colorScheme
    androidx.activity.compose.BackHandler { onCerrar() }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)).clickable(interactionSource = null, indication = null) { onCerrar() }) {
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(top = 40.dp)
                .clip(RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp))
                .background(esquema.background)
                .clickable(interactionSource = null, indication = null) { }
                .windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            Box(Modifier.fillMaxWidth().height(4.dp))
            Box(Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp).size(width = 42.dp, height = 5.dp).clip(RoundedCornerShape(3.dp)).background(esquema.onSurface.copy(alpha = 0.2f)))
            Row(Modifier.padding(start = 22.dp, end = 12.dp, top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("✦ $titulo", fontSize = 24.sp, fontWeight = FontWeight.Black, color = esquema.onSurface)
                    Text(detalle, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = esquema.onSurface.copy(alpha = 0.6f), maxLines = 1)
                }
                CirculoVidrio(IC_CERRAR, "Cerrar", null, tamano = 42.dp) { onCerrar() }
            }
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 14.dp)) {
                contenido()
                Box(Modifier.height(24.dp))
                Text("Hecho con IA a partir de lo que dicen las páginas; revisa las fuentes si es importante.", fontSize = 11.5.sp, color = esquema.onSurface.copy(alpha = 0.45f))
            }
        }
    }
}
