package com.yehu.liquid

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.InputStream
import java.util.concurrent.Executors

/* Una descarga en curso: lo que la pantalla y la notificación muestran mientras baja */
class Bajando(val id: Long, val nombre: String, val tipo: String, val url: String, val total: Long, val privada: Boolean) {
    var hechos by mutableLongStateOf(0L)
    var velocidad by mutableLongStateOf(0L)
    var cancelada by mutableStateOf(false)
    @Volatile var cuerpo: InputStream? = null
}

/* Las descargas corren en un servicio con notificación: siguen aunque cierres el navegador,
   muestran el avance (porcentaje, tamaño y velocidad), se pueden cancelar y al terminar ofrecen "Abrir" */
object Bajador {
    val activas = mutableStateMapOf<Long, Bajando>()
    private val hilos = Executors.newFixedThreadPool(3)
    private val principal = Handler(Looper.getMainLooper())
    const val CANAL = "descargas"
    const val CANCELAR = "com.yehu.liquid.CANCELAR_DESCARGA"

    fun empezar(ctx: Context, cuerpo: InputStream, nombre: String, tipo: String, url: String, total: Long, privada: Boolean) {
        val app = ctx.applicationContext
        val b = Bajando(System.currentTimeMillis(), nombre, tipo, url, total, privada).also { it.cuerpo = cuerpo }
        activas[b.id] = b
        canal(app)
        /* El servicio mantiene viva la descarga aunque salgas del navegador */
        val i = Intent(app, ServicioDescargas::class.java)
        runCatching { if (Build.VERSION.SDK_INT >= 26) app.startForegroundService(i) else app.startService(i) }
        hilos.execute { bajar(app, b) }
    }

    fun cancelar(id: Long) {
        val b = activas[id] ?: return
        b.cancelada = true
        runCatching { b.cuerpo?.close() }
    }

    private fun canal(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CANAL) == null) {
            nm.createNotificationChannel(NotificationChannel(CANAL, "Descargas", NotificationManager.IMPORTANCE_LOW).apply {
                description = "El avance de lo que descargas"
            })
        }
    }

    fun legible(b: Long): String = when {
        b >= 1_000_000_000L -> String.format(java.util.Locale.US, "%.1f GB", b / 1e9)
        b >= 1_000_000L -> String.format(java.util.Locale.US, "%.1f MB", b / 1e6)
        b >= 1_000L -> "${b / 1000} KB"
        else -> "$b B"
    }

    private fun bajar(ctx: Context, b: Bajando) {
        val r = ctx.contentResolver
        var destino: android.net.Uri? = null
        val ok = runCatching {
            val valores = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, b.nombre)
                put(MediaStore.Downloads.MIME_TYPE, b.tipo)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            /* Si ya existe uno con ese nombre, Android le agrega "(1)": nunca se pisa un archivo */
            val uri = r.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, valores) ?: error("sin destino")
            destino = uri
            val entrada = b.cuerpo ?: error("sin datos")
            r.openOutputStream(uri)?.use { salida ->
                val buf = ByteArray(64 * 1024)
                var ultimoAviso = 0L
                var marcaT = System.currentTimeMillis(); var marcaB = 0L
                var hechos = 0L
                while (true) {
                    if (b.cancelada) error("cancelada")
                    val n = entrada.read(buf)
                    if (n < 0) break
                    salida.write(buf, 0, n)
                    hechos += n
                    val ahora = System.currentTimeMillis()
                    if (ahora - ultimoAviso > 450) {
                        val dt = (ahora - marcaT).coerceAtLeast(1)
                        val vel = (hechos - marcaB) * 1000 / dt
                        marcaT = ahora; marcaB = hechos; ultimoAviso = ahora
                        val h = hechos
                        principal.post { b.hechos = h; b.velocidad = vel }
                        avisar(ctx, b, h, vel)
                    }
                }
                val h = hechos
                principal.post { b.hechos = h }
            } ?: error("sin salida")
            runCatching { entrada.close() }
            r.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
            uri
        }
        principal.post {
            activas.remove(b.id)
            ok.onSuccess { uri ->
                Descargas.agregar(ctx, Descarga(b.id, b.nombre, if (b.privada) "" else b.url, System.currentTimeMillis(), uri.toString(), b.tipo))
                terminado(ctx, b, uri)
            }.onFailure {
                destino?.let { u -> runCatching { r.delete(u, null, null) } }
                if (!b.cancelada) {
                    /* Queda en la lista como fallida, para reintentarla */
                    Descargas.agregar(ctx, Descarga(b.id, b.nombre, if (b.privada) "" else b.url, System.currentTimeMillis(), "", b.tipo, fallo = true))
                    Toast.makeText(ctx, "No se pudo descargar ${b.nombre}", Toast.LENGTH_SHORT).show()
                }
                ctx.getSystemService(NotificationManager::class.java).cancel(b.id.toInt())
            }
            if (activas.isEmpty()) ctx.stopService(Intent(ctx, ServicioDescargas::class.java))
        }
    }

    private fun avisar(ctx: Context, b: Bajando, hechos: Long, vel: Long) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val cancelar = PendingIntent.getService(
            ctx, b.id.toInt(), Intent(ctx, ServicioDescargas::class.java).setAction(CANCELAR).putExtra("id", b.id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val pct = if (b.total > 0) (hechos * 100 / b.total).toInt().coerceIn(0, 100) else 0
        val texto = (if (b.total > 0) "$pct% · ${legible(hechos)} de ${legible(b.total)}" else legible(hechos)) + " · ${legible(vel)}/s"
        val n = constructor(ctx)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(b.nombre)
            .setContentText(texto)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, pct, b.total <= 0)
            .addAction(Notification.Action.Builder(null, "Cancelar", cancelar).build())
            .build()
        runCatching { nm.notify(b.id.toInt(), n) }
    }

    private fun terminado(ctx: Context, b: Bajando, uri: android.net.Uri) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val abrir = PendingIntent.getActivity(
            ctx, b.id.toInt(),
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, b.tipo.ifEmpty { "*/*" }).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = constructor(ctx)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(b.nombre)
            .setContentText("Descargado · ${legible(b.hechos.coerceAtLeast(b.total))} · toca para abrir")
            .setContentIntent(abrir)
            .setAutoCancel(true)
            .addAction(Notification.Action.Builder(null, "Abrir", abrir).build())
            .build()
        runCatching { nm.notify(b.id.toInt(), n) }
        Toast.makeText(ctx, "Listo: ${b.nombre} está en Descargas", Toast.LENGTH_SHORT).show()
    }

    fun constructor(ctx: Context): Notification.Builder =
        if (Build.VERSION.SDK_INT >= 26) Notification.Builder(ctx, CANAL) else @Suppress("DEPRECATION") Notification.Builder(ctx)
}

/* El servicio que mantiene vivas las descargas; su propia notificación dice cuántas van */
class ServicioDescargas : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == Bajador.CANCELAR) {
            Bajador.cancelar(intent.getLongExtra("id", 0L))
            if (Bajador.activas.isEmpty()) stopSelf()
            return START_NOT_STICKY
        }
        val n = Bajador.constructor(this)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Descargando")
            .setContentText("Liquid Browser está descargando tus archivos")
            .setOngoing(true)
            .build()
        runCatching {
            if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            else startForeground(1, n)
        }
        return START_NOT_STICKY
    }
}
