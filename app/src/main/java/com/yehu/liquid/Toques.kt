package com.yehu.liquid

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/* Vibraciones suaves (como Arc): un tic al cambiar de espacio, fijar, cerrar o archivar */
object Vibra {
    private var v: Vibrator? = null
    fun iniciar(c: Context) { if (v == null) v = c.applicationContext.getSystemService(Vibrator::class.java) }
    fun tic() = efecto(VibrationEffect.EFFECT_TICK)
    fun clic() = efecto(VibrationEffect.EFFECT_CLICK)
    fun doble() = efecto(VibrationEffect.EFFECT_DOUBLE_CLICK)
    private fun efecto(e: Int) {
        if (!Preferencias.vibrar) return
        runCatching { v?.vibrate(VibrationEffect.createPredefined(e)) }
    }
}

/* Títulos ordenados (como Arc): la IA les pone a las pestañas un nombre corto y claro */
object TitulosIA {
    private val hechos = ConcurrentHashMap<String, String>()
    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    fun ordenar(p: Pestana) {
        if (!Preferencias.titulosIA || p.privada) return
        val titulo = p.titulo.trim()
        val url = p.url
        if (titulo.length < 26 || url.isEmpty()) { p.tituloCorto = null; return }
        hechos[url]?.let { p.tituloCorto = it; return }
        alcance.launch {
            val corto = withContext(Dispatchers.IO) {
                runCatching {
                    Inteligencia.preguntar(
                        "Pones títulos muy cortos a pestañas del navegador, en el idioma del título. Máximo 3 palabras, sin comillas, sin punto, sin el nombre del sitio si no hace falta.",
                        "Título: $titulo\nSitio: ${hostDe(url)}"
                    ).lines().first().trim().trim('"', '\'', '.').take(32)
                }.getOrNull()
            }
            if (!corto.isNullOrBlank() && p.url == url) { hechos[url] = corto; p.tituloCorto = corto }
        }
    }
}

/* Llamar a Liquid (como "Call Arc"): acercas el teléfono al oído en Inicio (o tocas el botón), preguntas en voz alta
   y te contesta hablando; además te deja la página con la respuesta y sus fuentes. */
object Llamada {
    enum class Estado { NADA, ESCUCHANDO, PENSANDO, HABLANDO }
    var estado by mutableStateOf(Estado.NADA)
        private set
    var oido by mutableStateOf("")
        private set
    private var reconocedor: SpeechRecognizer? = null
    private var voz: TextToSpeech? = null
    private var sensor: SensorManager? = null
    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val cerca = object : SensorEventListener {
        override fun onSensorChanged(e: SensorEvent) {
            val s = e.sensor
            val pegado = e.values.firstOrNull()?.let { it < s.maximumRange.coerceAtMost(5f) } == true
            val p = Navegador.actual
            if (pegado && estado == Estado.NADA && p != null && p.enInicio && !p.privada && !Navegador.verPestanas) {
                (Navegador.actividad as? MainActivity)?.let { empezar(it) }
            }
        }
        override fun onAccuracyChanged(s: Sensor?, a: Int) {}
    }

    fun vigilar(a: Activity) {
        val sm = a.getSystemService(SensorManager::class.java) ?: return
        val s = sm.getDefaultSensor(Sensor.TYPE_PROXIMITY) ?: return
        sensor = sm
        sm.registerListener(cerca, s, SensorManager.SENSOR_DELAY_NORMAL)
    }

    fun dejarDeVigilar() { sensor?.unregisterListener(cerca); sensor = null }

    fun empezar(a: MainActivity) {
        if (estado != Estado.NADA) return
        if (!SpeechRecognizer.isRecognitionAvailable(a)) return
        a.pedirPermisos(arrayOf(android.Manifest.permission.RECORD_AUDIO)) { ok -> if (ok) escuchar(a) }
    }

