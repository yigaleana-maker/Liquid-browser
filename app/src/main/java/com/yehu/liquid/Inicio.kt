package com.yehu.liquid

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.animation.core.animateFloat
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/* Inicio: gotas de color de fondo, tus favoritos y los sitios que más visitas */
@Composable
fun PaginaInicio(p: Pestana, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val vf = Favoritos.version
    val vh = Historial.version
    val vi = Iconos.version
    val favoritos = remember(vf) { Favoritos.todos(ctx) }
    val frecuentes = remember(vh, vf) {
        val fav = favoritos.map { hostDe(it.url) }.toSet()
        Historial.frecuentes(ctx, 12).filter { hostDe(it.url) !in fav }.take(8)
    }
    var borrar by remember { mutableStateOf<Sitio?>(null) }
    val esquema = MaterialTheme.colorScheme

    Box(modifier.background(esquema.background)) {
        /* Solo el degradado se "graba": así todo lo de encima (búsqueda, favoritos) es cristal líquido que lo dobla */
        Box(Modifier.fillMaxSize().grabarFondoCristal()) { FondoGotas(p.privada) }
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 20.dp)
        ) {
            /* Como un buscador: el nombre al centro y la búsqueda grande, lista para escribir */
            Spacer(Modifier.height(96.dp))
            Text(
                if (p.privada) "Privado" else "Liquid",
                fontSize = 54.sp,
                fontWeight = FontWeight.Black,
                color = esquema.onBackground,
                lineHeight = 56.sp,
                letterSpacing = (-1.5).sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                if (p.privada) "Lo que visites aquí no se guarda" else "¿Qué quieres encontrar?",
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = esquema.onBackground.copy(alpha = 0.65f),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
            )
            Row(
                Modifier
                    .padding(top = 28.dp)
                    .fillMaxWidth()
                    .height(62.dp)
                    .elastico(RoundedCornerShape(31.dp), intensidad = 0.5f)
                    .tocable { Navegador.editando = true }
                    .vidrio(RoundedCornerShape(31.dp), null, sombra = 12.dp, radio = 31.dp, lente = true)
                    .padding(horizontal = 22.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(IC_BUSCAR, null, Modifier.size(22.dp), tint = esquema.onSurface.copy(alpha = 0.6f))
                Text(
                    "Busca o escribe una dirección",
                    fontSize = 17.sp, fontWeight = FontWeight.Bold,
                    color = esquema.onSurface.copy(alpha = 0.7f),
                    modifier = Modifier.padding(start = 12.dp)
                )
            }
            /* Llamar a Liquid: también acercando el teléfono al oído */
            if (!p.privada) {
                val ctxL = LocalContext.current
                Row(
                    Modifier.padding(top = 12.dp).align(Alignment.CenterHorizontally)
                        .elastico(RoundedCornerShape(20.dp), intensidad = 0.5f)
                        .tocable { (ctxL as? MainActivity)?.let { Llamada.empezar(it) } }
                        .vidrio(RoundedCornerShape(20.dp), null, sombra = 4.dp, radio = 20.dp, lente = true)
                        .padding(horizontal = 16.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("📞", fontSize = 14.sp)
                    Text("Llamar a Liquid", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = esquema.onSurface, modifier = Modifier.padding(start = 8.dp))
                }
            }
            if (!p.privada) AvisosActualizacion()

            if (!p.privada || favoritos.isNotEmpty()) {
                Titulo("Favoritos")
                if (favoritos.isEmpty()) {
                    Text(
                        "Abre un sitio y toca ⋯ y luego la estrella para tenerlo aquí.",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = esquema.onBackground.copy(alpha = 0.55f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .vidrio(RoundedCornerShape(22.dp), null, sombra = 0.dp, radio = 22.dp, lente = true)
                            .padding(18.dp)
                    )
                } else {
                    Cuadro(favoritos, vi, onLargo = { borrar = it }) { Navegador.abrir(p, it.url) }
                }
            }
            if (!p.privada && frecuentes.isNotEmpty()) {
                Titulo("Visitas frecuentes")
                Cuadro(frecuentes, vi, onLargo = null) { Navegador.abrir(p, it.url) }
            }
            Spacer(Modifier.height(ALTO_BARRA + 40.dp))
        }
    }

    borrar?.let { s ->
        AlertDialog(
            onDismissRequest = { borrar = null },
            title = { Text(s.titulo, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = { Text("¿Quitar de favoritos?") },
            confirmButton = {
                TextButton({
                    Favoritos.quitar(ctx, s.url)
                    borrar = null
                }) { Text("Quitar", fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton({ borrar = null }) { Text("Cancelar") } }
        )
    }
}

@Composable
private fun Titulo(t: String) {
    Text(
        t,
        fontSize = 20.sp,
        fontWeight = FontWeight.Black,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.padding(top = 30.dp, bottom = 12.dp)
    )
}

/* Cuadro de sitios, cuatro por fila */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Cuadro(sitios: List<Sitio>, versionIconos: Int, onLargo: ((Sitio) -> Unit)?, onClick: (Sitio) -> Unit) {
    val ctx = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        sitios.chunked(4).forEach { fila ->
            Row(Modifier.fillMaxWidth()) {
                fila.forEach { s ->
                    val icono = remember(s.url, versionIconos) { Iconos.de(ctx, s.url) }
                    Column(
                        Modifier
                            .weight(1f)
                            .combinedClickable(
                                onClick = { onClick(s) },
                                onLongClick = onLargo?.let { largo -> { largo(s) } }
                            ),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            Modifier
                                .size(64.dp)
                                .vidrio(RoundedCornerShape(20.dp), null, sombra = 6.dp, radio = 20.dp, lente = true),
                            contentAlignment = Alignment.Center
                        ) {
                            IconoSitio(icono, s.url, s.titulo, 34.dp)
                        }
                        Text(
                            s.titulo.ifBlank { hostDe(s.url) },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 6.dp, start = 4.dp, end = 4.dp)
                        )
                    }
                }
                repeat(4 - fila.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/* Degradado vivo: manchas de color grandes y suaves que flotan despacio y van cambiando de tono */
@Composable
fun FondoGotas(privada: Boolean) {
    val oscuro = LocalOscuro.current
    val ola = androidx.compose.animation.core.rememberInfiniteTransition(label = "gotas")
    val t by ola.animateFloat(0f, 1f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(24000, easing = androidx.compose.animation.core.LinearEasing)), label = "t")
    val colores = if (privada) listOf(Color(0xFF5B3FD0), Color(0xFF1E5AA8), Color(0xFF8A2E8E), Color(0xFF2E3A8A))
        else Espacios.paleta()
    val alfa = if (oscuro || privada) 0.42f else 0.62f
    androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
        val w = size.width; val h = size.height
        val a = t * 2f * Math.PI.toFloat()
        val puntos = listOf(
            Offset(w * (0.2f + 0.1f * kotlin.math.cos(a)), h * (0.18f + 0.06f * kotlin.math.sin(a))),
            Offset(w * (0.85f + 0.08f * kotlin.math.sin(a * 1.3f)), h * (0.32f + 0.08f * kotlin.math.cos(a))),
            Offset(w * (0.35f + 0.12f * kotlin.math.sin(a + 1f)), h * (0.82f + 0.05f * kotlin.math.cos(a * 0.7f))),
            Offset(w * (0.75f + 0.1f * kotlin.math.cos(a + 2f)), h * (0.62f + 0.07f * kotlin.math.sin(a + 0.5f)))
        )
        puntos.forEachIndexed { i, c ->
            /* El tono gira despacio entre los colores vecinos */
            val k = (t * 4f + i) % 4f
            val col = androidx.compose.ui.graphics.lerp(colores[k.toInt() % 4], colores[(k.toInt() + 1) % 4], k - k.toInt())
            val r = maxOf(w, h) * 0.55f
            drawCircle(Brush.radialGradient(listOf(col.copy(alpha = alfa), col.copy(alpha = 0f)), c, r), r, c)
        }
    }
}

/* (antes) */
private fun gotasViejas() {}
/* Manchas de color desenfocadas con los colores de tu fondo de pantalla: lo que el vidrio deja ver */
@Composable
private fun FondoGotasAntes(privada: Boolean) {
    val e = MaterialTheme.colorScheme
    val c1 = if (privada) Color(0xFF4B3AA8) else e.primary
    val c2 = if (privada) Color(0xFF1E5AA8) else e.tertiary
    val c3 = if (privada) Color(0xFF8A2E6E) else e.secondary
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .offset(x = (-60).dp, y = 40.dp)
                .size(300.dp)
                .background(Brush.radialGradient(listOf(c1.copy(alpha = 0.55f), Color.Transparent)))
        )
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .offset(x = 80.dp, y = 220.dp)
                .size(320.dp)
                .background(Brush.radialGradient(listOf(c2.copy(alpha = 0.45f), Color.Transparent)))
        )
        Box(
            Modifier
                .align(Alignment.BottomStart)
                .offset(x = 40.dp, y = 60.dp)
                .size(width = 360.dp, height = 300.dp)
                .background(Brush.radialGradient(listOf(c3.copy(alpha = 0.40f), Color.Transparent)))
        )
    }
}
