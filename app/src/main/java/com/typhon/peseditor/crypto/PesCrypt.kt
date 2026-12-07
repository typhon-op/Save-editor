package com.typhon.peseditor.crypto

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Published PES master keys (pesXdecrypter, public domain / Unlicense). */
object PesKeys {
    private fun hex(s: String): ByteArray {
        val clean = s.filter { !it.isWhitespace() }
        return ByteArray(clean.length / 2) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }

    val PES17: ByteArray = hex(
        "9BC713282DE847754D529E3590AA6A7A" +
            "5CFA609F6A320457B89F59A55FAC7D62" +
            "FE102AD695FADFA068BD4095479CBB40" +
            "F294493CC8E0949D7B016FF2C53A2CE5"
    )

    val PES18: ByteArray = hex(
        "47518338839E853AFA3908DC86AF0CB5" +
            "C40EE4E415E3CB641B8AF1E52CBD4D1B" +
            "A4D6A1972C4BD1DAFACD7EB48A18C9E8" +
            "C53E1A8B194501F88B85978B787B3C2E"
    )
}

/** Decrypted PES payload header. `size` is 176 for PES15-17 and 208 for PES18+. */
data class PesHeader(
    val raw: ByteArray,
    val dataSize: Int,
    val logoSize: Int,
    val descSize: Int,
    val serialLength: Int,
    val fileType: String,
    val gameVersion: String
) {
    val headerSize: Int get() = raw.size

    companion object {
        const val SIZE_OLD = 176
        const val SIZE_NEW = 208

        fun parse(raw: ByteArray): PesHeader {
            val bb = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN)
            val dataSize = bb.getInt(64)
            val logoSize = bb.getInt(68)
            val descSize = bb.getInt(72)
            val serialLength = bb.getInt(76)
            val fileType = cString(raw, 144, 32)
            val gameVersion = if (raw.size >= SIZE_NEW) cString(raw, 176, 32) else ""
            return PesHeader(raw, dataSize, logoSize, descSize, serialLength, fileType, gameVersion)
        }

        private fun cString(src: ByteArray, off: Int, max: Int): String {
            var end = off
            while (end < off + max && end < src.size && src[end] != 0.toByte()) end++
            return String(src, off, end - off, Charsets.UTF_8).trim()
        }
    }
}

/**
 * Container-level reader/writer for PES save payloads (EDIT / SYSTEM / career data).
 * Straight port of pesXdecrypter's crypt.c (public domain).
 */
class PesSave(
    val encryptionHeader: ByteArray,
    val header: PesHeader,
    var description: ByteArray,
    var logo: ByteArray,
    var data: ByteArray,
    var serial: ByteArray
) {
    fun headerLengthFor(): Int = header.headerSize

    fun toBytes(key: ByteArray): ByteArray = PesCrypt.encrypt(this, key)

    companion object {
        const val ENCRYPTION_HEADER_SIZE = 320
    }
}

object PesCrypt {

    private fun rol(a: Int, shift: Int) = (a shl shift) or (a ushr (32 - shift))
    private fun ror(a: Int, shift: Int) = (a ushr shift) or (a shl (32 - shift))

    private fun xorRepeatingBlocks(output: ByteArray, input: ByteArray, length: Int) {
        for (i in 0 until length) {
            val idx = i and 63
            output[idx] = (output[idx].toInt() xor input[i].toInt()).toByte()
        }
    }

