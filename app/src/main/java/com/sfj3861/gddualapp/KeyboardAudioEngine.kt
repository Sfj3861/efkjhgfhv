package com.sfj3861.gddualapp

import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Process
import com.pedro.encoder.Frame
import com.pedro.encoder.input.audio.CustomAudioEffect
import com.pedro.encoder.input.audio.GetMicrophoneData
import com.pedro.encoder.input.audio.MicrophoneManager
import com.pedro.library.util.sources.audio.AudioSource
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

data class KeyboardAudioSettings(
    val gainDb: Float = 0f,
    val bass: Float = 0f,
    val treble: Float = 0f,
    val gateDb: Float = -54f
)

data class KeyboardAudioMetrics(
    val levelDb: Float = -90f,
    val peakDb: Float = -90f,
    val attacksPerSecond: Float = 0f
)

/** Applies a light, low-latency tone-shaping chain directly to microphone PCM before encoding. */
class KeyboardAudioProcessor : CustomAudioEffect() {
    @Volatile var settings = KeyboardAudioSettings()
    @Volatile var metrics = KeyboardAudioMetrics()
        private set

    private var lowLeft = 0f
    private var lowRight = 0f
    private var previousEnvelope = 0f
    private var lastAttackMs = 0L
    private var attackCount = 0
    private var metricWindowStart = System.nanoTime()

    override fun process(pcmBuffer: ByteArray): ByteArray {
        val config = settings
        val gain = Math.pow(10.0, config.gainDb.coerceIn(-12f, 18f).toDouble() / 20.0).toFloat()
        val bassGain = config.bass.coerceIn(-12f, 12f) / 12f
        val trebleGain = config.treble.coerceIn(-12f, 12f) / 12f
        val gate = Math.pow(10.0, config.gateDb.coerceIn(-90f, -18f).toDouble() / 20.0).toFloat()
        var sumSquares = 0.0
        var peak = 0f
        var index = 0
        var sampleCount = 0
        val nowMs = System.nanoTime() / 1_000_000L

        while (index + 1 < pcmBuffer.size) {
            val raw = ((pcmBuffer[index].toInt() and 0xff) or (pcmBuffer[index + 1].toInt() shl 8)).toShort().toInt()
            val input = raw / 32768f
            // A gentle one-pole low-pass isolates the low-frequency component for bass shaping.
            lowLeft += 0.16f * (input - lowLeft)
            val low = lowLeft
            val high = input - low
            var output = (input + low * bassGain * 1.15f + high * trebleGain * 0.85f) * gain
            if (abs(input) < gate) output *= 0.12f
            // Soft limiter prevents harsh clipping while retaining keyboard transients.
            output = (output / (1f + abs(output) * 0.35f)).coerceIn(-1f, 1f)

            val out = (output * 32767f).toInt().coerceIn(-32768, 32767)
            pcmBuffer[index] = (out and 0xff).toByte()
            pcmBuffer[index + 1] = ((out shr 8) and 0xff).toByte()
            sumSquares += input.toDouble() * input
            peak = max(peak, abs(input))
            sampleCount++
            index += 2
        }

        val rms = if (sampleCount == 0) 0f else sqrt(sumSquares / sampleCount).toFloat()
        val levelDb = if (rms > 0f) (20f * kotlin.math.log10(rms)).coerceIn(-90f, 0f) else -90f
        val peakDb = if (peak > 0f) (20f * kotlin.math.log10(peak)).coerceIn(-90f, 0f) else -90f
        val envelope = rms
        if (envelope > 0.012f && previousEnvelope < 0.008f && nowMs - lastAttackMs > 65L) {
            attackCount++
            lastAttackMs = nowMs
        }
        previousEnvelope = envelope
        val elapsed = System.nanoTime() - metricWindowStart
        if (elapsed >= 1_000_000_000L) {
            metrics = KeyboardAudioMetrics(levelDb, peakDb, attackCount * 1_000_000_000f / elapsed)
            attackCount = 0
            metricWindowStart = System.nanoTime()
        } else {
            metrics = metrics.copy(levelDb = levelDb, peakDb = peakDb)
        }
        return pcmBuffer
    }
}

