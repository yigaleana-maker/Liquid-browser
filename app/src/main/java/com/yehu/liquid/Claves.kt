package com.yehu.liquid

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.json.JSONArray
import org.json.JSONObject
import org.mozilla.geckoview.Autocomplete
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoSession

/* Oscurecer todas las páginas (con Dark Reader): nunca, siempre o cuando el navegador está en oscuro */
enum class Oscurecer(val nombre: String) { NUNCA("Nunca"), SIEMPRE("Siempre"), CON_TEMA("Con el tema oscuro") }

/* Lo que eliges en Ajustes */
object Preferencias {
    private const val P = "liquid_ajustes"
    var buscador by mutableStateOf(Buscador.DUCKDUCKGO)
        private set
    var guardarClaves by mutableStateOf(true)
        private set
    var borrarAlSalir by mutableStateOf(false)
        private set
    /* 1.0 = normal; de 0.8 a 1.6 */
    var letra by mutableFloatStateOf(1f)
        private set
    var forzarZoom by mutableStateOf(true)
        private set
    var oscurecer by mutableStateOf(Oscurecer.NUNCA)
        private set
    /* Rechazar solos los avisos de cookies */
    var quitarCookies by mutableStateOf(true)
        private set
    /* Cuándo se archivan las pestañas sin usar (horas; 0 = nunca) */
    var archivarHoras by mutableIntStateOf(24)
        private set
    /* Títulos cortos y claros para las pestañas, con IA */
    var titulosIA by mutableStateOf(true)
        private set
    /* Al buscar, ir directo al mejor resultado */
    var instantaneos by mutableStateOf(false)
        private set
    /* Llamar a Liquid acercando el teléfono al oído */
    var llamada by mutableStateOf(true)
        private set
    /* Vibraciones suaves */
    var vibrar by mutableStateOf(true)
        private set
    /* Enlaces de otras apps en la ventanita rápida */
    var ventanita by mutableStateOf(true)
        private set
    /* Si nunca lo has elegido, no se toca lo que ya tenías prendido o apagado */
    var oscurecerElegido by mutableStateOf(false)
        private set
    private var cargadas = false

    private fun p(ctx: Context) = ctx.getSharedPreferences(P, Context.MODE_PRIVATE)

    fun cargar(ctx: Context) {
        if (cargadas) return
        cargadas = true
        val p = p(ctx)
        buscador = Buscador.entries.firstOrNull { it.name == p.getString("buscador", null) } ?: Buscador.DUCKDUCKGO
        guardarClaves = p.getBoolean("guardar_claves", true)
        borrarAlSalir = p.getBoolean("borrar_al_salir", false)
        letra = p.getFloat("letra", 1f)
        forzarZoom = p.getBoolean("forzar_zoom", true)
        oscurecer = Oscurecer.entries.firstOrNull { it.name == p.getString("oscurecer", null) } ?: Oscurecer.NUNCA
        oscurecerElegido = p.contains("oscurecer")
        ventanita = p.getBoolean("ventanita", true)
        quitarCookies = p.getBoolean("quitar_cookies", true)
        archivarHoras = p.getInt("archivar_horas", 24)
        titulosIA = p.getBoolean("titulos_ia", true)
        vibrar = p.getBoolean("vibrar", true)
        instantaneos = p.getBoolean("instantaneos", false)
        llamada = p.getBoolean("llamada", true)
    }

    /* Lo que va dentro de Firefox: tamaño de letra y zoom */
    fun aplicar(rt: GeckoRuntime) {
        runCatching {
            rt.settings.setAutomaticFontSizeAdjustment(false)
            rt.settings.setFontSizeFactor(letra)
            rt.settings.setForceUserScalableEnabled(forzarZoom)
        }
    }

    fun ponerOscurecer(ctx: Context, o: Oscurecer) { oscurecer = o; oscurecerElegido = true; p(ctx).edit().putString("oscurecer", o.name).apply() }
    fun ponerQuitarCookies(ctx: Context, v: Boolean) { quitarCookies = v; p(ctx).edit().putBoolean("quitar_cookies", v).apply() }
    fun ponerArchivarHoras(ctx: Context, v: Int) { archivarHoras = v; p(ctx).edit().putInt("archivar_horas", v).apply() }
    fun ponerTitulosIA(ctx: Context, v: Boolean) { titulosIA = v; p(ctx).edit().putBoolean("titulos_ia", v).apply() }
    fun ponerInstantaneos(ctx: Context, v: Boolean) { instantaneos = v; p(ctx).edit().putBoolean("instantaneos", v).apply() }
    fun ponerLlamada(ctx: Context, v: Boolean) { llamada = v; p(ctx).edit().putBoolean("llamada", v).apply() }
    fun ponerVibrar(ctx: Context, v: Boolean) { vibrar = v; p(ctx).edit().putBoolean("vibrar", v).apply() }
    fun ponerVentanita(ctx: Context, v: Boolean) { ventanita = v; p(ctx).edit().putBoolean("ventanita", v).apply() }
    fun ponerBuscador(ctx: Context, b: Buscador) { buscador = b; p(ctx).edit().putString("buscador", b.name).apply() }
    fun ponerGuardarClaves(ctx: Context, v: Boolean) { guardarClaves = v; p(ctx).edit().putBoolean("guardar_claves", v).apply() }
    fun ponerBorrarAlSalir(ctx: Context, v: Boolean) { borrarAlSalir = v; p(ctx).edit().putBoolean("borrar_al_salir", v).apply() }
    fun ponerLetra(ctx: Context, v: Float) { letra = v.coerceIn(0.8f, 1.6f); p(ctx).edit().putFloat("letra", letra).apply(); aplicar(Motor.de(ctx)) }
    fun ponerForzarZoom(ctx: Context, v: Boolean) { forzarZoom = v; p(ctx).edit().putBoolean("forzar_zoom", v).apply(); aplicar(Motor.de(ctx)) }
}

