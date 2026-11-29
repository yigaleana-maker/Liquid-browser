package com.yehu.liquid

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

/* Vidrio líquido: lo de atrás se ve desenfocado (Android 12+), con un tinte suave y un borde de luz.
   Sin HazeState (encima de una página web) es un vidrio esmerilado casi opaco. */
@Composable
fun Modifier.vidrio(forma: Shape, haze: HazeState?, tinte: Color? = null, sombra: Dp = 10.dp, radio: Dp = 26.dp, lente: Boolean = false): Modifier {
    /* El toque abomba el vidrio donde pones el dedo */
    val toque = rememberToqueCristal()
    val oscuro = LocalOscuro.current
    val base = tinte ?: if (oscuro) Color(0xFF2A2B31) else Color.White
    val borde = Brush.verticalGradient(
        0f to Color.White.copy(alpha = if (oscuro) 0.18f else 0.55f),
        0.5f to Color.White.copy(alpha = if (oscuro) 0.04f else 0.14f),
        1f to Color.White.copy(alpha = if (oscuro) 0.02f else 0.08f)
    )
    val fondo = MaterialTheme.colorScheme.background
    var m = this
    if (sombra > 0.dp) {
        m = m.shadow(
            sombra, forma, clip = false,
            ambientColor = Color.Black.copy(alpha = 0.10f),
            spotColor = Color.Black.copy(alpha = if (oscuro) 0.5f else 0.16f)
        )
    }
    m = m.toqueCristal(toque, 0.03f).clip(forma)
    /* Cristal líquido de verdad (Android 13+): dobla lo de atrás en las orillas, separa un poco los colores
       como prisma y brilla en el borde siguiendo la inclinación del teléfono */
    /* Solo lo que flota FUERA de lo grabado (la barra de abajo) puede usar la lente: un vidrio dentro de lo
       grabado se copiaría a sí mismo */
    val conLente = lente && Build.VERSION.SDK_INT >= 33 && FondoCristal.actual != null
    if (conLente) {
        /* Igual que el vidrio de WhyType: lente que dobla fuerte en la orilla, tinte en degradado,
           el reflejo de arriba como vidrio grueso y un borde de luz marcado */
        m = m.fondoCristal(radio, fondo, Color.Transparent, base.copy(alpha = 0.94f), banda = 18.dp, toque = toque, difuminado = 5.dp)
        val fuerte = tinte != null
        m = m.background(
            Brush.verticalGradient(
                if (oscuro) listOf(Color(0xFF4A443D).copy(alpha = if (fuerte) 0.55f else 0.30f), Color(0xFF2E2A25).copy(alpha = if (fuerte) 0.45f else 0.16f))
                else listOf((tinte ?: Color.White).copy(alpha = if (fuerte) 0.55f else 0.30f), (tinte ?: Color(0xFFF2ECE0)).copy(alpha = if (fuerte) 0.45f else 0.12f))
            )
        )
        m = m.drawBehind {
            val r = radio.toPx().coerceAtMost(size.minDimension / 2f)
            val margen = 8.dp.toPx().coerceAtMost(size.width / 4f)
            drawRoundRect(
                Brush.verticalGradient(
                    0f to Color.White.copy(alpha = if (oscuro) 0.12f else 0.28f), 0.32f to Color.Transparent,
                    startY = 3.dp.toPx(), endY = size.height
                ),
                topLeft = androidx.compose.ui.geometry.Offset(margen, 3.dp.toPx()),
                size = androidx.compose.ui.geometry.Size(size.width - margen * 2, size.height - 3.dp.toPx()),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius((r - 3.dp.toPx()).coerceAtLeast(0f))
            )
        }
        /* Un hilo de luz fino: se nota arriba y se desvanece hacia abajo, sin marcar un contorno */
        val bordeLente = Brush.verticalGradient(
            0f to Color.White.copy(alpha = if (oscuro) 0.26f else 0.55f),
            0.45f to Color.White.copy(alpha = if (oscuro) 0.06f else 0.14f),
            1f to Color.White.copy(alpha = if (oscuro) 0.02f else 0.06f)
        )
        return m.border(0.6.dp, bordeLente, forma)
    }
    m = if (haze != null && Build.VERSION.SDK_INT >= 31) {
        m.hazeEffect(
            haze,
            HazeStyle(
                backgroundColor = fondo,
                tint = HazeTint(base.copy(alpha = if (tinte != null) 0.80f else if (oscuro) 0.55f else 0.50f)),
                blurRadius = 24.dp,
                noiseFactor = 0f
            )
        )
    } else {
        m.background(base.copy(alpha = if (tinte != null) 1f else 0.94f))
    }
    /* Brillo arriba, como el borde de una gota */
    m = m.background(
        Brush.verticalGradient(
            listOf(Color.White.copy(alpha = if (oscuro) 0.06f else 0.22f), Color.Transparent)
        )
    )
    return m.border(0.6.dp, borde, forma)
}

