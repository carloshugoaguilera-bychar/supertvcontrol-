package com.claudia.controltv

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Formato reconocido del aire y la senal real que sirve de molde. */
class AcKind(val family: AcFamily, val template: IntArray)

fun acKind(p: Profile): AcKind? {
    val first = listOf("Encender", "Encender/Apagar").mapNotNull { p.buttons[it] }
    for (s in first + p.buttons.values) {
        if (s.proto != "RAW") continue
        val f = AcProtocols.detect(s.raw) ?: continue
        return AcKind(f, s.raw)
    }
    return null
}

private val MODES = listOf("Frío", "Calor", "Seco", "Auto", "Ventilar")
private val FANS = listOf("Auto", "Bajo", "Medio", "Alto")

/** Control completo: recuerda grados, modo y ventilador de cada aire. */
@Composable
fun AcPanel(id: Long, kind: AcKind, send: (Signal, String) -> Unit) {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("acstate", Context.MODE_PRIVATE) }
    var state by remember {
        mutableStateOf(
            AcState(
                mode = prefs.getInt("$id.mode", 0),
                temp = prefs.getInt("$id.temp", 24),
                fan = prefs.getInt("$id.fan", 0),
                swing = prefs.getBoolean("$id.swing", false),
                turbo = prefs.getBoolean("$id.turbo", false),
                light = prefs.getBoolean("$id.light", true),
                sleep = prefs.getBoolean("$id.sleep", false)
            )
        )
    }
    var powered by remember { mutableStateOf(prefs.getBoolean("$id.on", false)) }

    fun keep(s: AcState, on: Boolean) {
        state = s
        powered = on
        prefs.edit()
            .putInt("$id.mode", s.mode).putInt("$id.temp", s.temp).putInt("$id.fan", s.fan)
            .putBoolean("$id.swing", s.swing).putBoolean("$id.turbo", s.turbo)
            .putBoolean("$id.light", s.light).putBoolean("$id.sleep", s.sleep)
            .putBoolean("$id.on", on)
            .apply()
    }

    fun apply(s: AcState, label: String) {
        val pulses = AcProtocols.on(kind.family, s, !powered, kind.template)
        keep(s, true)
        send(Signal("RAW", freq = 38000, raw = pulses), label)
    }

    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        IrKey("Encender", true, Modifier.weight(1f).height(72.dp), GREEN, Color.White) {
            powered = false
            apply(state, "Encender")
        }
        IrKey("Apagar", true, Modifier.weight(1f).height(72.dp), RED, Color.White) {
            keep(state, false)
            send(Signal("RAW", freq = 38000, raw = AcProtocols.off(kind.family, state, kind.template)), "Apagar")
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val t = state.temp.coerceIn(kind.family.minTemp, kind.family.maxTemp)
        IrKey("−", true, Modifier.weight(1f).height(84.dp), repeatOnHold = true) {
            val n = (state.temp - 1).coerceAtLeast(kind.family.minTemp)
            apply(state.copy(temp = n), "$n°")
        }
        Text(
            "$t°",
            fontSize = 56.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1.4f)
        )
        IrKey("+", true, Modifier.weight(1f).height(84.dp), repeatOnHold = true) {
            val n = (state.temp + 1).coerceAtMost(kind.family.maxTemp)
            apply(state.copy(temp = n), "$n°")
        }
    }
    Text("Modo", color = MaterialTheme.colorScheme.onSurfaceVariant)
    Choices(MODES, state.mode, 3) { apply(state.copy(mode = it), MODES[it]) }
    Text("Ventilador", color = MaterialTheme.colorScheme.onSurfaceVariant)
    Choices(FANS, state.fan, 4) { apply(state.copy(fan = it), "Ventilador " + FANS[it]) }

    Spacer(Modifier.height(4.dp))
    if (kind.family == AcFamily.GREE) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Toggle("Swing", state.swing, Modifier.weight(1f)) { apply(state.copy(swing = !state.swing), "Swing") }
            Toggle("Turbo", state.turbo, Modifier.weight(1f)) { apply(state.copy(turbo = !state.turbo), "Turbo") }
            Toggle("Luz", state.light, Modifier.weight(1f)) { apply(state.copy(light = !state.light), "Luz") }
            Toggle("Sleep", state.sleep, Modifier.weight(1f)) { apply(state.copy(sleep = !state.sleep), "Sleep") }
        }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            for ((name, pulses) in AcProtocols.extras(kind.family)) {
                IrKey(name, true, Modifier.weight(1f).height(56.dp)) {
                    send(Signal("RAW", freq = 38000, raw = pulses), name)
                }
            }
        }
    }
}

@Composable
private fun Toggle(label: String, on: Boolean, modifier: Modifier, onPress: () -> Unit) {
    IrKey(
        label = label,
        enabled = true,
        modifier = modifier.height(56.dp),
        container = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer,
        content = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer,
        onPress = onPress
    )
}

/** Fila de opciones donde una queda marcada. */
@Composable
fun Choices(options: List<String>, selected: Int, columns: Int, onPick: (Int) -> Unit) {
    for (row in options.indices.chunked(columns)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (i in row) Toggle(options[i], i == selected, Modifier.weight(1f)) { onPick(i) }
            for (i in 0 until (columns - row.size)) Spacer(Modifier.weight(1f))
        }
    }
}
