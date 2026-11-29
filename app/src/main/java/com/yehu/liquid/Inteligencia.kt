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
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.asImageBitmap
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

    /* Título, texto e imagen principal de una página */
    fun leer(url: String, maximo: Int): Triple<String, String, String?> {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000; c.readTimeout = 15_000
        c.instanceFollowRedirects = true
        c.setRequestProperty("User-Agent", NAVEGADOR)
        c.setRequestProperty("Accept-Language", "es-MX,es;q=0.9,en;q=0.7")
        val html = try { c.inputStream.bufferedReader().use { it.readText() } } finally { c.disconnect() }
        val (t, cuerpo) = deHtml(html, maximo)
        return Triple(t, cuerpo, imagenDe(html, url))
    }

    private fun deHtml(html: String, maximo: Int): Pair<String, String> {
        val titulo = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).find(html)?.groupValues?.get(1)?.let { limpiar(it) }.orEmpty()
        val cuerpo = html
            .replace(Regex("<(script|style|noscript|svg|nav|footer|header|form)[^>]*>.*?</\\1>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
            .replace(Regex("<(br|p|div|li|h[1-6]|tr)[^>]*>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("<[^>]+>"), " ")
        return titulo to limpiar(cuerpo).lines().map { it.trim() }.filter { it.length > 30 }.joinToString("\n").take(maximo)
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

    /* La foto principal de una página (og:image), para el carrusel de Navegar por mí */
    fun imagenDe(html: String, base: String): String? {
        val m = Regex("<meta[^>]+(?:property|name)=[\"'](?:og:image|twitter:image)[\"'][^>]*content=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE).find(html)
            ?: Regex("<meta[^>]+content=[\"']([^\"']+)[\"'][^>]*(?:property|name)=[\"'](?:og:image|twitter:image)[\"']", RegexOption.IGNORE_CASE).find(html)
        val u = m?.groupValues?.get(1)?.replace("&amp;", "&") ?: return null
        return runCatching { java.net.URL(java.net.URL(base), u).toString() }.getOrNull()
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
    class Respuesta(val texto: String, val fuentes: List<Fuente>, val imagenes: List<String> = emptyList(), val leidas: Int = 0)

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
            enlaces.map { f -> async { runCatching { val (_, t, img) = leer(f.url, 3500); Triple(f, t, img) }.getOrNull() } }.awaitAll().filterNotNull().filter { it.second.length > 150 }
        }
        val fuentes = if (leidas.isEmpty()) enlaces else leidas.map { it.first }
        val imagenes = leidas.mapNotNull { it.third }.filter { it.startsWith("http") }.distinct().take(6)
        val material = leidas.mapIndexed { i, (f, t, _) -> "[${i + 1}] ${f.titulo} (${f.url})\n$t" }.joinToString("\n\n---\n\n")
        val texto = preguntar(
            "Eres Liquid, un navegador que busca por la persona. Con las fuentes que te doy, arma en español de México una página clara y bonita: " +
                "1) una primera línea con un título que empiece con '# '. 2) la respuesta directa en 1 o 2 frases. " +
                "3) si hay varias cosas (lugares, productos, pasos, opciones), una línea por cada una que empiece con un emoji que la represente, " +
                "luego el nombre en **negritas**, luego ' — ' y una descripción breve. 4) si hace falta, secciones con títulos que empiecen con '## '. " +
                "Cita las fuentes con [1], [2]. No inventes datos que no estén en las fuentes.",
            "Pregunta: $pregunta\n\nFuentes:\n" + material.ifBlank { enlaces.mapIndexed { i, f -> "[${i + 1}] ${f.titulo} ${f.url}" }.joinToString("\n") }
        )
        Respuesta(texto, fuentes, imagenes, leidas.size.coerceAtLeast(fuentes.size))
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
                    val sinVineta = if (vineta) l.trimStart().drop(2) else l.trimStart()
                    /* ¿Empieza con un emoji? Entonces va como en Arc: el emoji grande y el nombre subrayado */
                    val emoji = sinVineta.takeIf { it.isNotEmpty() }?.let { x ->
                        val cp = x.codePointAt(0)
                        val tipo = Character.getType(cp)
                        if (tipo == Character.OTHER_SYMBOL.toInt() || tipo == Character.SURROGATE.toInt() || cp >= 0x1F000) {
                            val fin = x.indexOf(' ').takeIf { it in 1..8 } ?: Character.charCount(cp)
                            x.substring(0, fin)
                        } else null
                    }
                    val cuerpo = if (emoji != null) sinVineta.removePrefix(emoji).trimStart() else sinVineta
                    val anotado = buildAnnotatedString {
                        var negrita = false
                        cuerpo.split("**").forEach { trozo ->
                            if (negrita) withStyle(SpanStyle(fontWeight = FontWeight.Black, textDecoration = if (emoji != null) androidx.compose.ui.text.style.TextDecoration.Underline else null)) { append(trozo) } else append(trozo)
                            negrita = !negrita
                        }
                    }
                    Row(Modifier.padding(vertical = if (emoji != null) 7.dp else 2.dp)) {
                        if (emoji != null) Text(emoji, fontSize = 20.sp, modifier = Modifier.padding(end = 10.dp))
                        else if (vineta) Text("•", fontSize = 16.sp, fontWeight = FontWeight.Black, color = esquema.primary, modifier = Modifier.padding(end = 8.dp))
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

/* Una foto de internet, bajada en segundo plano y reducida para no gastar memoria */
@Composable
fun FotoWeb(url: String, modifier: Modifier) {
    val foto by androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, url) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val c = URL(url).openConnection() as HttpURLConnection
                c.connectTimeout = 6000; c.readTimeout = 8000
                c.setRequestProperty("User-Agent", "Mozilla/5.0 (Android 14; Mobile; rv:132.0) Gecko/132.0 Firefox/132.0")
                val bytes = try { c.inputStream.use { it.readBytes() } } finally { c.disconnect() }
                val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
                var m = 1
                while (o.outWidth / (m * 2) >= 480) m *= 2
                android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, android.graphics.BitmapFactory.Options().apply { inSampleSize = m })?.asImageBitmap()
            }.getOrNull()
        }
    }
    val esquema = MaterialTheme.colorScheme
    Box(modifier.background(esquema.onSurface.copy(alpha = 0.07f))) {
        foto?.let { androidx.compose.foundation.Image(it, null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop) }
    }
}

/* Navegar por mí (como Arc): una página armada con fotos, las páginas que leyó, un título grande y una lista con emojis */
@Composable
fun PantallaNavegarPorMi(pregunta: String, onCerrar: () -> Unit) {
    var r by remember(pregunta) { mutableStateOf<Inteligencia.Respuesta?>(null) }
    var error by remember(pregunta) { mutableStateOf<String?>(null) }
    LaunchedEffect(pregunta) {
        runCatching { Inteligencia.navegarPorMi(pregunta) }.onSuccess { r = it; Vibra.doble() }.onFailure { error = it.message ?: "No se pudo" }
    }
    val esquema = MaterialTheme.colorScheme
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val desliza = rememberScrollState()
    val alcance = androidx.compose.runtime.rememberCoroutineScope()
    fun abrir(u: String) { onCerrar(); Navegador.nueva(false, u, escribir = false) }
    androidx.activity.compose.BackHandler { onCerrar() }
    Box(Modifier.fillMaxSize().background(esquema.background).clickable(interactionSource = null, indication = null) { }) {
        Column(Modifier.fillMaxSize().verticalScroll(desliza).windowInsetsPadding(WindowInsets.statusBars).padding(bottom = 110.dp)) {
            /* Tu búsqueda arriba, en una píldora */
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(23.dp)).background(esquema.onSurface.copy(alpha = 0.07f))
                        .clickable { onCerrar(); Navegador.nueva(false) }.padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    androidx.compose.material3.Icon(IC_BUSCAR, null, Modifier.size(18.dp), tint = esquema.onSurface.copy(alpha = 0.55f))
                    Text(pregunta, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = esquema.onSurface, maxLines = 1, modifier = Modifier.padding(start = 10.dp))
                }
                CirculoVidrio(IC_CERRAR, "Cerrar", null, Modifier.padding(start = 8.dp), tamano = 42.dp) { onCerrar() }
            }
            when {
                error != null -> Text(error!!, fontSize = 15.sp, color = esquema.error, modifier = Modifier.padding(22.dp))
                r == null -> Box(Modifier.fillMaxWidth().padding(top = 80.dp)) { PensandoIA("Buscando y leyendo por ti…") }
                else -> {
                    val res = r!!
                    /* Fotos de los sitios que leyó */
                    if (res.imagenes.isNotEmpty()) {
                        androidx.compose.foundation.lazy.LazyRow(
                            Modifier.padding(top = 16.dp),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)
                        ) {
                            items(res.imagenes.size) { i ->
                                FotoWeb(res.imagenes[i], Modifier.size(width = 210.dp, height = 140.dp).clip(RoundedCornerShape(18.dp)))
                            }
                        }
                    }
                    /* Leyó N páginas */
                    Row(Modifier.padding(start = 20.dp, top = 18.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Leyó ${res.leidas} páginas", fontSize = 14.sp, fontWeight = FontWeight.Black, color = esquema.onSurface.copy(alpha = 0.6f))
                        Row(Modifier.padding(start = 8.dp)) {
                            res.fuentes.take(5).forEach { f ->
                                IconoSitio(Iconos.de(ctx, f.url), f.url, f.titulo, 18.dp, Modifier.padding(end = 3.dp))
                            }
                        }
                    }
                    androidx.compose.foundation.lazy.LazyRow(
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)
                    ) {
                        items(res.fuentes.size) { i ->
                            val f = res.fuentes[i]
                            Column(
                                Modifier.size(width = 168.dp, height = 84.dp).clip(RoundedCornerShape(16.dp))
                                    .background(esquema.onSurface.copy(alpha = 0.06f)).clickable { abrir(f.url) }.padding(12.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconoSitio(Iconos.de(ctx, f.url), f.url, f.titulo, 16.dp)
                                    Text(hostDe(f.url).removePrefix("www."), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = esquema.onSurface.copy(alpha = 0.6f), maxLines = 1, modifier = Modifier.padding(start = 6.dp))
                                }
                                Text(f.titulo.ifBlank { hostDe(f.url) }, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, lineHeight = 17.sp, color = esquema.onSurface, maxLines = 2, modifier = Modifier.padding(top = 6.dp))
                            }
                        }
                    }
                    /* Título grande de color y la respuesta */
                    val lineas = res.texto.trim().lines()
                    val titulo = lineas.firstOrNull { it.trimStart().startsWith("# ") }?.trimStart()?.removePrefix("# ")?.replace("**", "")?.trim()
                    val cuerpo = if (titulo != null) lineas.filterNot { it.trimStart().startsWith("# ") && it.contains(titulo) }.joinToString("\n") else res.texto
                    Column(Modifier.padding(horizontal = 22.dp, vertical = 18.dp)) {
                        if (titulo != null) Text(titulo, fontSize = 30.sp, lineHeight = 35.sp, fontWeight = FontWeight.Black, color = esquema.primary, modifier = Modifier.padding(bottom = 10.dp))
                        TextoIA(cuerpo.trim()) { n -> res.fuentes.getOrNull(n - 1)?.let { abrir(it.url) } }
                        Text("Hecho con IA a partir de lo que dicen las páginas; revisa las fuentes si es importante.", fontSize = 11.5.sp, color = esquema.onSurface.copy(alpha = 0.45f), modifier = Modifier.padding(top = 24.dp))
                    }
                }
            }
        }
        /* La barrita de abajo: + para buscar otra cosa, ^ para volver arriba */
        Row(
            Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.navigationBars).padding(bottom = 16.dp),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(14.dp)
        ) {
            CirculoVidrio(IC_MAS, "Buscar otra cosa", null, tamano = 54.dp) { onCerrar(); Navegador.nueva(false) }
            CirculoVidrio(IC_FLECHA_ARRIBA, "Volver arriba", null, tamano = 54.dp) { alcance.launch { desliza.animateScrollTo(0) } }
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
