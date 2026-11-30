package com.yehu.liquid

import android.app.AlertDialog
import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Environment
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import android.webkit.URLUtil
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import java.util.concurrent.Executors
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSession.PromptDelegate.FilePrompt
import org.mozilla.geckoview.GeckoSession.PromptDelegate.PromptResponse
import org.mozilla.geckoview.WebResponse

class MainActivity : ComponentActivity(), Anfitrion {

    private var esperandoArchivos: Pair<FilePrompt, GeckoResult<PromptResponse>>? = null
    private val elegir = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val (prompt, resultado) = esperandoArchivos ?: return@registerForActivityResult
        esperandoArchivos = null
        val datos = r.data
        val uris = buildList {
            datos?.clipData?.let { c -> for (i in 0 until c.itemCount) add(c.getItemAt(i).uri) }
            if (isEmpty()) datos?.data?.let { add(it) }
        }
        resultado.complete(
            when {
                r.resultCode != RESULT_OK || uris.isEmpty() -> prompt.dismiss()
                prompt.type == FilePrompt.Type.MULTIPLE -> prompt.confirm(this, uris.toTypedArray())
                else -> prompt.confirm(this, uris.first())
            }
        )
    }
    private val hilos = Executors.newSingleThreadExecutor()
    private val principal = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        Navegador.iniciar(this, this)
        abrirIntent(intent)

        /* ¿Hay versión nueva? ¿Se acaba de actualizar? */
        Actualizador.revisarTodo(this)
        Preferencias.cargar(this)
        Vibra.iniciar(this)
        FondoFoto.iniciar(this)
        Atajos.iniciar(this)
        BloqueoPrivadas.iniciar(this)
        setContent {
            val p = Navegador.actual
            /* Las pestañas privadas se ven en oscuro, para que siempre sepas dónde estás */
            val privado = (p?.privada == true && !Navegador.verPestanas) || (Navegador.verPestanas && Navegador.cuadriculaPrivada)
            val sistema = isSystemInDarkTheme()
            val oscuro = privado || when (Apariencia.tema) {
                Tema.AUTO -> sistema
                Tema.CLARO -> false
                Tema.OSCURO -> true
            }
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !oscuro
                    isAppearanceLightNavigationBars = !oscuro
                }
            }
            /* Oscurecer las páginas según lo elegido en Ajustes (y el tema, si es "Con el tema oscuro") */
            val temaOscuro = when (Apariencia.tema) { Tema.AUTO -> sistema; Tema.CLARO -> false; Tema.OSCURO -> true }
            androidx.compose.runtime.LaunchedEffect(temaOscuro, Preferencias.oscurecer, Preferencias.oscurecerElegido) {
                if (Preferencias.oscurecerElegido) Extensiones.oscurecedor.ponerActiva(
                    when (Preferencias.oscurecer) { Oscurecer.NUNCA -> false; Oscurecer.SIEMPRE -> true; Oscurecer.CON_TEMA -> temaOscuro }
                )
            }
            TemaLiquid(oscuroForzado = oscuro) {
                App()
            }
        }
    }

    @Composable
    private fun App() {
        val p = Navegador.actual
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            if (p != null) PantallaNavegador(p)

            AnimatedVisibility(
                Navegador.verPestanas,
                enter = fadeIn(tween(220)) + scaleIn(tween(260), initialScale = 1.08f),
                exit = fadeOut(tween(200)) + scaleOut(tween(220), targetScale = 1.08f)
            ) {
                CuadriculaPestanas()
            }
            AnimatedVisibility(
                Navegador.lista != null,
                enter = slideInVertically(tween(280)) { it / 3 } + fadeIn(tween(200)),
                exit = slideOutVertically(tween(240)) { it / 3 } + fadeOut(tween(180))
            ) {
                Navegador.lista?.let { PantallaLista(it) }
            }
            AnimatedVisibility(Navegador.menuAbierto && p != null, enter = fadeIn(tween(150)), exit = fadeOut(tween(150))) {
                p?.let { MenuNavegador(it) }
            }
            if (Navegador.editando && p != null) TemaLiquid(oscuroForzado = true) { EditorDireccion(p) }
            AvisoFalla()
            if (Navegador.verGuia) GuiaUso { Navegador.verGuia = false }
            if (Navegador.verAjustes) PantallaAjustes { Navegador.verAjustes = false }
            if (Navegador.verCerradas) DialogoCerradas { Navegador.verCerradas = false }
            if (Navegador.personalizando && p != null && !p.enInicio) DialogoPersonalizar(p) { Navegador.personalizando = false }
            /* La IA: resumen de la página y "navegar por mí" */
            PedidoIA.resumen?.let { u -> HojaResumen(u) { PedidoIA.resumen = null } }
            if (LeerDespues.verLista) PantallaLeerDespues { LeerDespues.verLista = false }
            LeerDespues.leyendo?.let { g -> LectorGuardado(g) { LeerDespues.leyendo = null } }
            /* La ventanita (vistazo o enlace de otra app) */
            Ventana.url?.let { u ->
                val externa = Ventana.externa
                Ventanita(u, externa) {
                    Ventana.cerrar()
                    /* Si vino de otra app, al cerrarla regresas a esa app */
                    if (externa) moveTaskToBack(true)
                }
            }
            AvisoPestanaCerrada(Modifier.align(androidx.compose.ui.Alignment.BottomCenter))
            /* Pestañas privadas con huella: tapa todo hasta que te reconozca */
            if (BloqueoPrivadas.tapando) CandadoPrivadas()
        }

        /* Video a pantalla completa: sin barras del sistema */
        if (Navegador.pantallaCompleta) {
            DisposableEffect(Unit) {
                val c = WindowCompat.getInsetsController(window, window.decorView)
                c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                c.hide(WindowInsetsCompat.Type.systemBars())
                onDispose { c.show(WindowInsetsCompat.Type.systemBars()) }
            }
        }

        BackHandler { alAtras() }
    }

    /* Atrás: cierra lo que esté encima; si no hay nada, la página anterior */
    private fun alAtras() {
        when {
            Navegador.pantallaCompleta -> Navegador.salirDePantallaCompleta()
            Navegador.verAjustes -> Navegador.verAjustes = false
            Navegador.verGuia -> Navegador.verGuia = false
            Navegador.menuAbierto -> Navegador.menuAbierto = false
            Navegador.editando -> Navegador.editando = false
            Navegador.lista != null -> Navegador.lista = null
            Navegador.buscandoEnPagina -> Navegador.terminarBusqueda()
            Navegador.verPestanas -> Navegador.verPestanas = false
            Navegador.atras() -> Unit
            else -> moveTaskToBack(true)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        abrirIntent(intent)
    }

    /* Enlaces de otras apps, búsquedas y texto compartido: se abren en una pestaña nueva */
    private fun abrirIntent(i: Intent?) {
        i ?: return
        /* Desde el widget: buscar o llamar */
        when (i.action) {
            "com.yehu.liquid.BUSCAR" -> { i.action = Intent.ACTION_MAIN; Navegador.verPestanas = false; Navegador.nueva(false); return }
        }
        val texto = when (i.action) {
            Intent.ACTION_VIEW -> i.dataString
            Intent.ACTION_WEB_SEARCH -> i.getStringExtra(SearchManager.QUERY)
            Intent.ACTION_SEND -> i.getStringExtra(Intent.EXTRA_TEXT)?.let { t ->
                /* Si el texto compartido trae un enlace, se abre el enlace */
                Regex("https?://\\S+").find(t)?.value ?: t
            }
            else -> null
        }
        if (texto.isNullOrBlank()) return
        vieneDeFuera = i.action == Intent.ACTION_VIEW
        i.action = Intent.ACTION_MAIN
        Navegador.verPestanas = false
        Navegador.lista = null
        Navegador.editando = false
        /* Enlaces de otras apps: en la ventanita rápida (si está prendida en Ajustes) */
        if (i.action == Intent.ACTION_MAIN && Preferencias.ventanita && texto.startsWith("http") && vieneDeFuera) {
            vieneDeFuera = false
            Ventana.abrir(texto, true)
            return
        }
        val p = Navegador.actual
        if (p != null && p.enInicio && !p.privada) Navegador.abrir(p, texto) else Navegador.nueva(false, texto)
    }
    private var vieneDeFuera = false

    override fun elegirArchivos(prompt: FilePrompt, resultado: GeckoResult<PromptResponse>) {
        esperandoArchivos?.let { (pr, r) -> r.complete(pr.dismiss()) }
        esperandoArchivos = prompt to resultado
        val tipos = prompt.mimeTypes?.filter { it.isNotBlank() }.orEmpty()
        val i = Intent(Intent.ACTION_GET_CONTENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType(if (tipos.size == 1) tipos[0] else "*/*")
        if (tipos.size > 1) i.putExtra(Intent.EXTRA_MIME_TYPES, tipos.toTypedArray())
        if (prompt.type == FilePrompt.Type.MULTIPLE) i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        try {
            elegir.launch(Intent.createChooser(i, null))
        } catch (e: ActivityNotFoundException) {
            esperandoArchivos = null
            resultado.complete(prompt.dismiss())
        }
    }

    /* Video en ventanita: si sales del navegador con un video a pantalla completa, sigue en una ventanita */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Navegador.pantallaCompleta && Build.VERSION.SDK_INT >= 26) {
            runCatching {
                enterPictureInPictureMode(
                    android.app.PictureInPictureParams.Builder().setAspectRatio(android.util.Rational(16, 9)).build()
                )
            }
        }
    }

    /* Las descargas se guardan en la carpeta Descargas del teléfono */
    override fun descargar(respuesta: WebResponse, privada: Boolean) {
        val cuerpo = respuesta.body
        if (cuerpo == null) {
            Toast.makeText(this, "No se pudo descargar", Toast.LENGTH_SHORT).show()
            return
        }
        val encabezados = respuesta.headers.mapKeys { it.key.lowercase() }
        val tipoServidor = encabezados["content-type"]?.substringBefore(';')?.trim()
        val nombre = URLUtil.guessFileName(respuesta.uri, encabezados["content-disposition"], tipoServidor)
        val tipo = tipoServidor?.takeIf { it != "application/octet-stream" }
            ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(nombre.substringAfterLast('.', "").lowercase())
            ?: "application/octet-stream"
        /* Para ver el avance en la notificación (Android 13+ pide permiso una vez) */
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 41)
        }
        val total = encabezados["content-length"]?.toLongOrNull() ?: -1L
        Toast.makeText(this, "Descargando $nombre", Toast.LENGTH_SHORT).show()
        Bajador.empezar(this, cuerpo, nombre, tipo, respuesta.uri, total, privada)
    }

    /* Mantener presionado un enlace o una imagen */
    override fun menuContextual(p: Pestana, elemento: GeckoSession.ContentDelegate.ContextElement) {
        val enlace = elemento.linkUri
        val imagen = elemento.srcUri?.takeIf { elemento.type == GeckoSession.ContentDelegate.ContextElement.TYPE_IMAGE }
        val opciones = ArrayList<Pair<String, () -> Unit>>()
        if (enlace != null) {
            if (!p.privada) opciones += "Vistazo (sin salir de aquí)" to { Ventana.abrir(enlace, false) }
            opciones += "Abrir en pestaña nueva" to { abrirAlLado(enlace, p.privada) }
            if (!p.privada) opciones += "Abrir en pestaña privada" to { abrirAlLado(enlace, true) }
            opciones += "Copiar enlace" to { copiar(enlace) }
            opciones += "Compartir enlace" to { compartir(enlace) }
        }
        if (imagen != null) {
            opciones += "Abrir imagen en pestaña nueva" to { abrirAlLado(imagen, p.privada) }
            opciones += "Copiar dirección de la imagen" to { copiar(imagen) }
            opciones += "Compartir imagen" to { compartir(imagen) }
        }
        if (opciones.isEmpty()) return
        AlertDialog.Builder(this)
            .setTitle(enlace ?: imagen)
            .setItems(opciones.map { it.first }.toTypedArray()) { _, i -> opciones[i].second() }
            .show()
    }

    /* Una pestaña nueva en segundo plano (si es del mismo tipo), al lado de la actual */
    private fun abrirAlLado(url: String, privada: Boolean) {
        val actual = Navegador.actual
        val nueva = Navegador.nueva(privada, url)
        nueva.volverAInicio = false
        if (actual != null && privada == actual.privada) {
            Navegador.seleccionar(actual)
            Toast.makeText(this, "Se abrió en una pestaña nueva", Toast.LENGTH_SHORT).show()
        }
    }

    private fun copiar(t: String) {
        (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Enlace", t))
    }

    private fun compartir(t: String) {
        startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, t), null))
    }

    override fun abrirFuera(intent: Intent): Boolean = try {
        startActivity(intent)
        true
    } catch (e: ActivityNotFoundException) {
        false
    } catch (e: SecurityException) {
        false
    }

    override fun onPause() {
        super.onPause()
        Navegador.guardar()
    }

    override fun onStop() {
        super.onStop()
        BloqueoPrivadas.alSalir()
    }

    override fun onDestroy() {
        /* "Borrar al salir": historial, cookies y caché */
        if (isFinishing && Preferencias.borrarAlSalir) {
            Historial.borrarTodo(this)
            runCatching { Motor.de(this).storageController.clearData(org.mozilla.geckoview.StorageController.ClearFlags.ALL) }
        }
        Navegador.soltar(this)
        super.onDestroy()
    }

    /* Permisos de Android que pide Firefox (ubicación, cámara, micrófono) */
    private val pendientes = HashMap<Int, (Boolean) -> Unit>()
    private var siguientePedido = 100
    fun pedirPermisos(permisos: Array<String>, alTerminar: (Boolean) -> Unit) {
        val faltan = permisos.filter { checkSelfPermission(it) != android.content.pm.PackageManager.PERMISSION_GRANTED }
        if (faltan.isEmpty()) { alTerminar(true); return }
        val codigo = siguientePedido++
        pendientes[codigo] = alTerminar
        requestPermissions(faltan.toTypedArray(), codigo)
    }

    @Deprecated("Deprecated in Java")
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        pendientes.remove(requestCode)?.invoke(grantResults.isNotEmpty() && grantResults.all { it == android.content.pm.PackageManager.PERMISSION_GRANTED })
    }
}
