package com.example.engine

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.sqrt

/**
 * Samples local microphone RMS amplitude (only when user grants RECORD_AUDIO and toggles mic)
 * to drive real multiplayer voice-activity indicators.
 */
class VoiceActivityMonitor(private val onVoiceLevel: (Boolean) -> Unit) {
    private val running = AtomicBoolean(false)
    private var thread: Thread? = null
    private var recorder: AudioRecord? = null

    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        if (!running.compareAndSet(false, true)) return true
        val sampleRate = 8000
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(1024)

        val rec = runCatching {
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf
            )
        }.getOrNull()

        if (rec == null || rec.state != AudioRecord.STATE_INITIALIZED) {
            rec?.release()
            running.set(false)
            return false
        }

        recorder = rec
        runCatching { rec.startRecording() }.onFailure {
            rec.release()
            recorder = null
            running.set(false)
            return false
        }

        thread = Thread({
            val buf = ShortArray(512)
            var lastActive = false
            while (running.get()) {
                val read = runCatching { rec.read(buf, 0, buf.size) }.getOrDefault(0)
                if (read > 0) {
                    var sum = 0.0
                    for (i in 0 until read) {
                        val s = buf[i].toDouble()
                        sum += s * s
                    }
                    val rms = sqrt(sum / read)
                    val active = rms > 1200.0
                    if (active != lastActive) {
                        lastActive = active
                        onVoiceLevel(active)
                    }
                }
                Thread.sleep(100)
            }
            if (lastActive) onVoiceLevel(false)
        }, "DesaKelam-VoiceMonitor").apply {
            isDaemon = true
            start()
        }
        return true
    }

    fun stop() {
        running.set(false)
        thread?.interrupt()
        thread = null
        runCatching {
            recorder?.stop()
            recorder?.release()
        }
        recorder = null
        onVoiceLevel(false)
    }
}
