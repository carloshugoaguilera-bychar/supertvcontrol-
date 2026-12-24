package com.claudia.controltv

import android.Manifest
import android.content.pm.PackageManager
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

/** Hace parpadear un borde para mostrar donde hay que tocar. times cambia = vuelve a parpadear. */
@Composable
fun Modifier.blink(times: Int): Modifier {
    var on by remember { mutableStateOf(false) }
    LaunchedEffect(times) {
        if (times > 0) {
            on = true
            delay(2400)
            on = false
        }
    }
    if (!on) return this
    val a by rememberInfiniteTransition(label = "blink").animateFloat(
        initialValue = 0.1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(300), RepeatMode.Reverse),
        label = "alpha"
    )
    return this.border(3.dp, MaterialTheme.colorScheme.primary.copy(alpha = a), RoundedCornerShape(12.dp))
}

/** Un paso de la busqueda: una senal de encendido o apagado de un codigo. */
private class Step(val profile: Profile, val key: String)

/** Botones que sirven para buscar: encender y apagar (o el primero de frio si no hay). */
private fun testKeys(p: Profile, power: Int = 2): List<String> {
    // power: 0 = el aire esta apagado, 1 = encendido, 2 = no se sabe (se prueban los dos)
    val wanted = when (power) {
        0 -> listOf("Encender", "Encender/Apagar")
        1 -> listOf("Apagar", "Encender/Apagar")
        else -> listOf("Encender", "Encender/Apagar", "Apagar")
    }
    val keys = wanted.filter { p.buttons.containsKey(it) }
    if (keys.isNotEmpty()) return keys
    val cold = p.buttons.keys.firstOrNull { it.startsWith("Frío") }
    return listOfNotNull(cold ?: p.buttons.keys.firstOrNull())
}

