package com.yehu.liquid

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/* La guía de uso: todo lo que puede hacer el navegador, en tarjetas de vidrio */
private val PAGINAS: List<Triple<ImageVector, String, String>> = listOf(
    Triple(IC_BUSCAR, "La barra de abajo", "Toca la píldora para escribir una dirección o buscar. Deslízala a los lados para pasar de pestaña y hacia arriba para verlas todas. Al bajar en una página se hace gotita; súbele o tócala y vuelve."),
    Triple(IC_RECARGAR, "Recargar", "Con la página hasta arriba, jala hacia abajo y suelta. También está el botón dentro de la barra."),
    Triple(IC_DESCARGAS, "Descargas", "Al descargar algo ves el avance en la notificación (porcentaje, tamaño y velocidad) y lo puedes cancelar. Sigue aunque cierres el navegador. Al terminar, toca Abrir. En ⋯ → Descargas ves todo; si una falló, tócala para reintentar."),
    Triple(IC_LECTURA, "Modo lectura", "En ⋯ → Modo lectura un artículo queda solo con su texto, limpio y cómodo. Tócalo otra vez para regresar."),
    Triple(IC_TRADUCIR, "Traducir", "En ⋯ → Traducir al español, Firefox traduce la página dentro de tu teléfono. La primera vez descarga el idioma. Tócalo otra vez para ver la original."),
    Triple(IC_QR, "Códigos QR", "En ⋯ → Escanear código QR apuntas la cámara y se abre lo que dice el código."),
    Triple(IC_PESTANAS, "Video en ventanita", "Si sales del navegador con un video a pantalla completa, sigue en una ventanita encima de tus otras apps."),
    Triple(IC_ESCUDO, "Sin anuncios ni rastreo", "uBlock Origin bloquea anuncios y Firefox bloquea rastreadores, criptomineros y huellas digitales. Se prende y apaga en ⋯."),
    Triple(IC_PRIVADO, "Pestañas privadas", "Se ven en oscuro, no guardan historial y al cerrarlas Firefox borra sus cookies y datos."),
    Triple(IC_LUNA, "Modo oscuro", "Elige el tema en ⋯ → Tema. En ⋯ → Ajustes → Modo oscuro de las páginas eliges Siempre, o \"Con el tema oscuro\" para que todas las páginas se oscurezcan solas cuando Liquid está en oscuro."),
    Triple(IC_CANDADO, "Contraseñas", "Al entrar a un sitio con tu usuario y contraseña, Liquid te pregunta si la guardas (cifrada, solo en tu teléfono). La próxima vez se rellena sola. En ⋯ → Ajustes las ves con tu huella."),
    Triple(IC_HISTORIAL, "¿Cerraste una pestaña sin querer?", "Toca Deshacer en el aviso que sale abajo, o búscala en ⋯ → Pestañas cerradas hace poco."),
    Triple(IC_AJUSTES, "Ajustes", "En ⋯ → Ajustes eliges tu buscador, ves y quitas los permisos que diste a cada sitio, borras tus datos (o que se borren al salir) y cambias el tamaño de la letra."),
    Triple(IC_PESTANAS, "Espacios", "En la vista de pestañas, arriba, tus espacios (Personal, Escuela, Trabajo…), cada uno con su color. Desliza la cuadrícula a los lados para cambiar; mantén presionado uno para editarlo; + para crear otro."),
    Triple(IC_ESTRELLA_BORDE, "Fijadas", "En ⋯ → Fijar en este espacio, el sitio queda como ícono arriba de tus pestañas y nunca se archiva."),
    Triple(IC_DESCARGAS, "Leer después", "En ⋯ → Leer después guardas el texto de la página en tu teléfono. Lo lees en ⋯ → Para leer después, aunque no tengas internet."),
    Triple(IC_BUSCAR, "Atajos de búsqueda", "Escribe \"w gatos\" para buscar en Wikipedia, \"ml tenis\" en Mercado Libre, \"a\" en Amazon, \"m\" en Mapas o \"i\" en Imágenes. Agrega los tuyos en Ajustes."),
    Triple(IC_COMPARTIR, "Captura de la página", "En ⋯ → Captura de la página guardas lo que ves en tus fotos y lo puedes compartir."),
    Triple(IC_TEMA, "Tu foto de fondo", "En Ajustes → Fondo eliges tu foto, la difuminas, la oscureces o aclaras, y Liquid toma sus colores."),
    Triple(IC_LECTURA, "✦ Resumir", "Pellizca una página (junta dos dedos) o ⋯ → Resumir para ver lo importante."),
    Triple(IC_FLECHA_DIAGONAL, "Vistazo y ventanita", "Mantén presionado un enlace → Vistazo para verlo flotando sin salir. Los enlaces de otras apps se abren en esa ventanita; si te interesa, Abrir en Liquid."),
    Triple(IC_TEMA, "Personalizar un sitio", "En ⋯ → Personalizar este sitio cambias su letra, el tamaño del texto, el tono de color y quitas barras pegajosas. Se queda así cada vez que vuelvas."),
    Triple(IC_BUSCAR, "Ir directo", "Al escribir una búsqueda, ⚡ Ir directo te lleva al mejor resultado sin lista de enlaces. En Ajustes puedes hacer que Enter siempre vaya directo."),
    Triple(IC_ATRAS, "Atrás y adelante", "Con la barra hecha gotita, deslízala a la izquierda para ir atrás y a la derecha para ir adelante. Mantén presionado ‹ para ir adelante."),
    Triple(IC_ESCUDO, "Sin avisos de cookies", "Liquid rechaza solo los avisos de \"acepta las cookies\" (se apaga en Ajustes → Como Arc)."),
    Triple(IC_ESTRELLA, "Se actualiza solo", "Cuando hay una versión nueva aparece en Inicio: toca Actualizar y se instala encima, sin perder tus pestañas ni favoritos.")
)

@Composable
fun GuiaUso(onCerrar: () -> Unit) {
    val esquema = MaterialTheme.colorScheme
    androidx.activity.compose.BackHandler { onCerrar() }
    Box(Modifier.fillMaxSize().background(esquema.background)) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Guía de uso", fontSize = 34.sp, fontWeight = FontWeight.Black, color = esquema.onBackground, modifier = Modifier.weight(1f))
                CirculoVidrio(IC_CERRAR, "Cerrar", null, tamano = 44.dp) { onCerrar() }
            }
            PAGINAS.forEach { (icono, titulo, texto) ->
                Row(
                    Modifier.fillMaxWidth().vidrio(RoundedCornerShape(22.dp), null, sombra = 0.dp).padding(16.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(icono, null, Modifier.size(26.dp), tint = esquema.primary)
                    Column(Modifier.padding(start = 14.dp)) {
                        Text(titulo, fontSize = 17.sp, fontWeight = FontWeight.Black, color = esquema.onBackground)
                        Text(texto, fontSize = 14.5.sp, lineHeight = 20.sp, color = esquema.onBackground.copy(alpha = 0.72f), modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
        }
    }
}
