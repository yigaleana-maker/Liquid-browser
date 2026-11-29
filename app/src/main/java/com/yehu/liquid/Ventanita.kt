package com.yehu.liquid

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.GeckoView

/* La ventanita: una página flotante de cristal.
   - Vistazo: mantén presionado un enlace → "Vistazo" y lo ves sin salir de tu página.
   - Ventanita rápida (como Little Arc): los enlaces que abres desde otras apps llegan aquí; si te interesa,
     "Abrir en Liquid" lo vuelve pestaña; si no, la cierras y regresas a la otra app. */
object Ventana {
    var url by mutableStateOf<String?>(null)
        private set
    var externa by mutableStateOf(false)
        private set

    fun abrir(u: String, deOtraApp: Boolean) { externa = deOtraApp; url = u }
    fun cerrar() { url = null }
}

@Composable
fun Ventanita(url: String, externa: Boolean, onCerrar: () -> Unit) {
    val ctx = LocalContext.current
    val esquema = MaterialTheme.colorScheme
    var actual by remember(url) { mutableStateOf(url) }
    var titulo by remember(url) { mutableStateOf("") }
    var progreso by remember(url) { mutableIntStateOf(5) }
    val sesion = remember(url) {
        GeckoSession(GeckoSessionSettings.Builder().useTrackingProtection(true).build()).also { s ->
            s.progressDelegate = object : GeckoSession.ProgressDelegate {
                override fun onProgressChange(session: GeckoSession, progress: Int) { progreso = progress }
            }
            s.contentDelegate = object : GeckoSession.ContentDelegate {
                override fun onTitleChange(session: GeckoSession, title: String?) { titulo = title.orEmpty() }
            }
            s.navigationDelegate = object : GeckoSession.NavigationDelegate {
                override fun onLocationChange(session: GeckoSession, url: String?, perms: MutableList<GeckoSession.PermissionDelegate.ContentPermission>, hasUserGesture: Boolean) {
                    if (url != null) actual = url
                }
            }
            s.open(Motor.de(ctx))
            s.loadUri(url)
        }
    }
    DisposableEffect(sesion) { onDispose { runCatching { sesion.close() } } }

    /* Entra creciendo desde abajo con resorte */
    val entrada = remember(url) { Animatable(0f) }
    LaunchedEffect(url) { entrada.animateTo(1f, spring(dampingRatio = 0.78f, stiffness = 380f)) }

    fun aPestana() {
        val u = actual
        onCerrar()
        Navegador.verPestanas = false
        Navegador.nueva(false, u, escribir = false)
    }

    androidx.activity.compose.BackHandler { onCerrar() }
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f * entrada.value))
            .clickable(interactionSource = null, indication = null) { onCerrar() }
    ) {
        Column(
            Modifier
                .align(Alignment.Center)
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 14.dp, vertical = 18.dp)
                .fillMaxWidth()
                .fillMaxHeight()
                .graphicsLayer {
                    val e = 0.86f + 0.14f * entrada.value
                    scaleX = e; scaleY = e
                    translationY = (1f - entrada.value) * 120.dp.toPx()
                    alpha = entrada.value
                }
                .clickable(interactionSource = null, indication = null) { }
                .vidrio(RoundedCornerShape(30.dp), null, sombra = 24.dp, radio = 30.dp)
        ) {
            Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 8.dp, top = 10.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(titulo.ifBlank { hostDe(actual) }, fontSize = 15.sp, fontWeight = FontWeight.Black, color = esquema.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(hostDe(actual), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = esquema.onSurface.copy(alpha = 0.6f), maxLines = 1)
                }
                Text(
                    if (externa) "Abrir en Liquid" else "Abrir en pestaña",
                    fontSize = 13.5.sp, fontWeight = FontWeight.Black, color = esquema.onPrimary,
                    modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(esquema.primary).clickable { aPestana() }.padding(horizontal = 14.dp, vertical = 8.dp)
                )
                CirculoVidrio(IC_CERRAR, "Cerrar", null, tamano = 40.dp, modifier = Modifier.padding(start = 6.dp)) { onCerrar() }
            }
            Box(Modifier.fillMaxWidth().height(3.dp)) {
                if (progreso in 1..99) Box(Modifier.fillMaxHeight().fillMaxWidth(progreso / 100f).background(esquema.primary))
            }
            AndroidView(
                factory = { c -> GeckoView(c).also { it.setSession(sesion) } },
                onRelease = { it.releaseSession() },
                modifier = Modifier.fillMaxWidth().weight(1f).padding(start = 6.dp, end = 6.dp, bottom = 6.dp).clip(RoundedCornerShape(24.dp))
            )
        }
    }
}
