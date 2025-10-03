package com.example.dtmf

import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class DtmfCapture(
    private val onDigit: (Char) -> Unit,
    private val sampleRate: Int = 8000
) {
    private var job: Job? = null
    private var recorder: AudioRecord? = null

    fun start() {
        if (job != null) return

        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        val bufferSize = maxOf(minBuf, 4096)

        recorder = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            bufferSize
        )
        val decoder = DtmfDecoder(sampleRate = sampleRate)

        recorder?.startRecording()

        job = CoroutineScope(Dispatchers.Default).launch {
            val readBuffer = ShortArray(2048)
            val ring = ShortArray(8192)
            var ringWrite = 0
            while (isActive) {
                val n = recorder?.read(readBuffer, 0, readBuffer.size) ?: break
                if (n <= 0) continue

                for (i in 0 until n) {
                    ring[ringWrite] = readBuffer[i]
                    ringWrite = (ringWrite + 1) % ring.size
                }

                val linear = ShortArray(ring.size)
                val tail = ring.size - ringWrite
                System.arraycopy(ring, ringWrite, linear, 0, tail)
                System.arraycopy(ring, 0, linear, tail, ringWrite)

                val results = decoder.consumePcm(linear, 0, linear.size)
                for (digit in results) {
                    if (digit != null) onDigit(digit)
                }
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        recorder?.stop()
        recorder?.release()
        recorder = null
    }
}


