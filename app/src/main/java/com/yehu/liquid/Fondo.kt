package com.yehu.liquid

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import java.io.File

/* Tu foto de fondo: se guarda reducida dentro de la app y se ve en Inicio y en las pestañas */
object FondoFoto {
    var foto by mutableStateOf<ImageBitmap?>(null)
        private set
    /* Qué tan difuminada (0–24) y qué tan oscura (-1) o clara (+1) se ve */
    var difuminado by mutableStateOf(0f)
        private set
    var luz by mutableStateOf(0f)
        private set
    /* Pintar los botones con los colores de la foto */
    var usarColores by mutableStateOf(true)
        private set
    var colores by mutableStateOf<ColoresFoto?>(null)
        private set
    private fun archivo(c: Context) = File(c.filesDir, "fondo.jpg")
    private fun p(c: Context) = c.getSharedPreferences("liquid_ajustes", Context.MODE_PRIVATE)

    fun iniciar(c: Context) {
        if (foto != null) return
        p(c).let { difuminado = it.getFloat("fondo_difuminado", 0f); luz = it.getFloat("fondo_luz", 0f); usarColores = it.getBoolean("fondo_colores", true) }
        val f = archivo(c)
        if (f.exists()) runCatching { BitmapFactory.decodeFile(f.path) }.getOrNull()?.let { foto = it.asImageBitmap(); colores = ColoresFoto.de(it) }
    }

    fun ponerDifuminado(c: Context, v: Float) { difuminado = v; p(c).edit().putFloat("fondo_difuminado", v).apply() }
    fun ponerLuz(c: Context, v: Float) { luz = v; p(c).edit().putFloat("fondo_luz", v).apply() }
    fun ponerUsarColores(c: Context, v: Boolean) { usarColores = v; p(c).edit().putBoolean("fondo_colores", v).apply() }

    /* Copia la foto elegida, reducida a lo que mide la pantalla para no gastar memoria */
    fun poner(c: Context, uri: Uri): Boolean = runCatching {
        val r = c.contentResolver
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        r.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
        val lado = maxOf(c.resources.displayMetrics.widthPixels, c.resources.displayMetrics.heightPixels).coerceAtMost(2400)
        var m = 1
        while (maxOf(o.outWidth, o.outHeight) / (m * 2) >= lado) m *= 2
        val b = r.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = m }) } ?: error("sin foto")
        archivo(c).outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        foto = b.asImageBitmap()
        colores = ColoresFoto.de(b)
        true
    }.getOrDefault(false)

    fun quitar(c: Context) { archivo(c).delete(); foto = null; colores = null }
}

/* Los colores que se sacan de la foto (como Android con tu fondo de pantalla) */
class ColoresFoto(val claro: Color, val oscuro: Color, val vivo: Color, val suave: Color) {
    companion object {
        fun de(b: Bitmap): ColoresFoto? = runCatching {
            val pal = androidx.palette.graphics.Palette.from(b).maximumColorCount(16).generate()
            val base = pal.vibrantSwatch ?: pal.dominantSwatch ?: return@runCatching null
            fun c(s: androidx.palette.graphics.Palette.Swatch?, otro: Int) = Color(s?.rgb ?: otro)
            ColoresFoto(
                claro = c(pal.lightVibrantSwatch ?: pal.lightMutedSwatch, base.rgb),
                oscuro = c(pal.darkVibrantSwatch ?: pal.darkMutedSwatch, base.rgb),
                vivo = Color(base.rgb),
                suave = c(pal.mutedSwatch, base.rgb)
            )
        }.getOrNull()
    }
}

/* La foto, con un velo suave para que el texto y el cristal se lean bien encima */
@Composable
fun FotoDeFondo(foto: ImageBitmap, oscuro: Boolean, velo: Float = 0.22f) {
    val d = FondoFoto.difuminado
    val luz = FondoFoto.luz
    Box(Modifier.fillMaxSize()) {
        Image(foto, null, Modifier.fillMaxSize().then(if (d > 0.5f) Modifier.blur(d.dp) else Modifier), contentScale = ContentScale.Crop)
        Box(Modifier.fillMaxSize().background((if (oscuro) Color.Black else Color.White).copy(alpha = velo)))
        /* Lo que eligió la persona: más oscura o más clara */
        if (luz < -0.01f) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = -luz * 0.7f)))
        if (luz > 0.01f) Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = luz * 0.7f)))
    }
}
