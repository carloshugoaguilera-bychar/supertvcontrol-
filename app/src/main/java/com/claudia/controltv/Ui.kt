package com.claudia.controltv

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

val KEY_LABEL: Map<String, String> = mapOf(
    "power" to "Encender",
    "input" to "Entrada",
    "mute" to "Mute",
    "vol_up" to "Vol +",
    "vol_dn" to "Vol −",
    "ch_up" to "Canal +",
    "ch_dn" to "Canal −",
    "up" to "▲",
    "down" to "▼",
    "left" to "◀",
    "right" to "▶",
    "ok" to "OK",
    "menu" to "Menú",
    "back" to "Atrás",
    "home" to "Inicio",
    "exit" to "Salir",
    "info" to "Info",
    "d0" to "0", "d1" to "1", "d2" to "2", "d3" to "3", "d4" to "4",
    "d5" to "5", "d6" to "6", "d7" to "7", "d8" to "8", "d9" to "9",
    "netflix" to "Netflix",
    "youtube" to "YouTube",
    "prime_video" to "Prime",
    "play" to "Play",
    "pause" to "Pausa",
    "stop" to "Stop",
    "play_pause" to "Play/Pausa",
    "rewind" to "Retroceder",
    "ff" to "Adelantar",
    "next" to "Siguiente",
    "prev" to "Anterior",
    "red" to "Rojo",
    "green" to "Verde",
    "yellow" to "Amarillo",
    "blue" to "Azul",
    "guide" to "Guía",
    "ch_list" to "Lista canales",
    "subtitle" to "Subtítulos",
    "sleep" to "Sleep",
    "settings" to "Ajustes",
    "tools" to "Tools",
    "aspect" to "Aspecto",
    "audio" to "Audio"
)

val KEYS_NUMBERS: List<String> = listOf("d1", "d2", "d3", "d4", "d5", "d6", "d7", "d8", "d9", "d0")
val KEYS_APPS: List<String> = listOf("netflix", "youtube", "prime_video")
val KEYS_PLAY: List<String> = listOf("play", "pause", "stop", "play_pause", "rewind", "ff", "prev", "next")
val KEYS_COLORS: List<String> = listOf("red", "green", "yellow", "blue", "guide", "ch_list", "subtitle")
val KEYS_SETTINGS: List<String> = listOf("settings", "tools", "aspect", "audio", "sleep")

val PROTOCOLS: List<String> = listOf(
    "NEC", "NECext", "Samsung32", "SIRC", "SIRC15", "SIRC20", "RC5", "RC6", "RCA", "Kaseikyo"
)

/** Convierte texto hexadecimal ("04", "0x1F", "07 00") en numero, o null si no es valido. */
fun hexOrNull(t: String?): Long? {
    val clean = t?.trim()?.replace(" ", "")?.removePrefix("0x")?.removePrefix("0X") ?: return null
    if (clean.isEmpty()) return null
    return clean.toLongOrNull(16)
}

/** Orden en que se muestran los botones al verificar un codigo. */
val KEY_ORDER: List<String> = listOf(
    "power", "input", "mute", "vol_up", "vol_dn", "ch_up", "ch_dn",
    "up", "down", "left", "right", "ok", "menu", "back", "home", "exit", "info",
    "d1", "d2", "d3", "d4", "d5", "d6", "d7", "d8", "d9", "d0",
    "netflix", "youtube", "prime_video",
    "play", "pause", "stop", "play_pause", "rewind", "ff", "prev", "next",
    "red", "green", "yellow", "blue", "guide", "ch_list", "subtitle",
    "settings", "tools", "aspect", "audio", "sleep"
)

val GREEN = Color(0xFF2E7D32)
val RED = Color(0xFFC62828)

fun code4(n: Int): String = if (n == 0) "manual" else "%04d".format(n)

/**
 * Boton tactil de la botonera. Envia al soltar el dedo: si se desliza la pantalla no envia nada.
 * Con repeat=true repite mientras se mantiene presionado.
 */
