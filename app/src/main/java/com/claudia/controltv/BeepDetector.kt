package com.claudia.controltv

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.SystemClock
import kotlin.concurrent.thread

/** Escucha el microfono y anota cuando oye un pitido. El audio se analiza al momento y no se guarda. */
class BeepDetector {
    /** Momento (SystemClock.elapsedRealtime) en que empezo el ultimo pitido oido. */
    @Volatile var lastBeepAt = 0L
        private set

    /** Frecuencia del ultimo pitido oido. */
    @Volatile var lastBeepHz = 0
        private set

    /** Volumen del cuarto, para avisar si hay mucha bulla. */
    @Volatile var roomLevel = 0.0
        private set

    @Volatile private var running = false
    private var worker: Thread? = null

    /** Empieza a escuchar. Devuelve false si el microfono no se pudo abrir. */
    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        if (running) return true
        val rate = 44100
        val size = 1024
        val record = try {
            val min = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION, // sin filtros que borren tonos
                rate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                maxOf(min, size * 8)
            )
        } catch (e: Exception) {
            return false
        }
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            return false
        }
        try {
            record.startRecording()
        } catch (e: Exception) {
            record.release()
            return false
        }
        running = true
        worker = thread(name = "beep") {
            val analyzer = BeepAnalyzer(rate, size)
            val buffer = ShortArray(size)
            var smooth = 0.0
            while (running) {
                var got = 0
                while (got < size && running) {
                    val n = record.read(buffer, got, size - got)
                    if (n <= 0) break
                    got += n
                }
                if (got < size) break
                val hz = analyzer.feed(buffer)
                smooth += (analyzer.level - smooth) * 0.05
                roomLevel = smooth
                if (hz > 0) {
                    lastBeepHz = hz
                    lastBeepAt = SystemClock.elapsedRealtime() - 70L // el pitido empezo ~3 bloques antes
                }
            }
            try {
                record.stop()
            } catch (e: Exception) {
                // ya estaba detenido
            }
            record.release()
        }
        return true
    }

    fun stop() {
        running = false
        worker?.join(300)
        worker = null
    }
}
