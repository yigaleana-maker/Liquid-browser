package com.yehu.liquid

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/* La app: lo primero que corre, para anotar cualquier falla */
class LiquidApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Fallas.instalar(this)
    }
}

/* Reporte de fallas: si el navegador se cierra por un error, se guarda qué pasó (solo el error, la versión
   y el modelo del teléfono; nada de lo que visitas). Al volver a abrirlo te pregunta si quieres enviarlo. */
object Fallas {
    private fun archivo(ctx: Context) = File(ctx.filesDir, "falla.txt")
    private const val CORREO = "yg4apps@gmail.com"

    private fun encabezado(ctx: Context): String {
        val version = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "?"
        return "Liquid Browser $version · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · ${Build.MANUFACTURER} ${Build.MODEL}\n"
    }

    fun instalar(ctx: Context) {
        val app = ctx.applicationContext
        val anterior = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { hilo, e ->
            runCatching {
                archivo(app).writeText(
                    encabezado(app) + SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date()) + " · hilo ${hilo.name}\n\n" +
                        android.util.Log.getStackTraceString(e).take(12000)
                )
            }
            anterior?.uncaughtException(hilo, e)
        }
        revisarSalidas(app)
    }

    /* Android 11+: las fallas nativas (del motor) o cuando se congela no pasan por el manejador; Android las anota */
    private fun revisarSalidas(app: Context) {
        if (Build.VERSION.SDK_INT < 30) return
        runCatching {
            val prefs = app.getSharedPreferences("liquid_fallas", Context.MODE_PRIVATE)
            val am = app.getSystemService(android.app.ActivityManager::class.java) ?: return
            val salidas = am.getHistoricalProcessExitReasons(app.packageName, 0, 5)
            val visto = prefs.getLong("ultima_salida", -1L)
            val nueva = salidas.maxOfOrNull { it.timestamp } ?: return
            prefs.edit().putLong("ultima_salida", nueva).apply()
            if (visto < 0) return
            val falla = salidas.filter { it.timestamp > visto }.firstOrNull {
                it.reason == android.app.ApplicationExitInfo.REASON_CRASH_NATIVE || it.reason == android.app.ApplicationExitInfo.REASON_ANR
            } ?: return
            if (archivo(app).exists()) return
            val tipo = if (falla.reason == android.app.ApplicationExitInfo.REASON_ANR) "se congeló (ANR)" else "falla nativa (motor/sistema)"
            archivo(app).writeText(
                encabezado(app) + SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(falla.timestamp)) + " · $tipo\n" + (falla.description ?: "")
            )
        }
    }

    fun pendiente(ctx: Context): String? = archivo(ctx).takeIf { it.exists() }?.readText()
    fun olvidar(ctx: Context) { archivo(ctx).delete() }

    fun enviar(ctx: Context, reporte: String) {
        val asunto = "Reporte de falla de Liquid Browser"
        val cuerpo = "Liquid Browser se cerró por un error. Este es el reporte:\n\n$reporte"
        val correo = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"))
            .putExtra(Intent.EXTRA_EMAIL, arrayOf(CORREO))
            .putExtra(Intent.EXTRA_SUBJECT, asunto)
            .putExtra(Intent.EXTRA_TEXT, cuerpo)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { ctx.startActivity(correo) }.onFailure {
            val i = Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_EMAIL, arrayOf(CORREO))
                .putExtra(Intent.EXTRA_SUBJECT, asunto)
                .putExtra(Intent.EXTRA_TEXT, cuerpo)
            ctx.startActivity(Intent.createChooser(i, "Enviar reporte").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}

@Composable
fun AvisoFalla() {
    val ctx = LocalContext.current
    var reporte by remember { mutableStateOf(Fallas.pendiente(ctx)) }
    val r = reporte ?: return
    AlertDialog(
        onDismissRequest = { Fallas.olvidar(ctx); reporte = null },
        title = { Text("Liquid tuvo un problema", fontWeight = FontWeight.Black) },
        text = { Text("La última vez se cerró por un error. Si envías el reporte se puede encontrar y arreglar. No incluye lo que visitas: solo qué falló, la versión y el modelo de tu teléfono.") },
        confirmButton = { TextButton(onClick = { Fallas.enviar(ctx, r); Fallas.olvidar(ctx); reporte = null }) { Text("Enviar reporte", fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = { Fallas.olvidar(ctx); reporte = null }) { Text("Ahora no") } }
    )
}

/* Actualizaciones dentro del navegador: cada versión se publica en Releases de su repositorio (público);
   al abrirlo revisa si hay una más nueva y aparece un aviso en Inicio. Se instala encima, sin perder nada. */
object Actualizador {
    private const val REPO = "yigaleana-maker/Liquid-browser"

    data class Nueva(val codigo: Long, val nombre: String, val url: String, val notas: String)
    data class Novedades(val version: String, val notas: String)

    var disponible by mutableStateOf<Nueva?>(null)
    var novedades by mutableStateOf<Novedades?>(null)
    var progreso by mutableStateOf(-1f)
    private var lista: File? = null
    private val alcance = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.Main)

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("actualizaciones", Context.MODE_PRIVATE)
    private fun limpiar(n: String) = n.replace(Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL), "").trim()

    fun codigoActual(ctx: Context): Long = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).longVersionCode }.getOrDefault(0L)

    private fun pedir(url: String): JSONObject? = runCatching {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 8000
        c.setRequestProperty("Accept", "application/vnd.github+json")
        if (c.responseCode == 200) JSONObject(c.inputStream.bufferedReader().readText()) else null
    }.getOrNull()

    fun revisarTodo(ctx: Context) {
        val app = ctx.applicationContext
        alcance.launch {
            revisarNovedades(app)
            disponible = withContext(Dispatchers.IO) {
                val j = pedir("https://api.github.com/repos/$REPO/releases/latest") ?: return@withContext null
                val codigo = j.optString("tag_name").removePrefix("v").toLongOrNull() ?: return@withContext null
                val activos = j.optJSONArray("assets") ?: return@withContext null
                var url = ""
                for (i in 0 until activos.length()) {
                    val a = activos.getJSONObject(i)
                    if (a.optString("name").endsWith(".apk")) url = a.optString("browser_download_url")
                }
                if (url.isEmpty() || codigo <= codigoActual(app)) null
                else Nueva(codigo, j.optString("name").ifBlank { "Liquid Browser" }, url, limpiar(j.optString("body")))
            }
        }
    }

    private suspend fun revisarNovedades(ctx: Context) {
        val actual = codigoActual(ctx)
        val vista = prefs(ctx).getLong("vista", 0L)
        val info = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0) }.getOrNull() ?: return
        val actualizada = if (vista == 0L) info.lastUpdateTime - info.firstInstallTime > 60_000L else actual > vista
        if (!actualizada) { prefs(ctx).edit().putLong("vista", actual).apply(); return }
        val notas = withContext(Dispatchers.IO) { pedir("https://api.github.com/repos/$REPO/releases/tags/v$actual")?.optString("body").orEmpty() }
        novedades = Novedades(info.versionName ?: "", limpiar(notas).ifBlank { "Mejoras y arreglos." })
    }

    fun novedadesVistas(ctx: Context) {
        prefs(ctx).edit().putLong("vista", codigoActual(ctx)).apply()
        novedades = null
    }

    fun empezar(ctx: Context) {
        if (progreso >= 0f) return
        val app = ctx.applicationContext
        val n = disponible ?: return
        if (Build.VERSION.SDK_INT >= 26 && !app.packageManager.canRequestPackageInstalls()) {
            Toast.makeText(app, "Permite que Liquid instale la actualización y vuelve a tocar Actualizar", Toast.LENGTH_LONG).show()
            app.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${app.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
        alcance.launch {
            val apk = lista?.takeIf { it.exists() && it.name == "liquid-${n.codigo}.apk" } ?: try {
                progreso = 0f
                withContext(Dispatchers.IO) { descargar(app, n) }
            } finally { progreso = -1f }
            if (apk == null) {
                Toast.makeText(app, "No se pudo descargar. Revisa tu conexión e inténtalo otra vez.", Toast.LENGTH_LONG).show()
                return@launch
            }
            lista = apk
            val uri = FileProvider.getUriForFile(app, "com.yehu.liquid.archivos", apk)
            app.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    private fun descargar(ctx: Context, n: Nueva): File? = runCatching {
        val dir = File(ctx.cacheDir, "actualizacion").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val destino = File(dir, "liquid-${n.codigo}.apk")
        val parcial = File(dir, "liquid-${n.codigo}.part")
        var url = URL(n.url)
        var c: HttpURLConnection
        var saltos = 0
        while (true) {
            c = url.openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.connectTimeout = 15000; c.readTimeout = 30000
            val r = c.responseCode
            if (r in 300..399 && saltos < 5) { url = URL(url, c.getHeaderField("Location")); saltos++; continue }
            if (r != 200) return null
            break
        }
        val largo = c.contentLengthLong
        var leido = 0L
        c.inputStream.use { ent ->
            parcial.outputStream().use { sal ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val k = ent.read(buf); if (k < 0) break
                    sal.write(buf, 0, k); leido += k
                    if (largo > 0) progreso = (leido.toFloat() / largo).coerceIn(0f, 1f)
                }
            }
        }
        if (largo > 0 && leido != largo) { parcial.delete(); return null }
        if (!parcial.renameTo(destino)) return null
        destino
    }.getOrNull()
}

/* En Inicio: el aviso de versión nueva y, después de actualizar, "Qué hay de nuevo" */
@Composable
fun AvisosActualizacion() {
    val ctx = LocalContext.current
    val esquema = MaterialTheme.colorScheme
    Actualizador.novedades?.let { n ->
        Column(Modifier.padding(top = 18.dp).fillMaxWidth().vidrio(RoundedCornerShape(22.dp), null, sombra = 0.dp, radio = 22.dp, lente = true).padding(18.dp)) {
            Text("✨ Qué hay de nuevo", fontSize = 18.sp, fontWeight = FontWeight.Black, color = esquema.onBackground)
            Text("Liquid ${n.version}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = esquema.primary, modifier = Modifier.padding(top = 2.dp))
            Text(n.notas.lines().filter { it.isNotBlank() }.take(8).joinToString("\n"), fontSize = 14.sp, color = esquema.onBackground.copy(alpha = 0.75f), modifier = Modifier.padding(top = 8.dp))
            TextButton(onClick = { Actualizador.novedadesVistas(ctx) }, modifier = Modifier.padding(top = 4.dp)) { Text("Entendido", fontWeight = FontWeight.Bold) }
        }
    }
    Actualizador.disponible?.let { n ->
        Column(Modifier.padding(top = 18.dp).fillMaxWidth().vidrio(RoundedCornerShape(22.dp), null, sombra = 0.dp, radio = 22.dp, lente = true).padding(18.dp)) {
            Text("Versión nueva", fontSize = 18.sp, fontWeight = FontWeight.Black, color = esquema.onBackground)
            Text("${n.nombre} está lista. Se instala encima: tus pestañas, favoritos e historial se quedan.", fontSize = 14.sp, color = esquema.onBackground.copy(alpha = 0.75f), modifier = Modifier.padding(top = 6.dp))
            if (n.notas.isNotBlank()) Text(n.notas.lines().filter { it.isNotBlank() }.take(6).joinToString("\n"), fontSize = 13.5.sp, color = esquema.onBackground.copy(alpha = 0.6f), modifier = Modifier.padding(top = 8.dp))
            val p = Actualizador.progreso
            if (p >= 0f) LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
            TextButton(onClick = { Actualizador.empezar(ctx) }, enabled = p < 0f, modifier = Modifier.padding(top = 4.dp)) {
                Text(if (p >= 0f) "Descargando ${(p * 100).toInt()}%" else "Actualizar", fontWeight = FontWeight.Bold)
            }
        }
    }
}
