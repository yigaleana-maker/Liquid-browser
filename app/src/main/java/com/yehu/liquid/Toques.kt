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