/* Una contraseña guardada */
data class Clave(val guid: String, val origen: String, val accion: String?, val reino: String?, val usuario: String, val clave: String, val cuando: Long)

/* Contraseñas: se guardan cifradas con una llave del propio teléfono (Android Keystore), que no sale de él.
   Firefox las pide al llenar un formulario y avisa cuando entras con una nueva para guardarla. */
object Claves : Autocomplete.StorageDelegate {
    var version by mutableIntStateOf(0)
        private set
    private var lista = mutableListOf<Clave>()
    private var ctx: Context? = null
    private const val ALIAS = "liquid_claves"

    fun iniciar(c: Context) {
        if (ctx != null) return
        ctx = c.applicationContext
        lista = runCatching { leer(c.applicationContext) }.getOrDefault(mutableListOf())
    }

    fun todas(): List<Clave> = lista.sortedBy { hostDe(it.origen) }

    private fun archivo(c: Context) = File(c.filesDir, "claves.bin")

    private fun llave(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        g.init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .build())
        return g.generateKey()
    }

    private fun leer(c: Context): MutableList<Clave> {
        val f = archivo(c)
        if (!f.exists()) return mutableListOf()
        val datos = Base64.decode(f.readText(), Base64.NO_WRAP)
        val iv = datos.copyOfRange(0, 12)
        val cif = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, llave(), GCMParameterSpec(128, iv)) }
        val texto = String(cif.doFinal(datos.copyOfRange(12, datos.size)), Charsets.UTF_8)
        val arr = JSONArray(texto)
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Clave(o.getString("g"), o.getString("o"), o.optString("a").ifEmpty { null }, o.optString("r").ifEmpty { null }, o.optString("u"), o.optString("c"), o.optLong("t"))
        }.toMutableList()
    }

    private fun escribir() {
        val c = ctx ?: return
        val arr = JSONArray()
        lista.forEach { arr.put(JSONObject().put("g", it.guid).put("o", it.origen).put("a", it.accion ?: "").put("r", it.reino ?: "").put("u", it.usuario).put("c", it.clave).put("t", it.cuando)) }
        runCatching {
            val cif = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, llave()) }
            val datos = cif.iv + cif.doFinal(arr.toString().toByteArray(Charsets.UTF_8))
            val tmp = File(c.filesDir, "claves.tmp")
            tmp.writeText(Base64.encodeToString(datos, Base64.NO_WRAP))
            if (!tmp.renameTo(archivo(c))) { archivo(c).writeText(tmp.readText()); tmp.delete() }
        }
        version++
    }

    fun borrar(c: Clave) { lista.removeAll { it.guid == c.guid }; escribir() }

    private fun aEntrada(c: Clave): Autocomplete.LoginEntry = Autocomplete.LoginEntry.Builder()
        .guid(c.guid).origin(c.origen).formActionOrigin(c.accion).httpRealm(c.reino).username(c.usuario).password(c.clave).build()

    /* Firefox pide las contraseñas de un sitio para ofrecerlas al llenar */
    override fun onLoginFetch(domain: String): GeckoResult<Array<Autocomplete.LoginEntry>>? {
        val d = domain.removePrefix("www.")
        val de = lista.filter { val h = hostDe(it.origen); h == d || h.endsWith(".$d") || d.endsWith(".$h") }
        return GeckoResult.fromValue(de.map { aEntrada(it) }.toTypedArray())
    }

    override fun onLoginFetch(): GeckoResult<Array<Autocomplete.LoginEntry>>? =
        GeckoResult.fromValue(lista.map { aEntrada(it) }.toTypedArray())

    /* Guardar (nueva) o actualizar (misma cuenta del mismo sitio) */
    override fun onLoginSave(login: Autocomplete.LoginEntry) {
        val i = lista.indexOfFirst { (login.guid != null && it.guid == login.guid) || (it.origen == login.origin && it.usuario == login.username) }
        val nueva = Clave(
            login.guid ?: (if (i >= 0) lista[i].guid else UUID.randomUUID().toString()),
            login.origin, login.formActionOrigin, login.httpRealm, login.username, login.password, System.currentTimeMillis()
        )
        if (i >= 0) lista[i] = nueva else lista.add(nueva)
        escribir()
    }

    /* Los avisos que ves en la página */
    fun avisoGuardar(act: Activity, req: GeckoSession.PromptDelegate.AutocompleteRequest<Autocomplete.LoginSaveOption>): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
        val r = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
        val op = req.options.firstOrNull()
        if (op == null || !Preferencias.guardarClaves) return GeckoResult.fromValue(req.dismiss())
        val e = op.value
        val existe = lista.any { it.origen == e.origin && it.usuario == e.username }
        AlertDialog.Builder(act)
            .setTitle(if (existe) "¿Actualizar la contraseña?" else "¿Guardar la contraseña?")
            .setMessage("${e.username.ifEmpty { "(sin usuario)" }} en ${hostDe(e.origin)}\n\nSe guarda cifrada solo en este teléfono.")
            .setPositiveButton(if (existe) "Actualizar" else "Guardar") { _, _ -> r.complete(req.confirm(op)) }
            .setNegativeButton("Ahora no") { _, _ -> r.complete(req.dismiss()) }
            .setOnDismissListener { if (!req.isComplete) r.complete(req.dismiss()) }
            .show()
        return r
    }

    fun avisoElegir(act: Activity, req: GeckoSession.PromptDelegate.AutocompleteRequest<Autocomplete.LoginSelectOption>): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
        val r = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
        val ops = req.options
        if (ops.isEmpty()) return GeckoResult.fromValue(req.dismiss())
        AlertDialog.Builder(act)
            .setTitle("Entrar con…")
            .setItems(ops.map { it.value.username.ifEmpty { "(sin usuario)" } }.toTypedArray()) { _, i -> r.complete(req.confirm(ops[i])) }
            .setNegativeButton("Cancelar") { _, _ -> r.complete(req.dismiss()) }
            .setOnDismissListener { if (!req.isComplete) r.complete(req.dismiss()) }
            .show()
        return r
    }
}

