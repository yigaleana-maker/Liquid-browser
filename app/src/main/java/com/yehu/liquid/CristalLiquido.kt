package com.yehu.liquid

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/*
 * Cristal líquido, como el de iOS 26 (el mismo de la barra de Headpod): lo que hay detrás (tus notas)
 * se ve a través del vidrio, un poco difuminado y doblado en las orillas como por una lente, con brillo
 * en el borde. Al tocarlo crece un poquito y se abomba donde está el dedo.
 * Se graba el contenido de la lista en una capa y cada vidrio la dibuja en su lugar. Android 13 o más;
 * antes, cada pieza usa su fondo de siempre.
 */
object FondoCristal {
    /* Cada pantalla que graba su fondo se apila: la de encima (la nota abierta) es la que se ve;
       al cerrarla vuelve la de abajo (tu lista) */
    class Fondo(val capa: GraphicsLayer) { var origen by mutableStateOf(Offset.Zero) }
    val pila = androidx.compose.runtime.mutableStateListOf<Fondo>()
    val actual: Fondo? get() = pila.lastOrNull()
    val capa: GraphicsLayer? get() = actual?.capa
}

/* Lo que se ve detrás del cristal: va en la lista (nunca en algo que contenga un vidrio) */
@Composable
fun Modifier.grabarFondoCristal(): Modifier {
    if (android.os.Build.VERSION.SDK_INT < 33) return this
    val capa = androidx.compose.ui.graphics.rememberGraphicsLayer()
    val fondo = remember(capa) { FondoCristal.Fondo(capa) }
    androidx.compose.runtime.DisposableEffect(fondo) {
        FondoCristal.pila.add(fondo)
        onDispose { FondoCristal.pila.remove(fondo) }
    }
    return this
        .onGloballyPositioned { fondo.origen = it.positionInRoot() }
        .drawWithContent {
            capa.record { this@drawWithContent.drawContent() }
            drawLayer(capa)
        }
}

/* El toque sobre un vidrio: dónde está el dedo y qué tanto se abomba (0 a 1) */
class ToqueCristal(val alcance: CoroutineScope) {
    var donde by mutableStateOf(Offset.Zero)
    val fuerza = Animatable(0f)
}

@Composable
fun rememberToqueCristal(): ToqueCristal {
    val alcance = rememberCoroutineScope()
    return remember { ToqueCristal(alcance) }
}

/* Escucha el dedo sin quitarle el toque a los botones de adentro, y hace crecer el vidrio un poquito */
fun Modifier.toqueCristal(t: ToqueCristal, crece: Float = 0.03f): Modifier = this
    .graphicsLayer {
        val e = 1f + crece * t.fuerza.value
        scaleX = e; scaleY = e
    }
    .pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val ev = awaitPointerEvent(PointerEventPass.Initial)
                val dedo = ev.changes.firstOrNull() ?: continue
                if (dedo.pressed) {
                    t.donde = dedo.position
                    if (!dedo.previousPressed) t.alcance.launch { t.fuerza.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 500f)) }
                } else if (dedo.previousPressed) {
                    t.alcance.launch { t.fuerza.animateTo(0f, spring(dampingRatio = 0.5f, stiffness = 260f)) }
                }
            }
        }
    }

private const val SHADER_LENTE = """
uniform shader contenido;
uniform float2 tam;
uniform float radio;
uniform float banda;
uniform float2 toque;
uniform float fuerza;
uniform float radioToque;
uniform float2 luzDir;
uniform float lupa;

float caja(float2 p) {
    float2 q = abs(p - tam * 0.5) - (tam * 0.5 - radio);
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - radio;
}

half4 main(float2 p) {
    float d = -caja(p);
    float e = 1.0;
    float2 n = float2(caja(p + float2(e, 0.0)) - caja(p - float2(e, 0.0)),
                      caja(p + float2(0.0, e)) - caja(p - float2(0.0, e)));
    n = n / max(length(n), 0.0001);
    /* Vidrio grueso: casi nada en el centro y mucho más doblado al llegar a la orilla */
    float k = clamp(1.0 - d / banda, 0.0, 1.0);
    k = k * k * (3.0 - 2.0 * k);
    float curva = 1.0 - sqrt(max(1.0 - k * k, 0.0));
    float2 corre = -n * (curva * 1.25 + k * 0.25) * banda * 1.15;
    /* Lupa ligera: lo de adentro se ve apenas más grande */
    corre += (tam * 0.5 - p) * lupa;
    float2 v = p - toque;
    float cae = clamp(1.0 - length(v) / radioToque, 0.0, 1.0);
    cae = cae * cae * (3.0 - 2.0 * cae);
    corre -= v * 0.30 * fuerza * cae;
    half4 c;
    c.r = contenido.eval(p + corre * 1.14).r;
    c.g = contenido.eval(p + corre).g;
    c.b = contenido.eval(p + corre * 0.86).b;
    c.a = 1.0;
    float orilla = smoothstep(3.0, 0.0, d);
    float luz = clamp(dot(n, normalize(luzDir)), 0.0, 1.0);
    float sombra = clamp(dot(n, -normalize(luzDir)), 0.0, 1.0);
    c.rgb += half3(orilla * (luz * 0.55 + sombra * 0.18) + k * 0.05 + cae * fuerza * 0.16);
    return c;
}
"""

