package com.typhon.peseditor.core

/**
 * Bit-exact Kotlin port of 4ccEditor's read_dataOld / write_dataOld
 * (data_util.cpp, zlib licence, (c) 2020 The 4chan Cup).
 *
 * PES 2015-2018 save payloads pack player attributes at arbitrary bit offsets inside a
 * little-endian byte stream. The original routines read `bits` bits starting at
 * `startBit` of the current byte, advancing the byte cursor whenever bit 8 is reached.
 *
 * The port keeps the *exact* arithmetic of the original so that a Kotlin read of a field
 * returns the same integer a real save holds, and a Kotlin write lands on the same bits.
 */
class BitCursor(val data: ByteArray, var index: Int) {

    private fun byteAt(i: Int): Int = data[i].toInt() and 0xFF

    private fun setByte(i: Int, value: Int) {
        data[i] = value.toByte()
    }

    /** Port of read_dataOld(). */
    fun read(startBit: Int, bitsToRead: Int): Int {
        var bytesAdvanced = 0
        var output = 0L
        var bit = startBit
        for (ii in 0 until bitsToRead) {
            if (bit == 8) {
                bit = 0
                index++
            }
            if (ii % 8 == 0 && ii > 0) bytesAdvanced++
            val shift = bit - (ii % 8)
            val masked = if (shift >= 0) {
                (byteAt(index) shr shift) and POW2[ii % 8]
            } else {
                (byteAt(index) shl -shift) and POW2[ii % 8]
            }
            output += (masked.toLong() shl (bytesAdvanced * 8))
            bit++
        }
        if (bit == 8) index++
        return output.toInt()
    }

    /** Port of write_dataOld(). */
    fun write(input: Int, startBit: Int, bitsToWrite: Int) {
        var bytesAdvanced = 0
        var bit = startBit
        var byteVal = byteAt(index)
        for (ii in 0 until bitsToWrite) {
            if (bit == 8) {
                bit = 0
                setByte(index, byteVal)
                index++
                byteVal = byteAt(index)
            }
            if (ii % 8 == 0 && ii > 0) bytesAdvanced++
            val shift = (ii % 8) - bit
            byteVal = if (shift >= 0) {
                (byteVal and POW2[bit].inv()) + (((input shr (bytesAdvanced * 8)) shr shift) and POW2[bit])
            } else {
                (byteVal and POW2[bit].inv()) + (((input shr (bytesAdvanced * 8)) shl -shift) and POW2[bit])
            }
            bit++
        }
        setByte(index, byteVal)
        if (bit == 8) index++
    }

    /** Raw little-endian helpers used by the PES 18 byte-aligned layout. */
    fun readU8(): Int = byteAt(index).also { index++ }

    fun readU16(): Int {
        val v = byteAt(index) or (byteAt(index + 1) shl 8)
        index += 2
        return v
    }

    fun readU32(): Long {
        var v = 0L
        for (i in 0 until 4) v = v or ((byteAt(index + i).toLong()) shl (8 * i))
        index += 4
        return v
    }

    fun writeU8(value: Int) {
        setByte(index, value and 0xFF)
        index++
    }

    fun writeU32(value: Long) {
        for (i in 0 until 4) setByte(index + i, ((value shr (8 * i)) and 0xFF).toInt())
        index += 4
    }

    fun skip(n: Int) {
        index += n
    }

    companion object {
        private val POW2 = intArrayOf(1, 2, 4, 8, 16, 32, 64, 128)

        fun pow2(i: Int) = POW2[i]
    }
}
