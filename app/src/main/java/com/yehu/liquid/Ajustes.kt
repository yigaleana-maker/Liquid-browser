package com.yehu.liquid

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.CancellationSignal
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.StorageController

/* Ajustes: buscador, contraseñas, permisos de los sitios, borrar datos, letra y zoom */
@Composable
fun PantallaAjustes(onCerrar: () -> Unit) {
    val ctx = LocalContext.current
    val esquema = MaterialTheme.colorScheme
    var verClaves by remember { mutableStateOf(false) }
    var verPermisos by remember { mutableStateOf(false) }
    var confirmarBorrar by remember { mutableStateOf(false) }
    var nuevoAtajo by remember { mutableStateOf(false) }
    if (nuevoAtajo) DialogoAtajo { nuevoAtajo = false }

    if (verClaves) { ListaClaves { verClaves = false }; return }
    if (verPermisos) { ListaPermisos { verPermisos = false }; return }

    androidx.activity.compose.BackHandler { onCerrar() }
    Box(Modifier.fillMaxSize().background(esquema.background)) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            Encabezado("Ajustes", onCerrar)

            Seccion("Buscador")
            Grupo {
                Buscador.entries.forEach { b ->
                    FilaAjuste(b.nombre, null, derecha = {
                        if (b == Preferencias.buscador) Icon(IC_LISTO, null, Modifier.size(22.dp), tint = esquema.primary)
                    }) { Preferencias.ponerBuscador(ctx, b) }
                }
            }

            Seccion("Contraseñas")
            Grupo {
                FilaAjuste("Ofrecer guardar contraseñas", "Al entrar a un sitio te pregunta si la guardas; se rellena sola la próxima vez",
                    derecha = { Switch(Preferencias.guardarClaves, { Preferencias.ponerGuardarClaves(ctx, it) }) }) { Preferencias.ponerGuardarClaves(ctx, !Preferencias.guardarClaves) }
                FilaAjuste("Contraseñas guardadas", "${Claves.todas().size} · se abren con tu huella") {
                    (ctx as? Activity)?.let { a -> conHuella(a, "Ver tus contraseñas") { verClaves = true } }
                }
            }

            Seccion("Privacidad")
            Grupo {
                FilaAjuste("Permisos de los sitios", "Ubicación, notificaciones, cámara y micrófono que diste") { verPermisos = true }
                FilaAjuste("Borrar datos de navegación", "Historial, cookies y caché") { confirmarBorrar = true }
                FilaAjuste("Borrar al salir", "Al salir del navegador se borran historial, cookies y caché",
                    derecha = { Switch(Preferencias.borrarAlSalir, { Preferencias.ponerBorrarAlSalir(ctx, it) }) }) { Preferencias.ponerBorrarAlSalir(ctx, !Preferencias.borrarAlSalir) }
                FilaAjuste("Pestañas privadas con huella", "Al volver a Liquid, las privadas piden tu huella",
                    derecha = { Switch(BloqueoPrivadas.activo, { BloqueoPrivadas.poner(ctx, it) }) }) { BloqueoPrivadas.poner(ctx, !BloqueoPrivadas.activo) }
            }

            Seccion("Fondo")
            val elegirFoto = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()) { uri ->
                if (uri != null && !FondoFoto.poner(ctx, uri)) android.widget.Toast.makeText(ctx, "No se pudo usar esa foto", android.widget.Toast.LENGTH_SHORT).show()
            }
            Grupo {
                FilaAjuste("Tu foto de fondo", if (FondoFoto.foto != null) "Se ve en Inicio, en tus pestañas y al buscar" else "Elige una foto de tu galería en lugar del degradado") {
                    elegirFoto.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
                if (FondoFoto.foto != null) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Text("Difuminado", fontSize = 15.5.sp, fontWeight = FontWeight.Bold, color = esquema.onSurface)
                        androidx.compose.material3.Slider(FondoFoto.difuminado, { FondoFoto.ponerDifuminado(ctx, it) }, valueRange = 0f..24f)
                        Text("Más oscura · más clara", fontSize = 15.5.sp, fontWeight = FontWeight.Bold, color = esquema.onSurface)
                        androidx.compose.material3.Slider(FondoFoto.luz, { FondoFoto.ponerLuz(ctx, it) }, valueRange = -1f..1f)
                    }
                    FilaAjuste("Colores de tu foto", "Los botones, la línea de carga y el cristal toman los colores de la foto",
                        derecha = { Switch(FondoFoto.usarColores, { FondoFoto.ponerUsarColores(ctx, it) }) }) { FondoFoto.ponerUsarColores(ctx, !FondoFoto.usarColores) }
                    FilaAjuste("Quitar foto", "Volver al degradado de colores de tu espacio") { FondoFoto.quitar(ctx) }
                }
            }

            Seccion("Atajos de búsqueda")
            Grupo {
                Atajos.lista.forEach { a ->
                    FilaAjuste("${a.clave}  ·  ${a.nombre}", "Escribe \"${a.clave} algo\" para buscar en ${a.nombre}",
                        derecha = { Icon(IC_BORRAR, "Quitar", Modifier.size(20.dp), tint = esquema.onSurface.copy(alpha = 0.45f)) }) { Atajos.quitar(ctx, a) }
                }
                FilaAjuste("Agregar atajo", "Tu sitio favorito con las letras que quieras") { nuevoAtajo = true }
            }

            Seccion("Modo oscuro de las páginas")
            Grupo {
                Oscurecer.entries.forEach { o ->
                    FilaAjuste(o.nombre, when (o) {
                        Oscurecer.NUNCA -> "Cada página se ve como la hizo su sitio"
                        Oscurecer.SIEMPRE -> "Todas las páginas en oscuro, aunque no tengan versión oscura"
                        Oscurecer.CON_TEMA -> "Se oscurecen solas cuando Liquid está en oscuro (Tema en ⋯)"
                    }, derecha = {
                        if (o == Preferencias.oscurecer) Icon(IC_LISTO, null, Modifier.size(22.dp), tint = esquema.primary)
                    }) { Preferencias.ponerOscurecer(ctx, o) }
                }
            }

            Seccion("Como Arc")
            Grupo {
                FilaAjuste("Rechazar avisos de cookies", "Los avisos de \"acepta las cookies\" se rechazan solos",
                    derecha = { Switch(Preferencias.quitarCookies, { Preferencias.ponerQuitarCookies(ctx, it) }) }) { Preferencias.ponerQuitarCookies(ctx, !Preferencias.quitarCookies) }
                FilaAjuste("Ir directo al buscar", "Al dar Enter vas al mejor resultado, sin lista de enlaces",
                    derecha = { Switch(Preferencias.instantaneos, { Preferencias.ponerInstantaneos(ctx, it) }) }) { Preferencias.ponerInstantaneos(ctx, !Preferencias.instantaneos) }
                FilaAjuste("Títulos ordenados", "La IA les pone a tus pestañas nombres cortos y claros",
                    derecha = { Switch(Preferencias.titulosIA, { Preferencias.ponerTitulosIA(ctx, it) }) }) { Preferencias.ponerTitulosIA(ctx, !Preferencias.titulosIA) }
                FilaAjuste("Vibraciones", "Un toque suave al cambiar de espacio, fijar o cerrar",
                    derecha = { Switch(Preferencias.vibrar, { Preferencias.ponerVibrar(ctx, it) }) }) { Preferencias.ponerVibrar(ctx, !Preferencias.vibrar) }
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text("Archivar pestañas sin usar", fontSize = 15.5.sp, fontWeight = FontWeight.Bold, color = esquema.onSurface)
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(12 to "12 h", 24 to "1 día", 168 to "1 semana", 0 to "Nunca").forEach { (h, n) ->
                            androidx.compose.material3.FilterChip(Preferencias.archivarHoras == h, { Preferencias.ponerArchivarHoras(ctx, h) }, label = { Text(n) })
                        }
                    }
                }
            }

            Seccion("Enlaces de otras apps")
            Grupo {
                FilaAjuste("Abrir en ventanita rápida", "Lo que abres desde WhatsApp u otras apps sale en una ventanita de cristal; si te interesa, Abrir en Liquid",
                    derecha = { Switch(Preferencias.ventanita, { Preferencias.ponerVentanita(ctx, it) }) }) { Preferencias.ponerVentanita(ctx, !Preferencias.ventanita) }
            }

            Seccion("Páginas")
            Grupo {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text("Tamaño de letra · ${(Preferencias.letra * 100).toInt()}%", fontSize = 15.5.sp, fontWeight = FontWeight.Bold, color = esquema.onSurface)
                    Slider(Preferencias.letra, { Preferencias.ponerLetra(ctx, (it * 20).toInt() / 20f) }, valueRange = 0.8f..1.6f)
                }
                FilaAjuste("Forzar zoom", "Pellizca para acercar aunque la página no lo permita",
                    derecha = { Switch(Preferencias.forzarZoom, { Preferencias.ponerForzarZoom(ctx, it) }) }) { Preferencias.ponerForzarZoom(ctx, !Preferencias.forzarZoom) }
            }

            Seccion("Acerca de")
            Grupo {
                val version = remember { runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "" }
                FilaAjuste("Liquid Browser $version", "Motor de Firefox (GeckoView) · se actualiza solo") { }
                FilaAjuste("Guía de uso", null) { Navegador.verAjustes = false; Navegador.verGuia = true }
            }
        }
    }

    if (confirmarBorrar) {
        AlertDialog(
            onDismissRequest = { confirmarBorrar = false },
            title = { Text("¿Borrar datos de navegación?", fontWeight = FontWeight.Black) },
            text = { Text("Se borran tu historial, las cookies (se cierran tus sesiones en los sitios) y la caché. Tus favoritos y contraseñas se quedan.") },
            confirmButton = {
                TextButton(onClick = {
                    Historial.borrarTodo(ctx)
                    runCatching { Motor.de(ctx).storageController.clearData(StorageController.ClearFlags.ALL) }
                    Toast.makeText(ctx, "Listo: datos borrados", Toast.LENGTH_SHORT).show()
                    confirmarBorrar = false
                }) { Text("Borrar", fontWeight = FontWeight.Bold, color = esquema.error) }
            },
            dismissButton = { TextButton(onClick = { confirmarBorrar = false }) { Text("Cancelar") } }
        )
    }
}