/* El vidrio, del tamaño de quien lo contiene. Devuelve false si no se puede (Android viejo o sin
   fondo grabado) para que se dibuje el fondo de siempre */
@Composable
fun BoxScope.CristalLiquido(forma: Shape, radio: Dp, base: Color, toque: ToqueCristal? = null, banda: Dp = 20.dp, lupa: Float = 0.12f, difuminado: Dp = 0.dp): Boolean {
    val fondo = FondoCristal.actual
    if (android.os.Build.VERSION.SDK_INT < 33 || fondo == null) return false
    val capa = fondo.capa
    var mio by remember { mutableStateOf(Offset.Zero) }
    val shader = remember { runCatching { android.graphics.RuntimeShader(SHADER_LENTE) }.getOrNull() } ?: return false
    /* El brillo del borde sigue la inclinación del teléfono, como un reflejo de verdad */
    val ctxLuz = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.runtime.DisposableEffect(Unit) {
        Inclinacion.empezar(ctxLuz)
        onDispose { Inclinacion.parar() }
    }
    Box(
        Modifier
            .matchParentSize()
            .onGloballyPositioned { mio = it.positionInRoot() }
            .graphicsLayer {
                shader.setFloatUniform("tam", size.width, size.height)
                shader.setFloatUniform("radio", radio.toPx().coerceAtMost(minOf(size.width, size.height) / 2f))
                shader.setFloatUniform("banda", banda.toPx() * 1.3f)
                val tq = toque?.donde ?: Offset.Zero
                shader.setFloatUniform("toque", tq.x, tq.y)
                shader.setFloatUniform("fuerza", toque?.fuerza?.value ?: 0f)
                val inc = Inclinacion.valor
                shader.setFloatUniform("luzDir", -0.55f + inc.x * 1.4f, -1f + inc.y * 1.4f)
                shader.setFloatUniform("radioToque", 56.dp.toPx())
                val lente = android.graphics.RenderEffect.createRuntimeShaderEffect(shader, "contenido")
                /* Vidrio transparente con lupa (como iOS 26); si se pide, un poco difuminado */
                shader.setFloatUniform("lupa", lupa)
                renderEffect = if (difuminado.value <= 0f) lente.asComposeRenderEffect() else {
                    val difumina = android.graphics.RenderEffect.createBlurEffect(difuminado.toPx(), difuminado.toPx(), android.graphics.Shader.TileMode.CLAMP)
                    android.graphics.RenderEffect.createChainEffect(lente, difumina).asComposeRenderEffect()
                }
                this.shape = forma
                clip = true
            }
            .drawBehind {
                drawRect(base)
                val o = fondo.origen - mio
                translate(o.x, o.y) { drawLayer(capa) }
            }
    )
    return true
}

/* El mismo vidrio, pero como fondo de cualquier pieza (una fila, un botón): se pone después de su
   .clip(forma), en lugar de su .background. Si no se puede (Android viejo o sin fondo grabado), pinta
   el color sólido de siempre. velo: el tinte del vidrio encima de lo de atrás */
