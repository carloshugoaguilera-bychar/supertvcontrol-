package com.claudia.controltv

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Reconoce el "pii" de un aire acondicionado en bloques de audio.
 * Un pitido es un tono puro (casi toda la energia en una sola frecuencia), bastante mas fuerte
 * que el ruido del cuarto y que dura unos milisegundos. Voces, golpes y ruido son "anchos" y se ignoran.
 * No usa nada de Android para poder probarse aparte.
 */
class BeepAnalyzer(private val sampleRate: Int, private val size: Int = 1024) {
    private val window = DoubleArray(size) { 0.5 - 0.5 * cos(2.0 * PI * it / (size - 1)) }
    private val re = DoubleArray(size)
    private val im = DoubleArray(size)
    private val power = DoubleArray(size / 2)
    private val floor = DoubleArray(size / 2)
    private var floorFrames = 0
    private var runBin = -1
    private var runLength = 0

    private val lowBin = bin(150)
    private val highBin = bin(8000).coerceAtMost(size / 2 - 3)
    private val beepLow = bin(1200)
    private val beepHigh = bin(6000).coerceAtMost(size / 2 - 3)

    private fun bin(hz: Int): Int = hz * size / sampleRate

    /** Volumen promedio (RMS) del ultimo bloque. */
    var level = 0.0
        private set

    /** Devuelve la frecuencia en Hz la primera vez que reconoce un pitido; si no, 0. */
    fun feed(samples: ShortArray): Int {
        var sum = 0.0
        for (i in 0 until size) {
            val v = samples[i].toDouble()
            sum += v * v
            re[i] = v * window[i]
            im[i] = 0.0
        }
        level = sqrt(sum / size)
        fft()
        for (i in 0 until size / 2) power[i] = re[i] * re[i] + im[i] * im[i]

        var total = 0.0
        for (i in lowBin..highBin) total += power[i]
        var peak = beepLow
        for (i in beepLow..beepHigh) if (power[i] > power[peak]) peak = i
        var around = 0.0
        for (i in peak - 2..peak + 2) around += power[i]

        val pure = total > 0 && around / total > 0.45
        val loud = floorFrames > 0 && power[peak] > 20.0 * floor[peak] && level > 60.0
        if (pure && loud) {
            if (runBin >= 0 && abs(peak - runBin) <= 2) runLength++ else {
                runBin = peak
                runLength = 1
            }
            if (runLength == 3) return peak * sampleRate / size
        } else {
            runBin = -1
            runLength = 0
            // aprende el ruido del cuarto
            val k = if (floorFrames < 40) 1.0 / (floorFrames + 1) else 0.03
            for (i in 0 until size / 2) floor[i] += (power[i] - floor[i]) * k
            floorFrames++
        }
        return 0
    }

    /** FFT radix-2 en el mismo arreglo. */
    private fun fft() {
        var j = 0
        for (i in 1 until size) {
            var bit = size shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j or bit
            if (i < j) {
                re[i] = re[j].also { re[j] = re[i] }
                im[i] = im[j].also { im[j] = im[i] }
            }
        }
        var len = 2
        while (len <= size) {
            val angle = -2.0 * PI / len
            val wr = cos(angle)
            val wi = sin(angle)
            var start = 0
            while (start < size) {
                var cr = 1.0
                var ci = 0.0
                for (k in 0 until len / 2) {
                    val a = start + k
                    val b = a + len / 2
                    val tr = re[b] * cr - im[b] * ci
                    val ti = re[b] * ci + im[b] * cr
                    re[b] = re[a] - tr
                    im[b] = im[a] - ti
                    re[a] += tr
                    im[a] += ti
                    val nr = cr * wr - ci * wi
                    ci = cr * wi + ci * wr
                    cr = nr
                }
                start += len
            }
            len = len shl 1
        }
    }
}