/* Pide tu huella (o tu PIN) antes de mostrar algo privado */
fun conHuella(a: Activity, titulo: String, alPasar: () -> Unit) {
    if (Build.VERSION.SDK_INT < 28) { alPasar(); return }
    val b = android.hardware.biometrics.BiometricPrompt.Builder(a).setTitle(titulo).setSubtitle("Usa tu huella o el bloqueo de tu teléfono")
    if (Build.VERSION.SDK_INT >= 30) {
        b.setAllowedAuthenticators(android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_WEAK or android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL)
    } else {
        @Suppress("DEPRECATION") b.setDeviceCredentialAllowed(true)
    }
    runCatching {
        b.build().authenticate(CancellationSignal(), a.mainExecutor, object : android.hardware.biometrics.BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: android.hardware.biometrics.BiometricPrompt.AuthenticationResult?) { alPasar() }
        })
    }.onFailure { alPasar() }
}

@Composable
private fun ListaClaves(onCerrar: () -> Unit) {
    val ctx = LocalContext.current
    val esquema = MaterialTheme.colorScheme
    val v = Claves.version
    val lista = remember(v) { Claves.todas() }
    var visible by remember { mutableStateOf<String?>(null) }
    var borrar by remember { mutableStateOf<Clave?>(null) }
    androidx.activity.compose.BackHandler { onCerrar() }
    Box(Modifier.fillMaxSize().background(esquema.background)) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            Encabezado("Contraseñas", onCerrar)
            if (lista.isEmpty()) Text("Todavía no guardas ninguna. Al entrar a un sitio con tu usuario y contraseña, Liquid te preguntará si la guardas.",
                fontSize = 15.sp, color = esquema.onBackground.copy(alpha = 0.65f), modifier = Modifier.padding(top = 12.dp))
            lista.forEach { c ->
                Column(Modifier.padding(top = 10.dp).fillMaxWidth().vidrio(RoundedCornerShape(20.dp), null, sombra = 0.dp).padding(16.dp)) {
                    Text(hostDe(c.origen), fontSize = 16.sp, fontWeight = FontWeight.Black, color = esquema.onBackground)
                    Text(c.usuario.ifEmpty { "(sin usuario)" }, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = esquema.onBackground.copy(alpha = 0.7f))
                    Text(if (visible == c.guid) c.clave else "•".repeat(c.clave.length.coerceIn(6, 14)), fontSize = 15.sp, color = esquema.onBackground, modifier = Modifier.padding(top = 4.dp))
                    Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = { visible = if (visible == c.guid) null else c.guid }) { Text(if (visible == c.guid) "Ocultar" else "Mostrar") }
                        TextButton(onClick = {
                            ctx.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("contraseña", c.clave))
                            Toast.makeText(ctx, "Contraseña copiada", Toast.LENGTH_SHORT).show()
                        }) { Text("Copiar") }
                        TextButton(onClick = { borrar = c }) { Text("Borrar", color = esquema.error) }
                    }
                }
            }
        }
    }
    borrar?.let { c ->
        AlertDialog(
            onDismissRequest = { borrar = null },
            title = { Text("¿Borrar esta contraseña?", fontWeight = FontWeight.Black) },
            text = { Text("${c.usuario} en ${hostDe(c.origen)}") },
            confirmButton = { TextButton(onClick = { Claves.borrar(c); borrar = null }) { Text("Borrar", color = esquema.error, fontWeight = FontWeight.Bold) } },
            dismissButton = { TextButton(onClick = { borrar = null }) { Text("Cancelar") } }
        )
    }
}