@Composable
fun Modifier.fondoCristal(radio: Dp, base: Color, velo: Color, solido: Color, banda: Dp = 16.dp, toque: ToqueCristal? = null, difuminado: Dp = 5.dp): Modifier {
    val fondo = FondoCristal.actual
    if (android.os.Build.VERSION.SDK_INT < 33 || fondo == null) return this.drawBehind { drawRect(solido) }
    val capa = androidx.compose.ui.graphics.rememberGraphicsLayer()
    val shader = remember { runCatching { android.graphics.RuntimeShader(SHADER_LENTE) }.getOrNull() } ?: return this.drawBehind { drawRect(solido) }
    var mio by remember { mutableStateOf(Offset.Zero) }
    val ctxLuz = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.runtime.DisposableEffect(Unit) {
        Inclinacion.empezar(ctxLuz)
        onDispose { Inclinacion.parar() }
    }
    return this
        .onGloballyPositioned { mio = it.positionInRoot() }
        .drawBehind {
            shader.setFloatUniform("tam", size.width, size.height)
            shader.setFloatUniform("radio", radio.toPx().coerceAtMost(minOf(size.width, size.height) / 2f))
            shader.setFloatUniform("banda", banda.toPx() * 1.3f)
            val tq = toque?.donde ?: Offset.Zero
            shader.setFloatUniform("toque", tq.x, tq.y)
            shader.setFloatUniform("fuerza", toque?.fuerza?.value ?: 0f)
            val inc = Inclinacion.valor
            shader.setFloatUniform("luzDir", -0.55f + inc.x * 1.4f, -1f + inc.y * 1.4f)
            shader.setFloatUniform("radioToque", 48.dp.toPx())
            shader.setFloatUniform("lupa", 0.035f)
            val difumina = android.graphics.RenderEffect.createBlurEffect(difuminado.toPx(), difuminado.toPx(), android.graphics.Shader.TileMode.CLAMP)
            val lente = android.graphics.RenderEffect.createRuntimeShaderEffect(shader, "contenido")
            capa.renderEffect = android.graphics.RenderEffect.createChainEffect(lente, difumina).asComposeRenderEffect()
            val o = fondo.origen - mio
            capa.record {
                drawRect(base)
                translate(o.x, o.y) { drawLayer(fondo.capa) }
            }
            drawLayer(capa)
            drawRect(velo)
        }
}

/* Cuánto se inclina el teléfono (sensor de gravedad), para mover el brillo del vidrio.
   Un solo sensor para todas las tarjetas; se apaga cuando no hay ninguna en pantalla. */
object Inclinacion : android.hardware.SensorEventListener {
    var valor by androidx.compose.runtime.mutableStateOf(androidx.compose.ui.geometry.Offset.Zero)
        private set
    private var usuarios = 0
    private var gestor: android.hardware.SensorManager? = null
    private var rapidoX = 0f; private var rapidoY = 0f
    private var lentoX = 0f; private var lentoY = 0f
    private var primero = true
    fun empezar(ctx: android.content.Context) {
        usuarios++
        if (usuarios > 1) return
        val g = ctx.getSystemService(android.content.Context.SENSOR_SERVICE) as? android.hardware.SensorManager ?: return
        val sensor = g.getDefaultSensor(android.hardware.Sensor.TYPE_GRAVITY)
            ?: g.getDefaultSensor(android.hardware.Sensor.TYPE_ACCELEROMETER) ?: return
        gestor = g; primero = true
        g.registerListener(this, sensor, android.hardware.SensorManager.SENSOR_DELAY_UI)
    }
    fun parar() {
        usuarios = (usuarios - 1).coerceAtLeast(0)
        if (usuarios == 0) { gestor?.unregisterListener(this); gestor = null; valor = androidx.compose.ui.geometry.Offset.Zero }
    }
    override fun onSensorChanged(e: android.hardware.SensorEvent) {
        val x = e.values[0] / 9.81f; val y = e.values[1] / 9.81f
        if (primero) { rapidoX = x; rapidoY = y; lentoX = x; lentoY = y; primero = false }
        rapidoX += (x - rapidoX) * 0.25f; rapidoY += (y - rapidoY) * 0.25f
        /* La posición en la que lo sostienes se vuelve el punto de reposo poco a poco */
        lentoX += (x - lentoX) * 0.01f; lentoY += (y - lentoY) * 0.01f
        val n = androidx.compose.ui.geometry.Offset(
            (-(rapidoX - lentoX) * 2.5f).coerceIn(-1f, 1f),
            ((rapidoY - lentoY) * 2.5f).coerceIn(-1f, 1f))
        if ((n - valor).getDistance() > 0.01f) valor = n
    }
    override fun onAccuracyChanged(s: android.hardware.Sensor?, a: Int) {}
}