    private fun escuchar(a: Activity) {
        Vibra.doble()
        estado = Estado.ESCUCHANDO
        oido = ""
        if (voz == null) voz = TextToSpeech(a.applicationContext) { if (it == TextToSpeech.SUCCESS) voz?.language = Locale("es", "MX") }
        val r = SpeechRecognizer.createSpeechRecognizer(a)
        reconocedor?.destroy()
        reconocedor = r
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
            override fun onPartialResults(partial: Bundle?) {
                partial?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let { oido = it }
            }
            override fun onError(error: Int) { terminar() }
            override fun onResults(results: Bundle?) {
                val t = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                if (t.isBlank()) { terminar(); return }
                oido = t
                responder(t)
            }
        })
        r.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-MX")
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true))
    }

    private fun responder(pregunta: String) {
        estado = Estado.PENSANDO
        alcance.launch {
            val r = runCatching { Inteligencia.navegarPorMi(pregunta) }.getOrNull()
            if (r == null) { decir("No encontré una respuesta, intenta preguntarlo de otra forma."); return@launch }
            /* Lo que se dice: la respuesta directa del principio, sin viñetas ni citas */
            val hablado = r.texto.lines().map { it.trim() }.takeWhile { !it.startsWith("#") }.filter { it.isNotBlank() }
                .joinToString(" ").replace(Regex("\\[\\d+]"), "").replace("**", "").replace("•", "").take(600)
            PedidoIA.navegar = pregunta
            decir(hablado.ifBlank { "Te dejé la respuesta en la pantalla." })
        }
    }

    private fun decir(t: String) {
        estado = Estado.HABLANDO
        val v = voz
        if (v == null) { terminar(); return }
        v.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) { alcance.launch { terminar() } }
            @Deprecated("Deprecated in Java") override fun onError(utteranceId: String?) { alcance.launch { terminar() } }
        })
        v.speak(t, TextToSpeech.QUEUE_FLUSH, null, "respuesta")
    }

    fun terminar() {
        runCatching { reconocedor?.cancel() }
        runCatching { voz?.stop() }
        estado = Estado.NADA
    }
}

/* Lo que se ve durante la llamada: una gota de colores que escucha, piensa y habla */
@Composable
fun PantallaLlamada() {
    val e = Llamada.estado
    if (e == Llamada.Estado.NADA) return
    val ola = rememberInfiniteTransition(label = "llamada")
    val k by ola.animateFloat(0f, 1f, infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "k")
    androidx.activity.compose.BackHandler { Llamada.terminar() }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.72f)).clickable(interactionSource = null, indication = null) { Llamada.terminar() }, contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
            val pulso = when (e) { Llamada.Estado.ESCUCHANDO -> 0.12f; Llamada.Estado.HABLANDO -> 0.18f; else -> 0.05f }
            Box(
                Modifier.size(150.dp).graphicsLayer {
                    val s = 1f + pulso * kotlin.math.sin(k * 6.283f * (if (e == Llamada.Estado.HABLANDO) 3f else 1f))
                    scaleX = s; scaleY = s; rotationZ = k * 360f
                }.clip(CircleShape).background(Brush.sweepGradient(Espacios.paleta() + Espacios.paleta().first()))
            )
            Text(
                when (e) { Llamada.Estado.ESCUCHANDO -> "Te escucho…"; Llamada.Estado.PENSANDO -> "Buscando por ti…"; else -> "Respondiendo" },
                fontSize = 24.sp, fontWeight = FontWeight.Black, color = Color.White, modifier = Modifier.padding(top = 28.dp)
            )
            if (Llamada.oido.isNotBlank()) Text("“${Llamada.oido}”", fontSize = 16.sp, color = Color.White.copy(alpha = 0.8f), textAlign = TextAlign.Center, modifier = Modifier.padding(top = 10.dp))
            Text("Toca para colgar", fontSize = 13.sp, color = Color.White.copy(alpha = 0.55f), modifier = Modifier.padding(top = 26.dp))
        }
    }
}

/* Buscar hablando: el reconocimiento de voz de Google, sin salir del buscador */
object VozBusqueda {
    private var r: SpeechRecognizer? = null
    fun escuchar(a: MainActivity, alOir: (String) -> Unit) {
        if (!SpeechRecognizer.isRecognitionAvailable(a)) return
        a.pedirPermisos(arrayOf(android.Manifest.permission.RECORD_AUDIO)) { ok ->
            if (!ok) return@pedirPermisos
            Vibra.tic()
            r?.destroy()
            val nuevo = SpeechRecognizer.createSpeechRecognizer(a)
            r = nuevo
            nuevo.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
                override fun onError(error: Int) {}
                override fun onPartialResults(partial: Bundle?) {
                    partial?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let { if (it.isNotBlank()) alOir(it) }
                }
                override fun onResults(results: Bundle?) {
                    results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let { if (it.isNotBlank()) alOir(it) }
                }
            })
            nuevo.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-MX")
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true))
        }
    }
}