/** AudioSource wrapper that exposes RootEncoder's PCM hook for real-time processing. */
class ProcessedMicrophoneSource : AudioSource(), GetMicrophoneData {
    private val microphone = MicrophoneManager(this)
    val processor = KeyboardAudioProcessor()

    override fun create(sampleRate: Int, isStereo: Boolean, echoCanceler: Boolean, noiseSuppressor: Boolean): Boolean {
        val created = microphone.createMicrophone(sampleRate, isStereo, echoCanceler, noiseSuppressor)
        if (created) microphone.setCustomAudioEffect(processor)
        return created
    }

    override fun start(getMicrophoneData: GetMicrophoneData) {
        this.getMicrophoneData = getMicrophoneData
        if (!isRunning()) microphone.start()
    }

    override fun stop() {
        if (isRunning()) {
            getMicrophoneData = null
            microphone.stop()
        }
    }

    override fun isRunning(): Boolean = microphone.isRunning
    override fun release() {}
    override fun getMaxInputSize(): Int = microphone.maxInputSize
    override fun setMaxInputSize(size: Int) { microphone.maxInputSize = size }
    override fun inputPCMData(frame: Frame) { getMicrophoneData?.inputPCMData(frame) }
}

/** Captures a short live sample for the analyzer screen; it never stores or uploads audio. */
class KeyboardAudioAnalyzer {
    @Volatile private var running = false
    private var recorder: AudioRecord? = null
    private var worker: Thread? = null

    fun start(onMetrics: (KeyboardAudioMetrics) -> Unit) {
        check(!running) { "El analizador ya está activo" }
        val rate = 44100
        val minBuffer = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        require(minBuffer > 0) { "El dispositivo no permite iniciar el analizador de audio" }
        val audioRecord = AudioRecord(
            MediaRecorder.AudioSource.MIC, rate, AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT, max(minBuffer * 2, 4096)
        )
        check(audioRecord.state == AudioRecord.STATE_INITIALIZED) { "No se pudo inicializar el micrófono" }
        recorder = audioRecord
        running = true
        audioRecord.startRecording()
        worker = Thread {
            Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
            val buffer = ShortArray(1024)
            var previous = 0f
            var attacks = 0
            var lastAttack = 0L
            var windowStart = System.nanoTime()
            while (running) {
                val count = audioRecord.read(buffer, 0, buffer.size)
                if (count <= 0) continue
                var squares = 0.0
                var peak = 0f
                for (i in 0 until count) {
                    val value = buffer[i] / 32768f
                    val magnitude = abs(value)
                    squares += value.toDouble() * value
                    peak = max(peak, magnitude)
                }
                val rms = sqrt(squares / count).toFloat()
                val now = System.nanoTime()
                if (rms > 0.012f && previous < 0.008f && now / 1_000_000L - lastAttack > 65L) {
                    attacks++
                    lastAttack = now / 1_000_000L
                }
                previous = rms
                val elapsed = now - windowStart
                if (elapsed >= 1_000_000_000L) {
                    val level = if (rms > 0f) 20f * kotlin.math.log10(rms) else -90f
                    val peakLevel = if (peak > 0f) 20f * kotlin.math.log10(peak) else -90f
                    onMetrics(KeyboardAudioMetrics(level.coerceAtLeast(-90f), peakLevel.coerceAtLeast(-90f), attacks * 1_000_000_000f / elapsed))
                    attacks = 0
                    windowStart = now
                }
            }
        }.apply { name = "GDDualKeyboardAnalyzer"; start() }
    }

    fun stop() {
        running = false
        try { recorder?.stop() } catch (_: Exception) {}
        try { worker?.join(350) } catch (_: InterruptedException) { Thread.currentThread().interrupt() }
        try { recorder?.release() } catch (_: Exception) {}
        recorder = null
        worker = null
    }
}
