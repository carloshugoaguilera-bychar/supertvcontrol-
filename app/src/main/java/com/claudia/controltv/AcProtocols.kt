package com.claudia.controltv

/**
 * Formatos de aire conocidos (sin Android). El control de un aire manda todo el estado junto
 * (modo, grados y ventilador), asi que si reconocemos el formato podemos generar cualquier combinacion.
 * Constantes tomadas de la documentacion de IRremoteESP8266.
 */
enum class AcFamily(val label: String, val minTemp: Int, val maxTemp: Int) {
    COOLIX("Coolix / Midea", 17, 30),
    MIDEA("Midea", 17, 30),
    GREE("Gree", 16, 30),
    LG("LG", 16, 30),
    LG2("LG", 16, 30)
}

/** mode: 0 frio, 1 calor, 2 seco, 3 auto, 4 ventilar. fan: 0 auto, 1 bajo, 2 medio, 3 alto. */
data class AcState(
    val mode: Int = 0,
    val temp: Int = 24,
    val fan: Int = 0,
    val swing: Boolean = false,
    val turbo: Boolean = false,
    val light: Boolean = true,
    val sleep: Boolean = false
)

object AcProtocols {

    // ---------- Reconocer ----------

    /** Devuelve el formato de una senal cruda, o null si no es uno de los conocidos. */
    fun detect(d: IntArray): AcFamily? {
        if (d.size >= 199 && d[0] in 3900..5200 && d[1] in 3800..5000) {
            val a = msb(d, 2, 48)
            if ((0..2).all { byteAt(a, 5 - it * 2) xor byteAt(a, 4 - it * 2) == 0xFF }) return AcFamily.COOLIX
            val b = msb(d, 102, 48)
            if (a xor b == 0xFFFFFFFFFFFFL) return AcFamily.MIDEA
            return null
        }
        if (d.size >= 139 && d[0] in 8300..9800 && d[1] in 3900..5000 && d[73] in 15000..23000) {
            val s = greeBytes(d)
            return if (s[3] and 0xF0 == 0x50 && greeSum(s) == s[7] shr 4) AcFamily.GREE else null
        }
        if (d.size in 59..61) {
            val v = msb(d, 2, 28)
            if (v shr 20 != 0x88L || lgSum(v) != (v and 0xF).toInt()) return null
            if (d[0] in 7500..9500 && d[1] in 3700..4700) return AcFamily.LG
            if (d[0] in 2900..3600 && d[1] in 9000..10500) return AcFamily.LG2
        }
        return null
    }

    private fun msb(d: IntArray, from: Int, bits: Int): Long {
        var v = 0L
        for (i in 0 until bits) v = (v shl 1) or (if (d[from + 2 * i + 1] > 1100) 1L else 0L)
        return v
    }

    private fun byteAt(v: Long, i: Int): Int = ((v shr (8 * i)) and 0xFF).toInt()

    /** Gree manda cada byte empezando por el bit mas bajo, en dos bloques de 4 bytes. */
    fun greeBytes(d: IntArray): IntArray = IntArray(8) { n ->
        val start = if (n < 4) 2 + n * 16 else 2 + 70 + 2 + (n - 4) * 16
        var b = 0
        for (i in 0 until 8) if (d[start + 2 * i + 1] > 1100) b = b or (1 shl i)
        b
    }

    // ---------- Codigos de cada formato ----------

    private val COOLIX_TEMP = intArrayOf(0, 1, 3, 2, 6, 7, 5, 4, 12, 13, 9, 8, 10, 11)

    fun coolixCode(s: AcState): Int {
        val t = COOLIX_TEMP[s.temp.coerceIn(17, 30) - 17] shl 4
        val fan = intArrayOf(5, 4, 2, 1)[s.fan]
        val cool = (fan shl 5) or 0x1F
        // en seco y auto el ventilador lo decide el aire
        val (b1, b2) = when (s.mode) {
            1 -> cool to (t or 0x0C)
            2 -> 0x1F to (t or 0x04)
            3 -> 0x1F to (t or 0x08)
            4 -> cool to 0xE4
            else -> cool to t
        }
        return (0xB2 shl 16) or (b1 shl 8) or b2
    }

