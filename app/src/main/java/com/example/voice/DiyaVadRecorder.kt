package com.example.voice

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.sqrt

/**
 * Fallback Energy-VAD 16kHz PCM recorder used seamlessly when Android SpeechRecognizer
 * is unavailable or returns repeated ROM/service errors.
 */
object DiyaVadRecorder {
    private const val TAG = "DiyaVadRecorder"

    @SuppressLint("MissingPermission")
    suspend fun captureSingleUtteranceWav(
        context: Context,
        vadSensitivity: Float = 0.55f,
        maxRecordMs: Long = 22_000L,
        onAmplitude: (Float) -> Unit,
        shouldAbort: () -> Boolean = { false },
    ): ByteArray? = withContext(Dispatchers.IO) {
        val hasMic = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) return@withContext null

        val sampleRate = 16000
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(3200)

        var recorder = createBestRecorder(sampleRate, minBuf * 2) ?: return@withContext null
        val sessionId = recorder.audioSessionId
        val ns = if (NoiseSuppressor.isAvailable()) runCatching { NoiseSuppressor.create(sessionId)?.apply { enabled = true } }.getOrNull() else null
        val agc = if (AutomaticGainControl.isAvailable()) runCatching { AutomaticGainControl.create(sessionId)?.apply { enabled = true } }.getOrNull() else null
        val aec = if (AcousticEchoCanceler.isAvailable()) runCatching { AcousticEchoCanceler.create(sessionId)?.apply { enabled = true } }.getOrNull() else null

        val frameShorts = ShortArray(480) // 30ms @ 16kHz for responsive speech detection
        val frameBytes = ByteArray(960)
        val preRoll = ArrayDeque<ByteArray>(16)
        val pcmOut = ByteArrayOutputStream()

        val baseThreshold = (0.014f - (vadSensitivity.coerceIn(0.1f, 0.95f) * 0.009f)).coerceIn(0.005f, 0.014f)
        var noiseFloor = 0.0035f
        var calibratedFrames = 0
        var speechStarted = false
        var speechFrames = 0
        var silenceMs = 0L
        var zeroFrames = 0
        var switchedToMic = false
        val startMs = System.currentTimeMillis()
        var speechStartMs = 0L