@Composable
private fun ListaPermisos(onCerrar: () -> Unit) {
    val ctx = LocalContext.current
    val esquema = MaterialTheme.colorScheme
    val permisos = remember { mutableStateListOf<GeckoSession.PermissionDelegate.ContentPermission>() }
    var cargando by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        runCatching {
            Motor.de(ctx).storageController.allPermissions.accept({ l ->
                permisos.clear()
                permisos.addAll(l.orEmpty().filter { it.value == GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW && nombrePermiso(it.permission) != null })
                cargando = false
            }, { cargando = false })
        }.onFailure { cargando = false }
    }
    androidx.activity.compose.BackHandler { onCerrar() }
    Box(Modifier.fillMaxSize().background(esquema.background)) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            Encabezado("Permisos de los sitios", onCerrar)
            if (!cargando && permisos.isEmpty()) Text("Ningún sitio tiene permisos especiales. Cuando una página pida tu ubicación, notificaciones, cámara o micrófono, te preguntará.",
                fontSize = 15.sp, color = esquema.onBackground.copy(alpha = 0.65f), modifier = Modifier.padding(top = 12.dp))
            permisos.toList().forEach { p ->
                Row(Modifier.padding(top = 10.dp).fillMaxWidth().vidrio(RoundedCornerShape(20.dp), null, sombra = 0.dp).padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(hostDe(p.uri), fontSize = 16.sp, fontWeight = FontWeight.Black, color = esquema.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(nombrePermiso(p.permission) ?: "", fontSize = 13.5.sp, color = esquema.onBackground.copy(alpha = 0.65f))
                    }
                    TextButton(onClick = {
                        runCatching { Motor.de(ctx).storageController.setPermission(p, GeckoSession.PermissionDelegate.ContentPermission.VALUE_PROMPT) }
                        permisos.remove(p)
                    }) { Text("Quitar", color = esquema.error, fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}

private fun nombrePermiso(p: Int): String? = when (p) {
    GeckoSession.PermissionDelegate.PERMISSION_GEOLOCATION -> "Ubicación"
    GeckoSession.PermissionDelegate.PERMISSION_DESKTOP_NOTIFICATION -> "Notificaciones"
    GeckoSession.PermissionDelegate.PERMISSION_PERSISTENT_STORAGE -> "Guardar datos"
    GeckoSession.PermissionDelegate.PERMISSION_XR -> "Realidad virtual"
    else -> null
}

/* Al cerrar una pestaña: "Pestaña cerrada · Deshacer" por unos segundos */
@Composable
fun AvisoPestanaCerrada(modifier: Modifier) {
    val c = Navegador.ultimaCerrada
    val esquema = MaterialTheme.colorScheme
    AnimatedVisibility(
        c != null, modifier = modifier,
        enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()
    ) {
        val cc = c ?: return@AnimatedVisibility
        Row(
            Modifier.windowInsetsPadding(WindowInsets.navigationBars).padding(start = 16.dp, end = 16.dp, bottom = 92.dp)
                .fillMaxWidth().vidrio(RoundedCornerShape(22.dp), null).padding(start = 18.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Cerraste ${cc.second}", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = esquema.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            TextButton(onClick = { Navegador.reabrir(cc) }) { Text("Deshacer", fontWeight = FontWeight.Black) }
        }
    }
}

/* Pestañas cerradas hace poco */
@Composable
fun DialogoCerradas(onCerrar: () -> Unit) {
    val esquema = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onCerrar,
        title = { Text("Cerradas hace poco", fontWeight = FontWeight.Black) },
        text = {
            Column {
                if (Navegador.cerradas.isEmpty()) Text("No has cerrado pestañas en este rato.")
                Navegador.cerradas.toList().forEach { c ->
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { Navegador.reabrir(c); onCerrar() }.padding(vertical = 8.dp, horizontal = 4.dp)) {
                        Text(c.second, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, color = esquema.onSurface)
                        Text(hostDe(c.first), fontSize = 12.5.sp, color = esquema.onSurface.copy(alpha = 0.6f), maxLines = 1)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onCerrar) { Text("Listo") } }
    )
}

@Composable
private fun Encabezado(titulo: String, onCerrar: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(titulo, fontSize = 32.sp, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f))
        CirculoVidrio(IC_CERRAR, "Cerrar", null, tamano = 44.dp) { onCerrar() }
    }
}

@Composable
private fun Seccion(t: String) {
    Text(t.uppercase(), fontSize = 12.5.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.55f),
        modifier = Modifier.padding(start = 6.dp, top = 22.dp, bottom = 8.dp))
}

@Composable
private fun Grupo(contenido: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().vidrio(RoundedCornerShape(22.dp), null, sombra = 0.dp)) { contenido() }
}

@Composable
private fun FilaAjuste(titulo: String, detalle: String?, derecha: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    val esquema = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(titulo, fontSize = 15.5.sp, fontWeight = FontWeight.Bold, color = esquema.onSurface)
            if (detalle != null) Text(detalle, fontSize = 13.sp, color = esquema.onSurface.copy(alpha = 0.6f), modifier = Modifier.padding(top = 2.dp))
        }
        if (derecha != null) Box(Modifier.padding(start = 10.dp)) { derecha() }
    }
}