    /** Estado Midea de una senal real, para copiar los detalles de ese modelo. */
    fun mideaRead(d: IntArray): Long = msb(d, 2, 48)

    /** tpl = estado de una senal real del mismo aire (o null). */
    fun mideaCode(s: AcState, power: Boolean, tpl: Long? = null): Long {
        val mode = intArrayOf(0, 3, 1, 2, 4)[s.mode]
        val fan = if (s.mode == 2 || s.mode == 3) 0 else s.fan
        // solo sirve de molde un mensaje normal (A1)
        val base = if (tpl != null && byteAt(tpl, 5) == 0xA1) tpl else null
        val b4 = (if (power) 0x80 else 0) or (fan shl 3) or mode or
            (if (base != null) byteAt(base, 4) and 0x20 else 0)
        val c = s.temp.coerceIn(17, 30)
        val extra = if (base != null) byteAt(base, 3) and 0x60 else 0
        // algunos controles trabajan en Fahrenheit (bit 0x20)
        val t = if (extra and 0x20 != 0) (c * 9 + 162) / 5 - 62 else c - 17
        val b3 = extra or t
        val body = (0xA1L shl 40) or (b4.toLong() shl 32) or (b3.toLong() shl 24) or 0xFFFF00L
        var sum = 0
        for (i in 1..5) sum += reverse8(byteAt(body, i))
        return body or reverse8((256 - (sum and 0xFF)) and 0xFF).toLong()
    }

    private fun reverse8(v: Int): Int {
        var out = 0
        for (i in 0 until 8) if (v and (1 shl i) != 0) out = out or (1 shl (7 - i))
        return out
    }

    fun greeState(s: AcState, power: Boolean, tpl: IntArray? = null): IntArray {
        val mode = intArrayOf(1, 4, 2, 0, 3)[s.mode]
        val fan = if (s.mode == 2) 1 else s.fan
        val temp = if (s.mode == 3) 25 else s.temp.coerceIn(16, 30)
        val b = tpl?.copyOf() ?: intArrayOf(0, 0, 0x20, 0x50, 0, 0x20, 0, 0)
        // algunos modelos repiten el encendido en el bit 0x40 del tercer byte y otros no
        val mirrors = tpl == null || tpl[0] and 0x08 == 0 || tpl[2] and 0x40 != 0
        b[0] = mode or (if (power) 0x08 else 0) or (fan shl 4) or
            (if (s.swing) 0x40 else 0) or (if (s.sleep) 0x80 else 0)
        b[1] = temp - 16
        b[2] = (if (s.turbo) 0x10 else 0) or (if (s.light) 0x20 else 0) or
            (if (power && mirrors) 0x40 else 0) or (b[2] and 0x80)
        b[3] = 0x50 or (b[3] and 0x0B)
        b[4] = (b[4] and 0xF0) or (if (s.swing) 0x01 else 0x00)
        b[7] = (b[7] and 0x0F) or (greeSum(b) shl 4)
        return b
    }

    fun greeSum(b: IntArray): Int {
        var sum = 10
        for (i in 0..3) sum += b[i] and 0x0F
        for (i in 4..6) sum += b[i] shr 4
        return sum and 0x0F
    }

    /** fresh = el aire estaba apagado (LG usa un bit distinto al encender y al cambiar). */
    fun lgCode(s: AcState, fresh: Boolean): Long {
        val mode = intArrayOf(0, 4, 1, 3, 2)[s.mode] or (if (fresh) 0 else 8)
        val temp = s.temp.coerceIn(16, 30) - 15
        val fan = intArrayOf(5, 1, 2, 4)[s.fan]
        val v = (0x88L shl 20) or (mode.toLong() shl 12) or (temp.toLong() shl 8) or (fan.toLong() shl 4)
        return v or lgSum(v).toLong()
    }

    private fun lgSum(v: Long): Int {
        var sum = 0
        for (i in 1..4) sum += ((v shr (4 * i)) and 0xF).toInt()
        return sum and 0xF
    }

    // ---------- Armar los pulsos ----------

    private fun ArrayList<Int>.bits(v: Long, count: Int, mark: Int, one: Int, zero: Int, lowFirst: Boolean = false) {
        for (i in 0 until count) {
            val bit = if (lowFirst) i else count - 1 - i
            add(mark)
            add(if ((v shr bit) and 1L == 1L) one else zero)
        }
    }