/* Permisos que piden las páginas (ubicación, notificaciones, cámara, micrófono): te pregunta y Firefox
   recuerda lo que elijas. En Ajustes → Permisos de los sitios los puedes quitar. */
class Permisos(private val actividad: () -> Activity?) : GeckoSession.PermissionDelegate {
    override fun onContentPermissionRequest(session: GeckoSession, perm: GeckoSession.PermissionDelegate.ContentPermission): GeckoResult<Int>? {
        val que = when (perm.permission) {
            GeckoSession.PermissionDelegate.PERMISSION_GEOLOCATION -> "saber tu ubicación"
            GeckoSession.PermissionDelegate.PERMISSION_DESKTOP_NOTIFICATION -> "mandarte notificaciones"
            GeckoSession.PermissionDelegate.PERMISSION_PERSISTENT_STORAGE -> "guardar datos en tu teléfono"
            GeckoSession.PermissionDelegate.PERMISSION_XR -> "usar realidad virtual"
            else -> return GeckoResult.fromValue(GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW)
        }
        val act = actividad() ?: return GeckoResult.fromValue(GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY)
        val r = GeckoResult<Int>()
        var listo = false
        AlertDialog.Builder(act)
            .setTitle("¿Permitir?")
            .setMessage("${hostDe(perm.uri)} quiere $que.")
            .setPositiveButton("Permitir") { _, _ -> listo = true; r.complete(GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW) }
            .setNegativeButton("Bloquear") { _, _ -> listo = true; r.complete(GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY) }
            .setOnDismissListener { if (!listo) r.complete(GeckoSession.PermissionDelegate.ContentPermission.VALUE_PROMPT) }
            .show()
        return r
    }

    /* Firefox necesita que Android dé el permiso (ubicación, cámara, micrófono) */
    override fun onAndroidPermissionsRequest(session: GeckoSession, permissions: Array<out String>?, callback: GeckoSession.PermissionDelegate.Callback) {
        val act = actividad() as? MainActivity
        if (act == null || permissions.isNullOrEmpty()) { callback.reject(); return }
        act.pedirPermisos(permissions.toList().toTypedArray()) { ok -> if (ok) callback.grant() else callback.reject() }
    }

    override fun onMediaPermissionRequest(
        session: GeckoSession, uri: String,
        video: Array<out GeckoSession.PermissionDelegate.MediaSource>?, audio: Array<out GeckoSession.PermissionDelegate.MediaSource>?,
        callback: GeckoSession.PermissionDelegate.MediaCallback
    ) {
        val act = actividad() ?: run { callback.reject(); return }
        val que = listOfNotNull(if (!video.isNullOrEmpty()) "la cámara" else null, if (!audio.isNullOrEmpty()) "el micrófono" else null).joinToString(" y ")
        var listo = false
        AlertDialog.Builder(act)
            .setTitle("¿Permitir?")
            .setMessage("${hostDe(uri)} quiere usar $que.")
            .setPositiveButton("Permitir") { _, _ -> listo = true; callback.grant(video?.firstOrNull(), audio?.firstOrNull()) }
            .setNegativeButton("Bloquear") { _, _ -> listo = true; callback.reject() }
            .setOnDismissListener { if (!listo) callback.reject() }
            .show()
    }
}