@Composable
fun AcSearchScreen(store: TvStore, hasIr: Boolean, onSaved: () -> Unit, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val detector = remember { BeepDetector() }

    var query by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    var suggestions by remember { mutableStateOf<List<Brand>>(emptyList()) }
    var brand by remember { mutableStateOf<BrandData?>(null) }

    var fromTxt by remember { mutableStateOf("1") }
    var toTxt by remember { mutableStateOf("") }
    var pauseTxt by remember { mutableStateOf("1200") }
    var airState by remember { mutableStateOf(2) }
    var allBrands by remember { mutableStateOf(false) }

    var auto by remember { mutableStateOf(true) }
    var micOk by remember {
        mutableStateOf(ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }

    var steps by remember { mutableStateOf<List<Step>>(emptyList()) }
    var index by remember { mutableStateOf(0) }
    var running by remember { mutableStateOf(false) }
    var paused by remember { mutableStateOf(false) }
    var skip by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var job by remember { mutableStateOf<Job?>(null) }

    var found by remember { mutableStateOf<Profile?>(null) }
    var heardKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var lastSent by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var saveName by remember { mutableStateOf("Aire") }
    var resumeAt by remember { mutableStateOf(0) }
    var foundStep by remember { mutableStateOf<Step?>(null) }
    var startWhenMic by remember { mutableStateOf(false) }

    var blinkQuery by remember { mutableStateOf(0) }
    var blinkRange by remember { mutableStateOf(0) }
    var blinkMode by remember { mutableStateOf(0) }
    var blinkName by remember { mutableStateOf(0) }

    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        micOk = ok
        if (!ok) {
            auto = false
            blinkMode++
            notice = "Sin permiso de micrófono: quedas en modo manual."
        }
    }

    // el microfono solo esta abierto mientras se busca o se prueba
    val listening = auto && micOk && (running || found != null)
    DisposableEffect(listening) {
        if (listening && !detector.start()) {
            auto = false
            blinkMode++
            notice = "No se pudo abrir el micrófono: quedas en modo manual."
        }
        onDispose { detector.stop() }
    }

    DisposableEffect(running) {
        view.keepScreenOn = running
        onDispose { view.keepScreenOn = false }
    }

    // si la app pasa a segundo plano la busqueda se pausa
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) paused = true
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }

    fun send(p: Profile, key: String): Boolean {
        val s = p.buttons[key] ?: return false
        return IrEngine.send(ctx, s)
    }

    /** Envia y espera el pitido. Devuelve la frecuencia oida o 0. */
    suspend fun sendAndListen(step: Step, wait: Long): Int {
        val sentAt = SystemClock.elapsedRealtime()
        send(step.profile, step.key)
        while (SystemClock.elapsedRealtime() - sentAt < wait) {
            delay(50)
            if (detector.lastBeepAt >= sentAt) return detector.lastBeepHz
        }
        return 0
    }

    /** Repite el codigo: solo vale si vuelve a pitar en el mismo tono. */
    suspend fun confirms(step: Step, hz: Int): Boolean {
        status = "Oí un pitido: repito para confirmar…"
        delay(800)
        val again = sendAndListen(step, 2500)
        return again > 0 && abs(again - hz) <= 200
    }

    fun show(step: Step, heard: Boolean) {
        found = step.profile
        foundStep = step
        resumeAt = steps.indexOf(step) + 1
        heardKeys = if (heard) setOf(step.key) else emptySet()
        lastSent = step.key
        notice = null
    }

    fun runFrom(start: Int) {
        job?.cancel()
        running = true
        paused = false
        skip = false
        index = start
        job = scope.launch {
            if (auto && micOk) {
                status = "Midiendo el silencio del cuarto…"
                delay(2000)
                if (detector.roomLevel > 1200) {
                    notice = "Hay bastante bulla. Puedes pasar a modo manual."
                    blinkMode++
                }
            }
            while (index < steps.size) {
                while (paused) delay(100)
                val step = steps[index]
                status = if (auto && micOk) "Escuchando…" else "Mira el aire…"
                val wait = (pauseTxt.toLongOrNull() ?: 1200L).coerceIn(700L, 10000L)
                val sentAt = SystemClock.elapsedRealtime()
                send(step.profile, step.key)
                var waited = 0L
                var hz = 0
                while (waited < wait && !skip && hz == 0) {
                    delay(50)
                    if (!paused) waited += 50
                    if (auto && detector.lastBeepAt >= sentAt) hz = detector.lastBeepHz
                }
                if (hz > 0) {
                    if (confirms(step, hz)) {
                        running = false
                        show(step, true)
                        return@launch
                    }
                    // pudo ser el pitido atrasado del codigo anterior
                    val before = steps.getOrNull(index - 1)
                    if (before != null && confirms(before, hz)) {
                        running = false
                        show(before, true)
                        return@launch
                    }
                }
                skip = false
                index++
            }
            running = false
            notice = "Terminó el rango sin respuesta. Acerca el celular al aire, sube la pausa o usa el modo manual."
        }
    }

    fun startSearch() {
        val data = brand ?: return
        val total = data.profiles.size
        val from = fromTxt.toIntOrNull()
        val to = toTxt.toIntOrNull()
        if (from == null || to == null || from < 1 || to < from || from > total) {
            blinkRange++
            return
        }
        notice = null
        found = null
        scope.launch {
            loading = true
            var chosen = data.profiles.filter { it.n in from..to }
            // en "todas" van primero las marcas mas vendidas
            if (allBrands) chosen = Popular.order(ctx, chosen, "ac/") { testKeys(it) }
            val seen = HashSet<String>()
            val list = ArrayList<Step>()
            for (p in chosen) {
                for (k in testKeys(p, airState)) {
                    val sig = p.buttons[k] ?: continue
                    if (seen.add(sig.key)) list.add(Step(p, k))
                }
            }
            steps = list
            loading = false
            if (auto && !micOk) {
                // no se envia nada hasta que la usuaria responda el permiso
                startWhenMic = true
                askMic.launch(Manifest.permission.RECORD_AUDIO)
            } else {
                runFrom(0)
            }
        }
    }

    LaunchedEffect(micOk) {
        if (startWhenMic && micOk) {
            startWhenMic = false
            runFrom(0)
        }
    }

    fun stopSearch() {
        job?.cancel()
        running = false
        paused = false
    }

    fun pick(step: Step) {
        stopSearch()
        show(step, false)
    }

    fun openBrand(b: Brand) {
        scope.launch {
            loading = true
            notice = null
            suggestions = emptyList()
            try {
                val d = Library.brand(ctx, b, dir = "ac/")
                brand = d
                allBrands = b.slug == "todas"
                found = null
                fromTxt = "1"
                toTxt = d.profiles.size.toString()
            } catch (e: Exception) {
                notice = "No se pudo descargar (" + (e.message ?: "error") + "). Revisa tu internet."
            }
            loading = false
        }
    }

    fun searchBrand() {
        if (query.isBlank()) {
            blinkQuery++
            return
        }
        scope.launch {
            loading = true
            notice = null
            suggestions = emptyList()
            brand = null
            try {
                val list = Library.search(Library.index(ctx, dir = "ac/"), query)
                if (list.isEmpty()) {
                    notice = "No encontré esa marca. Prueba con todas las marcas."
                    blinkQuery++
                } else if (list.size == 1) {
                    openBrand(list[0])
                } else {
                    suggestions = list
                }
            } catch (e: Exception) {
                notice = "No se pudo descargar la lista (" + (e.message ?: "error") + "). Revisa tu internet."
            }
            loading = false
        }
    }

    /** Prueba un boton del codigo encontrado y anota si pito. */
    fun tryKey(p: Profile, key: String) {
        lastSent = key
        notice = null
        if (auto && micOk) {
            scope.launch {
                val hz = sendAndListen(Step(p, key), 3000)
                if (hz > 0) heardKeys = heardKeys + key
                else notice = "No oí pitido con “" + key + "”. Mira si el aire reaccionó."
            }
        } else if (!send(p, key)) {
            notice = "No se pudo enviar: ¿el celular tiene emisor IR?"
        }
    }

    BackHandler {
        if (running) stopSearch() else if (found != null) found = null else onBack()
    }

    Column(modifier = Modifier.fillMaxSize()) {
    ScreenHeader("Agregar aire") {
        if (running) stopSearch() else if (found != null) found = null else onBack()
    }
    Column(
        modifier = Modifier
            .weight(1f)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!hasIr) Text("Este celular no tiene emisor IR: no se enviarán señales.")

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .blink(blinkMode)
                .padding(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(if (auto) "Automático: escucho el pitido" else "Manual: tú miras el aire", fontWeight = FontWeight.SemiBold)
                Text(
                    "Puedes cambiarlo en cualquier momento.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = auto,
                onCheckedChange = {
                    auto = it
                    pauseTxt = if (it) "1200" else "2000"
                    if (it && !micOk) askMic.launch(Manifest.permission.RECORD_AUDIO)
                }
            )
        }
        notice?.let { Text(it, color = MaterialTheme.colorScheme.primary) }

        val current = found
        if (current != null) {
            Text("Código " + code4(current.n), fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Text(current.model, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (acKind(current) != null) {
                Text(
                    "Reconocí el formato: al guardarlo tendrás todos los grados, modos y ventilador.",
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Text("Prueba los botones. El pitido solo dice que el aire recibió la señal: mira si hizo lo que dice el botón.")
            for (row in current.buttons.keys.toList().chunked(3)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (k in row) {
                        IrKey(
                            label = k + (if (k in heardKeys) " ✓" else ""),
                            enabled = true,
                            modifier = Modifier
                                .weight(1f)
                                .height(58.dp),
                            container = if (k == lastSent) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.secondaryContainer,
                            content = if (k == lastSent) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onSecondaryContainer,
                            onPress = { tryKey(current, k) }
                        )
                    }
                    for (i in 0 until (3 - row.size)) Spacer(Modifier.weight(1f))
                }
            }
            Button(
                onClick = { saving = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
            ) { Text("Guardar este aire") }
            // otros codigos que responden a la misma senal (cambian sus demas botones)
            val signal = foundStep?.let { it.profile.buttons[it.key]?.key }
            val variants = brand?.profiles?.filter { p ->
                p.buttons.values.any { it.key == signal }
            } ?: emptyList()
            if (variants.size > 1) {
                OutlinedButton(
                    onClick = {
                        val i = variants.indexOfFirst { it.n == current.n }
                        found = variants[(i + 1) % variants.size]
                        heardKeys = emptySet()
                        lastSent = null
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Probar otra variante (" + variants.size + ")") }
            }
            OutlinedButton(
                onClick = {
                    found = null
                    runFrom(resumeAt.coerceAtMost(steps.size))
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("No es este: seguir buscando") }
        } else if (running) {
            val step = steps.getOrNull(index)
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(if (paused) "En pausa" else status)
                    Text(step?.let { code4(it.profile.n) } ?: "…", fontSize = 52.sp, fontWeight = FontWeight.Bold)
                    Text(step?.let { it.key + " · " + it.profile.model } ?: "", textAlign = TextAlign.Center)
                    Text(
                        (index + 1).toString() + " de " + steps.size,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Button(
                onClick = { steps.getOrNull(index)?.let { pick(it) } },
                colors = ButtonDefaults.buttonColors(containerColor = GREEN, contentColor = Color.White),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
            ) { Text("¡Responde!", fontSize = 22.sp, fontWeight = FontWeight.Bold) }
            steps.getOrNull(index - 1)?.let { prev ->
                OutlinedButton(onClick = { pick(prev) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Fue el anterior (" + code4(prev.profile.n) + " " + prev.key + ")")
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { steps.getOrNull(index)?.let { send(it.profile, it.key) } },
                    modifier = Modifier.weight(1f)
                ) { Text("Reenviar") }
                OutlinedButton(onClick = { paused = !paused }, modifier = Modifier.weight(1f)) {
                    Text(if (paused) "Seguir" else "Pausar")
                }
                OutlinedButton(onClick = { skip = true }, modifier = Modifier.weight(1f)) { Text("Siguiente") }
            }
            TextButton(onClick = { stopSearch() }) { Text("Detener la búsqueda") }
        } else {
            if (brand == null) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Marca del aire (ej. LG, Midea)") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .blink(blinkQuery)
            )
            Button(
                onClick = { searchBrand() },
                enabled = !loading,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Text(if (loading) "Descargando…" else "Buscar marca")
            }
            OutlinedButton(
                onClick = { openBrand(Brand("Todas las marcas", "todas", 0)) },
                enabled = !loading,
                modifier = Modifier.fillMaxWidth()
            ) { Text("No sé la marca: probar con todas") }
            for (b in suggestions) {
                OutlinedButton(onClick = { openBrand(b) }, modifier = Modifier.fillMaxWidth()) {
                    Text(b.name + " (" + b.count + " códigos)")
                }
            }
            }
            brand?.let { d ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        d.name + ": " + d.profiles.size + " códigos",
                        modifier = Modifier.weight(1f),
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 18.sp
                    )
                    TextButton(onClick = {
                        brand = null
                        notice = null
                    }) { Text("Cambiar") }
                }
                Row(modifier = Modifier.blink(blinkRange), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = fromTxt,
                        onValueChange = { fromTxt = it.filter { c -> c.isDigit() }.take(4) },
                        label = { Text("Desde") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = toTxt,
                        onValueChange = { toTxt = it.filter { c -> c.isDigit() }.take(4) },
                        label = { Text("Hasta") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
                Text("¿Cómo está tu aire ahora? (así prueba la mitad de códigos)")
                Choices(listOf("Apagado", "Encendido", "No sé"), airState, 3) { airState = it }
                Text("Velocidad")
                val speeds = listOf("1200", "2000", "3000")
                Choices(listOf("Rápido", "Normal", "Lento"), speeds.indexOf(pauseTxt), 3) { pauseTxt = speeds[it] }
                Button(
                    onClick = { startSearch() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                ) { Text("Iniciar búsqueda", fontSize = 18.sp) }
                Text(
                    "Apunta el celular al aire.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(24.dp))
    }
    }

    val toSave = found
    if (saving && toSave != null) {
        AlertDialog(
            onDismissRequest = { saving = false },
            properties = DialogProperties(dismissOnClickOutside = false),
            title = { Text("Guardar código " + code4(toSave.n)) },
            text = {
                OutlinedTextField(
                    value = saveName,
                    onValueChange = { saveName = it },
                    singleLine = true,
                    label = { Text("Nombre (ej. Aire dormitorio)") },
                    modifier = Modifier.blink(blinkName)
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (saveName.isBlank()) {
                        blinkName++
                    } else {
                        val brandName = if (brand?.name == "Todas las marcas") {
                            toSave.model.substringBefore(" · ")
                        } else {
                            brand?.name ?: ""
                        }
                        // suma los botones de otros codigos de la marca que usan la misma senal de prueba
                        val mine = testKeys(toSave).mapNotNull { toSave.buttons[it]?.key }.toSet()
                        val merged = LinkedHashMap(toSave.buttons)
                        val added = HashSet<String>()
                        for (other in brand?.profiles ?: emptyList()) {
                            if (other.buttons.values.none { it.key in mine }) continue
                            for ((k, v) in other.buttons) {
                                if (k !in merged) {
                                    merged[k] = v
                                    added.add(k)
                                }
                            }
                        }
                        val full = Profile(toSave.n, toSave.model, merged, toSave.filled + added)
                        store.save(store.load() + SavedTv(System.currentTimeMillis(), saveName.trim(), brandName, full))
                        saving = false
                        onSaved()
                    }
                }) { Text("Guardar") }
            },
            dismissButton = { TextButton(onClick = { saving = false }) { Text("Cancelar") } }
        )
    }
}

/** Botonera de un aire guardado. */
@Composable
fun AcRemoteScreen(ac: SavedTv, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val detector = remember { BeepDetector() }
    val scope = rememberCoroutineScope()
    var listen by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }

    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        listen = ok
    }
    DisposableEffect(listen) {
        if (listen && !detector.start()) listen = false
        onDispose { detector.stop() }
    }
    BackHandler { onBack() }

    fun fire(s: Signal, key: String) {
        val sentAt = SystemClock.elapsedRealtime()
        if (!IrEngine.send(ctx, s)) {
            msg = "No se pudo enviar: ¿el celular tiene emisor IR?"
            return
        }
        msg = "Enviado: " + key
        if (listen) {
            scope.launch {
                delay(3000)
                msg = if (detector.lastBeepAt >= sentAt) "✓ El aire pitó: " + key else "No oí pitido: " + key
            }
        }
    }

    fun press(key: String) {
        ac.profile.buttons[key]?.let { fire(it, key) }
    }

    val kind = remember(ac.id) { acKind(ac.profile) }
    var showOwn by remember { mutableStateOf(false) }
    val keys = ac.profile.buttons.keys.toList()
    val powerKeys = keys.filter { it == "Encender" || it == "Apagar" || it == "Encender/Apagar" }
    val tempKeys = keys.filter { it == "Temp +" || it == "Temp −" }.sortedBy { it != "Temp −" }
    val fixed = Regex("^(Frío|Calor|Seco|Auto) (\\d{2})°$")
    val degrees = keys.filter { fixed.matches(it) }.groupBy { it.substringBefore(' ') }
    val others = keys.filter { it !in powerKeys && it !in tempKeys && !fixed.matches(it) }

    Column(modifier = Modifier.fillMaxSize()) {
        RemoteHeader(
            title = ac.name,
            subtitle = ac.brand + " · código " + code4(ac.profile.n),
            status = msg,
            onBack = onBack
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (kind != null) {
                AcPanel(ac.id, kind, ::fire)
                TextButton(onClick = { showOwn = !showOwn }) {
                    Text(if (showOwn) "Ocultar botones del código" else "Más botones del código")
                }
            }
            if (kind == null || showOwn) {
                AcKeys(powerKeys, 2, 72, ::press)
                AcKeys(tempKeys, 2, 72, ::press)
                AcKeys(others, 2, 60, ::press)
                for ((mode, list) in degrees) {
                    Text(mode, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                    AcKeys(list.sorted(), 4, 56, ::press) { it.substringAfter(' ') }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Escuchar el pitido", modifier = Modifier.weight(1f))
                Switch(
                    checked = listen,
                    onCheckedChange = {
                        if (it && ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                            askMic.launch(Manifest.permission.RECORD_AUDIO)
                        } else {
                            listen = it
                        }
                    }
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** Filas de botones del aire. Verde enciende y rojo apaga. */
@Composable
private fun AcKeys(
    keys: List<String>,
    columns: Int,
    height: Int,
    press: (String) -> Unit,
    label: (String) -> String = { it }
) {
    for (row in keys.chunked(columns)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            for (k in row) {
                val on = k == "Encender" || k == "Encender/Apagar"
                IrKey(
                    label = label(k),
                    enabled = true,
                    modifier = Modifier
                        .weight(1f)
                        .height(height.dp),
                    container = when {
                        on -> GREEN
                        k == "Apagar" -> RED
                        else -> MaterialTheme.colorScheme.secondaryContainer
                    },
                    content = if (on || k == "Apagar") Color.White
                    else MaterialTheme.colorScheme.onSecondaryContainer,
                    onPress = { press(k) }
                )
            }
            // completa la fila para que todos midan lo mismo (un boton solo ocupa todo el ancho)
            if (keys.size > 1) for (i in 0 until (columns - row.size)) Spacer(Modifier.weight(1f))
        }
    }
}