/* Se encoge un poco al tocarlo, con rebote */
@Composable
fun Modifier.tocable(onClick: () -> Unit): Modifier {
    val fuente = remember { MutableInteractionSource() }
    val presionado by fuente.collectIsPressedAsState()
    val s by animateFloatAsState(if (presionado) 0.9f else 1f, spring(dampingRatio = 0.5f, stiffness = 600f), label = "tocar")
    return this.scale(s).clickable(interactionSource = fuente, indication = null, onClick = onClick)
}

/* Botón redondo de vidrio con un ícono */
@Composable
fun CirculoVidrio(
    icono: ImageVector,
    descripcion: String,
    haze: HazeState?,
    modifier: Modifier = Modifier,
    tamano: Dp = 48.dp,
    activo: Boolean = true,
    tinte: Color? = null,
    colorIcono: Color? = null,
    lente: Boolean = false,
    onLargo: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    Box(
        modifier
            .elastico(CircleShape)
            .then(
                if (onLargo != null) Modifier.pointerInput(activo) { detectTapGestures(onTap = { if (activo) onClick() }, onLongPress = { onLargo() }) }
                else Modifier.tocable { if (activo) onClick() }
            )
            .size(tamano)
            .vidrio(CircleShape, haze, tinte, radio = tamano / 2, lente = lente),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icono,
            descripcion,
            tint = (colorIcono ?: MaterialTheme.colorScheme.onSurface).copy(alpha = if (activo) 1f else 0.3f),
            modifier = Modifier.size(tamano * 0.5f)
        )
    }
}

/* El ícono del sitio, o su inicial en un cuadrito de color si todavía no lo tenemos */
@Composable
fun IconoSitio(icono: Bitmap?, url: String, titulo: String, tamano: Dp, modifier: Modifier = Modifier) {
    val forma = RoundedCornerShape(tamano * 0.28f)
    if (icono != null) {
        val img = remember(icono) { icono.asImageBitmap() }
        Image(img, null, modifier.size(tamano).clip(forma))
    } else {
        val host = hostDe(url)
        val letra = (titulo.ifBlank { host }).firstOrNull { it.isLetterOrDigit() }?.uppercaseChar() ?: '•'
        val color = colorDe(host.ifEmpty { titulo })
        Box(modifier.size(tamano).clip(forma).background(color), contentAlignment = Alignment.Center) {
            Text(letra.toString(), color = Color.White, fontWeight = FontWeight.Black, fontSize = (tamano.value * 0.5f).sp)
        }
    }
}

private val COLORES = listOf(
    Color(0xFF1F6BFF), Color(0xFF16A35F), Color(0xFFFF8A1F), Color(0xFFE5407A),
    Color(0xFF7A5AF8), Color(0xFF0FA3B1), Color(0xFFD9483B), Color(0xFF5E7A2E)
)

fun colorDe(s: String): Color = COLORES[(s.hashCode() and 0x7fffffff) % COLORES.size]