    private fun coolixPulses(code: Int): IntArray {
        val p = ArrayList<Int>()
        repeat(2) {
            p.add(4692); p.add(4416)
            for (shift in intArrayOf(16, 8, 0)) {
                val b = (code shr shift) and 0xFF
                p.bits(b.toLong(), 8, 552, 1656, 552)
                p.bits((b xor 0xFF).toLong(), 8, 552, 1656, 552)
            }
            p.add(552); p.add(5244)
        }
        return p.toIntArray()
    }

    private fun mideaPulses(code: Long): IntArray {
        val p = ArrayList<Int>()
        for (value in longArrayOf(code, code xor 0xFFFFFFFFFFFFL)) {
            p.add(4480); p.add(4480)
            p.bits(value, 48, 560, 1680, 560)
            p.add(560); p.add(5600)
        }
        return p.toIntArray()
    }

    private fun greePulses(b: IntArray): IntArray {
        val p = ArrayList<Int>()
        p.add(9000); p.add(4500)
        for (i in 0..3) p.bits(b[i].toLong(), 8, 620, 1600, 540, lowFirst = true)
        p.bits(2L, 3, 620, 1600, 540, lowFirst = true)
        p.add(620); p.add(19980)
        for (i in 4..7) p.bits(b[i].toLong(), 8, 620, 1600, 540, lowFirst = true)
        p.add(620); p.add(19980)
        return p.toIntArray()
    }

    private fun lgPulses(code: Long, second: Boolean): IntArray {
        val p = ArrayList<Int>()
        p.add(if (second) 3200 else 8500); p.add(if (second) 9900 else 4250)
        val mark = if (second) 480 else 550
        p.bits(code, 28, mark, 1600, 550)
        p.add(mark); p.add(39750)
        return p.toIntArray()
    }

    // ---------- Lo que usa la app ----------

    /** Pulsos para dejar el aire encendido en ese estado. tpl = senal real del mismo aire. */
    fun on(f: AcFamily, s: AcState, fresh: Boolean, tpl: IntArray? = null): IntArray = when (f) {
        AcFamily.COOLIX -> coolixPulses(coolixCode(s))
        AcFamily.MIDEA -> mideaPulses(mideaCode(s, true, tpl?.let { mideaRead(it) }))
        AcFamily.GREE -> greePulses(greeState(s, true, tpl?.let { greeBytes(it) }))
        AcFamily.LG -> lgPulses(lgCode(s, fresh), false)
        AcFamily.LG2 -> lgPulses(lgCode(s, fresh), true)
    }

    fun off(f: AcFamily, s: AcState, tpl: IntArray? = null): IntArray = when (f) {
        AcFamily.COOLIX -> coolixPulses(0xB27BE0)
        AcFamily.MIDEA -> mideaPulses(mideaCode(s, false, tpl?.let { mideaRead(it) }))
        AcFamily.GREE -> greePulses(greeState(s, false, tpl?.let { greeBytes(it) }))
        AcFamily.LG -> lgPulses(0x88C0051L, false)
        AcFamily.LG2 -> lgPulses(0x88C0051L, true)
    }

    /** Botones sueltos de cada formato. En Gree van dentro del estado (ver AcState). */
    fun extras(f: AcFamily): List<Pair<String, IntArray>> = when (f) {
        AcFamily.COOLIX -> listOf(
            "Swing" to coolixPulses(0xB26BE0),
            "Turbo" to coolixPulses(0xB5F5A2),
            "Luz" to coolixPulses(0xB5F5A5),
            "Sleep" to coolixPulses(0xB2E003)
        )
        AcFamily.MIDEA -> listOf(
            "Swing" to mideaPulses(0xA202FFFFFF7EL),
            "Turbo" to mideaPulses(0xA209FFFFFF74L),
            "Luz" to mideaPulses(0xA208FFFFFF75L)
        )
        AcFamily.GREE -> emptyList()
        AcFamily.LG -> listOf("Swing" to lgPulses(0x8810001L, false), "Luz" to lgPulses(0x88C00A6L, false))
        AcFamily.LG2 -> listOf("Swing" to lgPulses(0x8810001L, true), "Luz" to lgPulses(0x88C00A6L, true))
    }
}