        try {
            recorder.startRecording()
            while (currentCoroutineContext().isActive && !shouldAbort()) {
                val read = recorder.read(frameShorts, 0, frameShorts.size)
                if (read <= 0) continue

                var sumSq = 0.0
                for (i in 0 until read) {
                    val s = frameShorts[i]
                    sumSq += s.toDouble() * s.toDouble()
                    frameBytes[i * 2] = (s.toInt() and 0xff).toByte()
                    frameBytes[i * 2 + 1] = ((s.toInt() shr 8) and 0xff).toByte()
                }
                val rms = (sqrt(sumSq / read) / 32768.0).toFloat()

                if (rms < 0.00025f) {
                    zeroFrames++
                    if (zeroFrames >= 20 && !switchedToMic) {
                        switchedToMic = true
                        runCatching { recorder.stop(); recorder.release() }
                        val micRec = createSourceRecorder(MediaRecorder.AudioSource.MIC, sampleRate, minBuf * 2)
                        if (micRec != null) {
                            recorder = micRec
                            recorder.startRecording()
                            zeroFrames = 0
                            continue
                        }
                    }
                } else {
                    zeroFrames = 0
                }

                if (!speechStarted && calibratedFrames < 4) {
                    noiseFloor = (((noiseFloor * calibratedFrames) + rms) / (calibratedFrames + 1)).coerceAtMost(0.022f)
                    calibratedFrames++
                }

                val startThresh = maxOf(baseThreshold, noiseFloor * 1.45f).coerceAtMost(0.048f)
                val sustainThresh = maxOf(baseThreshold * 0.50f, noiseFloor * 1.15f).coerceAtMost(0.032f)

                onAmplitude(if (rms > noiseFloor * 1.15f) (rms * 14f).coerceIn(0.06f, 1.0f) else 0.03f)

                val chunkCopy = frameBytes.copyOf(read * 2)
                if (!speechStarted) {
                    if (preRoll.size >= 16) preRoll.removeFirst() // 480ms pre-roll so starting words are never clipped
                    preRoll.addLast(chunkCopy)
                    if (calibratedFrames >= 3 && rms >= startThresh) {
                        speechStarted = true
                        speechStartMs = System.currentTimeMillis()
                        speechFrames = 1
                        silenceMs = 0L
                        preRoll.forEach { pcmOut.write(it) }
                        preRoll.clear()
                    } else if (System.currentTimeMillis() - startMs > 6_500L) {
                        return@withContext null
                    }
                } else {
                    pcmOut.write(chunkCopy)
                    if (rms >= sustainThresh) {
                        speechFrames++
                        silenceMs = 0L
                    } else {
                        silenceMs += 30L
                    }
                    val elapsedSpeechMs = System.currentTimeMillis() - speechStartMs
                    val requiredSilenceMs = computeFastSilenceCutoffMs(elapsedSpeechMs)
                    if (silenceMs >= requiredSilenceMs || elapsedSpeechMs >= maxRecordMs) {
                        break
                    }
                }
            }
            if (shouldAbort()) return@withContext null
            val pcm = pcmOut.toByteArray()
            if (speechFrames < 3 || pcm.size < 4_800) {
                return@withContext null
            }
            wrapPcmAsWav(pcm, sampleRate = sampleRate)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "VAD capture failed", e)
            null
        } finally {
            onAmplitude(0f)
            runCatching { recorder.stop() }
            runCatching { recorder.release() }
            runCatching { ns?.release() }
            runCatching { agc?.release() }
            runCatching { aec?.release() }
        }
    }

    /**
     * Lightweight barge-in watcher used while TTS is actually producing sound in non-Live mode.
     * Calibrates on active speaker output before arming so Diya's own TTS never self-interrupts.
     */
    @SuppressLint("MissingPermission")
    suspend fun watchForBargeInSpeech(
        context: Context,
        isHeadset: Boolean = false,
        shouldContinue: () -> Boolean,
    ): Boolean = withContext(Dispatchers.IO) {
        val hasMic = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) return@withContext false

        val sampleRate = 16000
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(3200)

        val recorder = createSourceRecorder(MediaRecorder.AudioSource.VOICE_RECOGNITION, sampleRate, minBuf * 2)
            ?: createSourceRecorder(MediaRecorder.AudioSource.MIC, sampleRate, minBuf * 2)
            ?: return@withContext false
        val sid = recorder.audioSessionId
        val aec = if (AcousticEchoCanceler.isAvailable()) runCatching { AcousticEchoCanceler.create(sid)?.apply { enabled = true } }.getOrNull() else null
        val ns = if (NoiseSuppressor.isAvailable()) runCatching { NoiseSuppressor.create(sid)?.apply { enabled = true } }.getOrNull() else null

        val frameShorts = ShortArray(320) // 20ms
        var echoBaseline = if (isHeadset) 0.012f else 0.09f
        var warmFrames = 0
        val requiredWarmFrames = if (isHeadset) 6 else 35 // 700ms calibration on speaker output
        val neededStreak = if (isHeadset) 4 else 11
        var streak = 0
        try {
            recorder.startRecording()
            while (currentCoroutineContext().isActive && shouldContinue()) {
                val read = recorder.read(frameShorts, 0, frameShorts.size)
                if (read <= 0) continue
                var sumSq = 0.0
                for (i in 0 until read) {
                    val s = frameShorts[i].toDouble()
                    sumSq += s * s
                }
                val rms = (sqrt(sumSq / read) / 32768.0).toFloat()
                if (warmFrames < requiredWarmFrames) {
                    echoBaseline = maxOf(echoBaseline, (echoBaseline * 0.7f) + (rms * 0.3f))
                    warmFrames++
                    continue
                }
                val threshold = if (isHeadset) {
                    maxOf(0.028f, echoBaseline * 1.8f).coerceAtMost(0.14f)
                } else {
                    maxOf(0.24f, echoBaseline * 2.5f).coerceAtMost(0.48f)
                }
                if (rms >= threshold) {
                    streak++
                    if (streak >= neededStreak) {
                        return@withContext true
                    }
                } else {
                    streak = 0
                    echoBaseline = (echoBaseline * 0.88f) + (rms * 0.12f)
                }
            }
            false
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        } finally {
            runCatching { recorder.stop() }
            runCatching { recorder.release() }
            runCatching { aec?.release() }
            runCatching { ns?.release() }
        }
    }

    @SuppressLint("MissingPermission")
    private fun createBestRecorder(sampleRate: Int, bufferBytes: Int): AudioRecord? {
        return createSourceRecorder(MediaRecorder.AudioSource.VOICE_RECOGNITION, sampleRate, bufferBytes)
            ?: createSourceRecorder(MediaRecorder.AudioSource.MIC, sampleRate, bufferBytes)
            ?: createSourceRecorder(MediaRecorder.AudioSource.VOICE_COMMUNICATION, sampleRate, bufferBytes)
    }

    @SuppressLint("MissingPermission")
    private fun createSourceRecorder(source: Int, sampleRate: Int, bufferBytes: Int): AudioRecord? {
        return runCatching {
            val rec = AudioRecord(
                source,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferBytes,
            )
            if (rec.state == AudioRecord.STATE_INITIALIZED) rec
            else {
                rec.release()
                null
            }
        }.getOrNull()
    }

    fun wrapPcmAsWav(pcmData: ByteArray, sampleRate: Int = 16000, channels: Int = 1, bitsPerSample: Int = 16): ByteArray {
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = channels * bitsPerSample / 8
        val totalDataLen = pcmData.size + 36
        val header = ByteArray(44)
        header[0] = 'R'.code.toByte(); header[1] = 'I'.code.toByte(); header[2] = 'F'.code.toByte(); header[3] = 'F'.code.toByte()
        header[4] = (totalDataLen and 0xff).toByte()
        header[5] = ((totalDataLen shr 8) and 0xff).toByte()
        header[6] = ((totalDataLen shr 16) and 0xff).toByte()
        header[7] = ((totalDataLen shr 24) and 0xff).toByte()
        header[8] = 'W'.code.toByte(); header[9] = 'A'.code.toByte(); header[10] = 'V'.code.toByte(); header[11] = 'E'.code.toByte()
        header[12] = 'f'.code.toByte(); header[13] = 'm'.code.toByte(); header[14] = 't'.code.toByte(); header[15] = ' '.code.toByte()
        header[16] = 16; header[17] = 0; header[18] = 0; header[19] = 0
        header[20] = 1; header[21] = 0
        header[22] = channels.toByte(); header[23] = 0
        header[24] = (sampleRate and 0xff).toByte()
        header[25] = ((sampleRate shr 8) and 0xff).toByte()
        header[26] = ((sampleRate shr 16) and 0xff).toByte()
        header[27] = ((sampleRate shr 24) and 0xff).toByte()
        header[28] = (byteRate and 0xff).toByte()
        header[29] = ((byteRate shr 8) and 0xff).toByte()
        header[30] = ((byteRate shr 16) and 0xff).toByte()
        header[31] = ((byteRate shr 24) and 0xff).toByte()
        header[32] = blockAlign.toByte(); header[33] = 0
        header[34] = bitsPerSample.toByte(); header[35] = 0
        header[36] = 'd'.code.toByte(); header[37] = 'a'.code.toByte(); header[38] = 't'.code.toByte(); header[39] = 'a'.code.toByte()
        header[40] = (pcmData.size and 0xff).toByte()
        header[41] = ((pcmData.size shr 8) and 0xff).toByte()
        header[42] = ((pcmData.size shr 16) and 0xff).toByte()
        header[43] = ((pcmData.size shr 24) and 0xff).toByte()
        return header + pcmData
    }

    /**
     * Ultra-fast silence cutoff for snappy conversational turns (360-420ms).
     */
    internal fun computeFastSilenceCutoffMs(elapsedSpeechMs: Long): Long =
        if (elapsedSpeechMs < 1_800L) 420L else 360L

    /**
     * Prevents premature voice cutoffs on natural pauses (e.g. "Ravi bhai..." -> pause -> "ko hi message bol").
     * - Under 2.2s of speech: wait 2,100ms of silence before assuming the user is finished.
     * - Longer utterances: wait 1,650ms of continuous silence.
     */
    internal fun computeAdaptiveSilenceCutoffMs(elapsedSpeechMs: Long): Long =
        if (elapsedSpeechMs < 2_200L) 2_100L else 1_650L
}