    private fun xorWithLongParam(input: ByteArray, output: ByteArray, param: Long) {
        val ib = ByteBuffer.wrap(input).order(ByteOrder.LITTLE_ENDIAN)
        val ob = ByteBuffer.wrap(output).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until 8) ob.putLong(i * 8, ib.getLong(i * 8) xor param)
    }

    private fun reverseLongs(output: ByteArray, input: ByteArray) {
        for (i in 0 until 8) for (j in 0 until 8) output[i * 8 + j] = input[i * 8 + 7 - j]
    }

    private fun cryptStream(output: ByteArray, key: ByteArray, input: ByteArray, length: Int) {
        val keyInts = IntArray(16)
        val kb = ByteBuffer.wrap(key).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until 16) keyInts[i] = kb.getInt(i * 4)

        val mt = Mt19937()
        mt.initByArray(keyInts)
        var c0 = mt.nextInt32()
        var c1 = mt.nextInt32()
        var c2 = mt.nextInt32()
        var c3 = mt.nextInt32()

        val words = length / 4
        val out = ByteBuffer.wrap(output).order(ByteOrder.LITTLE_ENDIAN)
        val inp = ByteBuffer.wrap(input).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until words) {
            val c4 = mt.nextInt32()
            out.putInt(i * 4, c4 xor c3 xor c2 xor c1 xor c0 xor inp.getInt(i * 4))
            c0 = ror(c1, 15)
            c1 = rol(c2, 11)
            c2 = rol(c3, 7)
            c3 = ror(c4, 13)
        }
        val rem = length and 3
        if (rem != 0) {
            val base = length and rem.inv()
            // Read `rem` bytes little-endian into an int (C memcpy of partial word).
            var rest = 0
            for (i in 0 until rem) {
                rest = rest or ((input[base + i].toInt() and 0xFF) shl (8 * i))
            }
            rest = rest xor mt.nextInt32() xor c3 xor c2 xor c1 xor c0
            for (i in 0 until rem) output[base + i] = ((rest ushr (8 * i)) and 0xFF).toByte()
        }
    }

    private fun cryptHeader(output: ByteArray, input: ByteArray, key: ByteArray) {
        val headerKey = ByteArray(64)
        System.arraycopy(input, 256, headerKey, 0, 64)
        val shuffled = ByteArray(64)
        reverseLongs(shuffled, key)
        xorRepeatingBlocks(headerKey, shuffled, 64)
        cryptStream(output, headerKey, input, PesSave.ENCRYPTION_HEADER_SIZE)
        System.arraycopy(input, 256, output, 256, 64)
    }

    fun decrypt(bytes: ByteArray, key: ByteArray, headerSize: Int): PesSave {
        require(bytes.size >= PesSave.ENCRYPTION_HEADER_SIZE + headerSize) { "File too small to be a PES save" }

        val encHeader = ByteArray(PesSave.ENCRYPTION_HEADER_SIZE)
        cryptHeader(encHeader, bytes, key)
        var pos = PesSave.ENCRYPTION_HEADER_SIZE

        val rollingKey = ByteArray(64)
        System.arraycopy(encHeader, 0, rollingKey, 0, 64)
        xorRepeatingBlocks(rollingKey, encHeader.copyOfRange(64, 320), 256)

        val intermediate = ByteArray(64)
        xorWithLongParam(rollingKey, intermediate, headerSize.toLong())
        val headerRaw = ByteArray(headerSize)
        cryptStream(headerRaw, intermediate, bytes.copyOfRange(pos, pos + headerSize), headerSize)
        pos += headerSize

        val header = PesHeader.parse(headerRaw)
        require(header.dataSize in 1..(512 * 1024 * 1024)) { "Implausible PES data size ${header.dataSize}" }
        require(header.logoSize in 0..(16 * 1024 * 1024)) { "Implausible logo size" }
        require(header.descSize in 0..(1024 * 1024)) { "Implausible description size" }
        require(header.serialLength in 0..4096) { "Implausible serial length" }

        val need = pos + header.descSize + header.logoSize + header.dataSize + header.serialLength * 2
        require(need <= bytes.size) { "PES payload truncated: need $need bytes, have ${bytes.size}" }

        val description = ByteArray(header.descSize)
        xorWithLongParam(rollingKey, intermediate, 0L)
        cryptStream(description, intermediate, bytes.copyOfRange(pos, pos + header.descSize), header.descSize)
        pos += header.descSize

        val logo = ByteArray(header.logoSize)
        xorWithLongParam(rollingKey, intermediate, 1L)
        cryptStream(logo, intermediate, bytes.copyOfRange(pos, pos + header.logoSize), header.logoSize)
        pos += header.logoSize

        val data = ByteArray(header.dataSize)
        xorWithLongParam(rollingKey, intermediate, 2L)
        cryptStream(data, intermediate, bytes.copyOfRange(pos, pos + header.dataSize), header.dataSize)
        pos += header.dataSize

        val serialBytes = header.serialLength * 2
        val serial = ByteArray(serialBytes)
        xorWithLongParam(rollingKey, intermediate, 3L)
        cryptStream(serial, intermediate, bytes.copyOfRange(pos, pos + serialBytes), serialBytes)

        return PesSave(encHeader, header, description, logo, data, serial)
    }

    fun encrypt(save: PesSave, key: ByteArray): ByteArray {
        val h = save.header
        val total = PesSave.ENCRYPTION_HEADER_SIZE + h.headerSize + h.descSize + h.logoSize + h.dataSize + h.serialLength * 2
        val out = ByteArray(total)
        var pos = 0

        cryptHeader(out, save.encryptionHeader, key)
        pos += PesSave.ENCRYPTION_HEADER_SIZE

        val rollingKey = ByteArray(64)
        System.arraycopy(save.encryptionHeader, 0, rollingKey, 0, 64)
        xorRepeatingBlocks(rollingKey, save.encryptionHeader.copyOfRange(64, 320), 256)

        val intermediate = ByteArray(64)
        xorWithLongParam(rollingKey, intermediate, h.headerSize.toLong())
        val headerOut = ByteArray(h.headerSize)
        cryptStream(headerOut, intermediate, h.raw, h.headerSize)
        System.arraycopy(headerOut, 0, out, pos, h.headerSize)
        pos += h.headerSize

        xorWithLongParam(rollingKey, intermediate, 0L)
        cryptInto(out, pos, intermediate, save.description, h.descSize)
        pos += h.descSize

        xorWithLongParam(rollingKey, intermediate, 1L)
        cryptInto(out, pos, intermediate, save.logo, h.logoSize)
        pos += h.logoSize

        xorWithLongParam(rollingKey, intermediate, 2L)
        cryptInto(out, pos, intermediate, save.data, h.dataSize)
        pos += h.dataSize

        xorWithLongParam(rollingKey, intermediate, 3L)
        cryptInto(out, pos, intermediate, save.serial, h.serialLength * 2)
        return out
    }

    /** Encrypts `len` bytes of `src` into `dst` at `offset`. */
    private fun cryptInto(dst: ByteArray, offset: Int, key: ByteArray, src: ByteArray, len: Int) {
        if (len <= 0) return
        val tmp = ByteArray(len)
        cryptStream(tmp, key, src, len)
        System.arraycopy(tmp, 0, dst, offset, len)
    }
}
