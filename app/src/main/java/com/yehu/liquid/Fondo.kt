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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import java.io.File

/* Tu foto de fondo: se guarda reducida dentro de la app y se ve en Inicio y en las pestañas */
object FondoFoto {
    var foto by mutableStateOf<ImageBitmap?>(null)
        private set
    private fun archivo(c: Context) = File(c.filesDir, "fondo.jpg")

    fun iniciar(c: Context) {
        if (foto != null) return
        val f = archivo(c)
        if (f.exists()) foto = runCatching { BitmapFactory.decodeFile(f.path)?.asImageBitmap() }.getOrNull()
    }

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
        true
    }.getOrDefault(false)

    fun quitar(c: Context) { archivo(c).delete(); foto = null }
}

/* La foto, con un velo suave para que el texto y el cristal se lean bien encima */
@Composable
fun FotoDeFondo(foto: ImageBitmap, oscuro: Boolean, velo: Float = 0.22f) {
    Box(Modifier.fillMaxSize()) {
        Image(foto, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Box(Modifier.fillMaxSize().background((if (oscuro) Color.Black else Color.White).copy(alpha = velo)))
    }
}