@Composable
fun IrKey(
    label: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    container: Color = MaterialTheme.colorScheme.secondaryContainer,
    content: Color = MaterialTheme.colorScheme.onSecondaryContainer,
    repeatOnHold: Boolean = false,
    shape: Shape = RoundedCornerShape(16.dp),
    icon: ImageVector? = null,
    onPress: () -> Unit
) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val currentOnPress by rememberUpdatedState(onPress)
    var pressed by remember { mutableStateOf(false) }
    // se hunde rapido y vuelve un poco mas lento
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.95f else 1f,
        animationSpec = tween(if (pressed) 90 else 180, easing = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)),
        label = "tecla"
    )
    val base = when {
        enabled || container == Color.Transparent -> container
        else -> container.copy(alpha = 0.35f)
    }
    val ink = if (enabled) content else content.copy(alpha = 0.35f)
    Box(
        modifier = modifier
            .heightIn(min = 52.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(base)
            .background(if (pressed) content.copy(alpha = 0.14f) else Color.Transparent)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                if (!enabled) disabled()
                onClick {
                    if (enabled) currentOnPress()
                    enabled
                }
            }
            .pointerInput(enabled, repeatOnHold) {
                pressed = false
                if (!enabled) return@pointerInput
                var repeated = false
                fun send() {
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    currentOnPress()
                }
                detectTapGestures(
                    onPress = {
                        pressed = true
                        repeated = false
                        var job: Job? = null
                        if (repeatOnHold) {
                            job = scope.launch {
                                delay(450)
                                repeated = true
                                send()
                                while (true) {
                                    delay(160)
                                    currentOnPress()
                                }
                            }
                        }
                        try {
                            tryAwaitRelease()
                        } finally {
                            job?.cancel()
                            pressed = false
                        }
                    },
                    onTap = { if (!repeated) send() }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = label, tint = ink, modifier = Modifier.size(34.dp))
        } else {
            Text(
                text = label,
                color = ink,
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
    }
}

/** Cruz de direcciones redonda con OK al centro. */
@Composable
fun DPad(profile: Profile, press: (String) -> Unit) {
    @Composable
    fun arm(key: String, icon: ImageVector) {
        IrKey(
            label = when (key) {
                "up" -> "Arriba"
                "down" -> "Abajo"
                "left" -> "Izquierda"
                else -> "Derecha"
            },
            enabled = profile.buttons.containsKey(key),
            modifier = Modifier.size(80.dp),
            container = Color.Transparent,
            content = MaterialTheme.colorScheme.onSecondaryContainer,
            repeatOnHold = true,
            shape = CircleShape,
            icon = icon,
            onPress = { press(key) }
        )
    }
    Column(
        modifier = Modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        arm("up", Icons.Filled.KeyboardArrowUp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            arm("left", Icons.AutoMirrored.Filled.KeyboardArrowLeft)
            IrKey(
                label = "OK",
                enabled = profile.buttons.containsKey("ok"),
                modifier = Modifier.size(80.dp),
                container = MaterialTheme.colorScheme.primary,
                content = MaterialTheme.colorScheme.onPrimary,
                shape = CircleShape,
                onPress = { press("ok") }
            )
            arm("right", Icons.AutoMirrored.Filled.KeyboardArrowRight)
        }
        arm("down", Icons.Filled.KeyboardArrowDown)
    }
}

/** Balancin vertical (volumen, canal): subir arriba, bajar abajo y el nombre en medio. */
@Composable
fun Rocker(
    title: String,
    profile: Profile,
    upKey: String,
    downKey: String,
    press: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(36.dp))
            .background(MaterialTheme.colorScheme.secondaryContainer),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        for ((key, sign) in listOf(upKey to "+", "" to title, downKey to "−")) {
            if (key.isEmpty()) {
                Text(sign, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                IrKey(
                    label = sign,
                    enabled = profile.buttons.containsKey(key),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(68.dp),
                    container = Color.Transparent,
                    repeatOnHold = true,
                    shape = RoundedCornerShape(36.dp),
                    onPress = { press(key) }
                )
            }
        }
    }
}

/** Boton de la botonera de un TV guardado (ocupa su parte de la fila). */
@Composable
fun RowScope.RemoteKey(
    profile: Profile,
    key: String,
    press: (String) -> Unit,
    repeatOnHold: Boolean = false,
    container: Color = MaterialTheme.colorScheme.secondaryContainer,
    content: Color = MaterialTheme.colorScheme.onSecondaryContainer
) {
    IrKey(
        label = KEY_LABEL[key] ?: key,
        enabled = profile.buttons.containsKey(key),
        modifier = Modifier
            .weight(1f)
            .height(60.dp),
        container = container,
        content = content,
        repeatOnHold = repeatOnHold,
        onPress = { press(key) }
    )
}

/** Colores de fondo y texto de cada boton (los de colores del control van en su color). */
@Composable
fun keyColors(key: String): Pair<Color, Color> = when (key) {
    "red" -> RED to Color.White
    "green" -> GREEN to Color.White
    "yellow" -> Color(0xFFF9A825) to Color.Black
    "blue" -> Color(0xFF1565C0) to Color.White
    else -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
}

/** Cuadricula de 3 columnas con los botones que el TV tiene (los que faltan no se muestran). */
@Composable
fun KeyGrid(profile: Profile, keys: List<String>, press: (String) -> Unit) {
    val present = keys.filter { profile.buttons.containsKey(it) }
    for (row in present.chunked(3)) {
        androidx.compose.foundation.layout.Row(
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)
        ) {
            for (k in row) {
                val (bg, fg) = keyColors(k)
                RemoteKey(profile, k, press, container = bg, content = fg)
            }
            for (i in 0 until (3 - row.size)) {
                androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
            }
        }
    }
}
