package com.example.dtmf

import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pi
import kotlin.math.sqrt

class DtmfDecoder(
    private val sampleRate: Int = 8000,
    private val frameSize: Int = 205,
    private val frameHop: Int = 102,
    private val powerThresholdDb: Double = -35.0,
    private val twistMaxDb: Double = 6.0,
    private val debounceFrames: Int = 2
) {
    private data class Bin(val coeff: Double)

    private val rowFreqs = doubleArrayOf(697.0, 770.0, 852.0, 941.0)
    private val colFreqs = doubleArrayOf(1209.0, 1336.0, 1477.0, 1633.0)

    private val keypad = arrayOf(
        charArrayOf('1', '2', '3', 'A'),
        charArrayOf('4', '5', '6', 'B'),
        charArrayOf('7', '8', '9', 'C'),
        charArrayOf('*', '0', '#', 'D')
    )

    private val rowBins = rowFreqs.map { makeBin(it) }
    private val colBins = colFreqs.map { makeBin(it) }

    private var lastDigit: Char? = null
    private var stableCount: Int = 0

    private fun makeBin(freq: Double): Bin {
        val k = ((freq * frameSize) / sampleRate).toInt().coerceAtLeast(1)
        val omega = 2.0 * pi * k / frameSize
        val coeff = 2.0 * cos(omega)
        return Bin(coeff)
    }

    fun reset() {
        lastDigit = null
        stableCount = 0
    }

    fun consumePcm(buffer: ShortArray, offset: Int = 0, length: Int = buffer.size): List<Char?> {
        val out = ArrayList<Char?>(length / frameHop + 1)
        var i = offset
        while (i + frameSize <= offset + length) {
            val frame = buffer.copyOfRange(i, i + frameSize)
            out += detectFrame(frame)
            i += frameHop
        }
        return out
    }

    private fun detectFrame(frame: ShortArray): Char? {
        var sumSq = 0.0
        for (s in frame) {
            val v = s.toDouble()
            sumSq += v * v
        }
        val rms = sqrt(sumSq / frame.size.coerceAtLeast(1))

        val rowPowers = rowBins.map { goertzelPower(frame, it.coeff) }
        val colPowers = colBins.map { goertzelPower(frame, it.coeff) }

        val bestRowIdx = rowPowers.indices.maxByOrNull { rowPowers[it] } ?: return debounce(null)
        val bestColIdx = colPowers.indices.maxByOrNull { colPowers[it] } ?: return debounce(null)
        val bestRowPower = rowPowers[bestRowIdx]
        val bestColPower = colPowers[bestColIdx]

        val totalTonePower = bestRowPower + bestColPower
        val toneDbOverRms = if (rms > 1e-6) 10.0 * log10((totalTonePower + 1e-12) / (rms * rms + 1e-12)) else -120.0
        if (toneDbOverRms < powerThresholdDb) return debounce(null)

        val twistDb = 10.0 * log10((max(bestRowPower, bestColPower) + 1e-12) / (min(bestRowPower, bestColPower) + 1e-12))
        if (twistDb > twistMaxDb) return debounce(null)

        val digit = keypad[bestRowIdx][bestColIdx]
        return debounce(digit)
    }

    private fun goertzelPower(frame: ShortArray, coeff: Double): Double {
        var sPrev = 0.0
        var sPrev2 = 0.0
        for (n in frame.indices) {
            val s = frame[n].toDouble() + coeff * sPrev - sPrev2
            sPrev2 = sPrev
            sPrev = s
        }
        return sPrev * sPrev + sPrev2 * sPrev2 - coeff * sPrev * sPrev2
    }

    private fun debounce(candidate: Char?): Char? {
        if (candidate == null) {
            lastDigit = null
            stableCount = 0
            return null
        }
        if (lastDigit == candidate) {
            stableCount += 1
        } else {
            lastDigit = candidate
            stableCount = 1
        }
        return if (stableCount >= debounceFrames) candidate else null
    }
}


