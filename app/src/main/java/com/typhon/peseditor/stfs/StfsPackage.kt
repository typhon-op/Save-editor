package com.typhon.peseditor.stfs

import java.security.MessageDigest

/**
 * Xbox 360 STFS ("CON "/LIVE/PIRS) content package reader.
 *
 * Structure references: Free60 STFS specification and the Xenia STFS layout.
 * The package stores files in 0x1000-byte blocks; every 170th block is a hash table and
 * every 170*170 blocks a second-level table, so physical block offsets are
 *   physical = dataBlock + dataBlock / 170 + dataBlock / 28900
 *
 * Saving a same-size payload back into the package keeps the block layout intact, which is
 * the only write mode this editor uses (PES edit data is fixed size). After writing, the
 * SHA-1 hash chain (L1 -> L2 -> master hash) is recomputed. The RSA package signature can
 * NOT be regenerated without the console keyvault, which is why the app reports this openly
 * instead of pretending the package is "re-signed".
 */
class StfsPackage private constructor(val bytes: ByteArray) {

    val magic: String = String(bytes, 0, 4, Charsets.US_ASCII)
    val headerSize: Int = readBe32(0x340)
    val contentType: Int = readBe32(0x344)
    val metadataVersion: Int = readBe32(0x348)
    val contentSize: Long = readBe64(0x34C)
    val mediaId: Long = readBe32(0x354).toLong() and 0xFFFFFFFFL
    val titleId: Long = readBe32(0x360).toLong() and 0xFFFFFFFFL
    val platform: Int = bytes[0x364].toInt() and 0xFF
    val saveGameId: Long = readBe32(0x368).toLong() and 0xFFFFFFFFL
    val profileId: String = hex(bytes, 0x371, 8)
    val consoleId: String = hex(bytes, 0x36C, 5)

    val blockSeparation: Int = bytes[0x37A].toInt() and 0xFF
    val fileTableBlockCount: Int = readBe16(0x37C)
    val fileTableBlock: Int = readBe24(0x37E)
    val dataFileCount: Int = readBe32(0x39D)

    /**
     * Base of the data area. Published values differ between STFS revisions, so the
     * candidate that yields the most plausible file table is used.
     */
    var dataBase: Int = (headerSize + 0xFFF) and 0xF000
        private set

    val files: List<StfsFile>

    init {
        require(magic == "CON " || magic == "LIVE" || magic == "PIRS") { "Not an Xbox 360 package" }
        require(headerSize in 0x1000..0x100000) { "Bad STFS header size" }

        val candidates = linkedSetOf((headerSize + 0xFFF) and 0xF000, 0xC000, 0xB000)
            .filter { it > 0 && it + 0x1000 < bytes.size }
        var best: List<StfsFile> = emptyList()
        var bestBase = candidates.firstOrNull() ?: 0xC000
        for (candidate in candidates) {
            val parsed = runCatching { parseTable(candidate) }.getOrDefault(emptyList())
            if (parsed.size > best.size) {
                best = parsed
                bestBase = candidate
            }
        }
        dataBase = bestBase
        require(dataBase > 0 && dataBase < bytes.size) { "Bad STFS data base" }
        files = best
    }

    private fun parseTable(base: Int): List<StfsFile> {
        val tableOffset = base + fileTableBlock * 0x1000
        require(tableOffset >= 0 && tableOffset < bytes.size) { "File table outside package" }
        val count = (fileTableBlockCount * 0x1000 / 64).coerceAtLeast(0)
        val list = ArrayList<StfsFile>()
        for (i in 0 until count) {
            val off = tableOffset + i * 64
            if (off + 64 > bytes.size) break
            val nameLen = (bytes[off + 0x28].toInt() and 0x3F)
            if (nameLen == 0) continue
            val flags = bytes[off + 0x28].toInt() and 0xFF
            val nameBytes = bytes.copyOfRange(off, off + nameLen.coerceAtMost(0x28))
            val name = String(nameBytes, Charsets.US_ASCII)
            if (name.isBlank()) continue
            val allocated = readLe24(off + 0x29)
            val startBlock = readLe24(off + 0x2F)
            val pathIndicator = readBe16(off + 0x32)
            val size = readBe32(off + 0x34)
            list.add(
                StfsFile(
                    name = name,
                    isDirectory = (flags and 0x80) != 0,
                    consecutive = (flags and 0x40) != 0,
                    allocatedBlocks = allocated,
                    startBlock = startBlock,
                    parentPath = pathIndicator,
                    size = size
                )
            )
        }
        return list
    }

    fun findFile(predicate: (StfsFile) -> Boolean): StfsFile? =
        files.firstOrNull { !it.isDirectory && predicate(it) }

    fun extensionOf(file: StfsFile): String =
        file.name.substringAfterLast('.', "").lowercase()

    /** Reads a file's bytes from its data blocks. */
    fun readFile(file: StfsFile): ByteArray {
        val out = ByteArray(file.size)
        if (file.size == 0) return out
        val blockCount = (file.size + 0xFFF) / 0x1000
        var written = 0
        for (i in 0 until blockCount) {
            val block = file.startBlock + i
            val physical = physicalBlock(block)
            val srcOff = dataBase + physical * 0x1000
            if (srcOff < 0 || srcOff + 0x1000 > bytes.size) {
                throw IllegalStateException("STFS block $block outside package")
            }
            val n = minOf(0x1000, out.size - written)
            System.arraycopy(bytes, srcOff, out, written, n)
            written += n
        }
        return out
    }

    /** Replaces a file's content in place. The file must keep exactly the same size. */
    fun writeFile(file: StfsFile, content: ByteArray) {
        require(content.size == file.size) {
            "In-place STFS writes must keep the file size (${file.size} bytes)"
        }
        val blockCount = (file.size + 0xFFF) / 0x1000
        var read = 0
        for (i in 0 until blockCount) {
            val physical = physicalBlock(file.startBlock + i)
            val dstOff = dataBase + physical * 0x1000
            val n = minOf(0x1000, content.size - read)
            System.arraycopy(content, read, bytes, dstOff, n)
            read += n
        }
        rehash()
    }

    fun physicalBlock(block: Int): Int = block + block / 170 + block / 28900

    /** Largest data-block count whose hash tables still fit inside the package. */
    private fun dataBlocksThatFit(capacity: Int): Int {
        if (capacity <= 0) return 0
        var blocks = capacity
        while (blocks > 0) {
            val l1 = (blocks + 169) / 170
            val l2Physical = 171 * l1
            if (l2Physical + 1 <= capacity) return blocks
            blocks--
        }
        return 0
    }

    /**
     * Recomputes every L1 hash entry for the written block range, the L2 table and the
     * master hash in the volume descriptor, plus the header SHA-1.
     */
    fun rehash() {
        val capacity = ((bytes.size - dataBase) / 0x1000) - 1
        if (capacity <= 0) return
        // Data blocks plus one L1 table per 170 blocks plus the L2 table must fit.
        val totalBlocks = dataBlocksThatFit(capacity)
        if (totalBlocks <= 0) return
        val l1Count = (totalBlocks + 169) / 170

        for (k in 0 until l1Count) {
            val l1Physical = 171 * k + 170
            val l1Off = dataBase + l1Physical * 0x1000
            if (l1Off + 0x1000 > bytes.size) break
            for (e in 0 until 170) {
                val dataBlock = k * 170 + e
                if (dataBlock >= totalBlocks) break
                val phys = physicalBlock(dataBlock)
                val srcOff = dataBase + phys * 0x1000
                if (srcOff + 0x1000 > bytes.size) break
                val digest = sha1(bytes, srcOff, 0x1000)
                System.arraycopy(digest, 0, bytes, l1Off + e * 0x18, 20)
            }
        }

        val l2Physical = 171 * l1Count
        val l2Off = dataBase + l2Physical * 0x1000
        if (l2Off + 0x1000 > bytes.size) return
        for (k in 0 until l1Count) {
            val l1Off = dataBase + (171 * k + 170) * 0x1000
            val digest = sha1(bytes, l1Off, 0x1000)
            System.arraycopy(digest, 0, bytes, l2Off + k * 0x18, 20)
        }
        val master = sha1(bytes, l2Off, 0x1000)
        System.arraycopy(master, 0, bytes, 0x379 + 8, 20)

        // Header SHA-1 covers 0x344 .. dataBase.
        val headerDigest = sha1(bytes, 0x344, dataBase - 0x344)
        System.arraycopy(headerDigest, 0, bytes, 0x32C, 20)
    }

    /** Compares stored L1 hashes against the blocks they describe. */
    fun verifyHashes(): StfsVerification {
        val capacity = ((bytes.size - dataBase) / 0x1000) - 1
        val totalBlocks = dataBlocksThatFit(capacity)
        val l1Count = (totalBlocks + 169) / 170
        var checked = 0
        var bad = 0
        for (k in 0 until l1Count) {
            val l1Off = dataBase + (171 * k + 170) * 0x1000
            if (l1Off + 0x1000 > bytes.size) break
            for (e in 0 until 170) {
                val dataBlock = k * 170 + e
                if (dataBlock >= totalBlocks) break
                val phys = physicalBlock(dataBlock)
                val srcOff = dataBase + phys * 0x1000
                if (srcOff + 0x1000 > bytes.size) break
                val stored = bytes.copyOfRange(l1Off + e * 0x18, l1Off + e * 0x18 + 20)
                val actual = sha1(bytes, srcOff, 0x1000)
                checked++
                if (!stored.contentEquals(actual)) bad++
            }
        }
        val headerOk = runCatching {
            val stored = bytes.copyOfRange(0x32C, 0x32C + 20)
            stored.contentEquals(sha1(bytes, 0x344, dataBase - 0x344))
        }.getOrDefault(false)
        return StfsVerification(checked, bad, headerOk)
    }

    fun describe(): String = buildString {
        appendLine("Container: STFS ($magic)")
        appendLine("Title ID: 0x${titleId.toString(16).uppercase()}")
        appendLine("Save game ID: 0x${saveGameId.toString(16).uppercase()}")
        appendLine("Content type: 0x${contentType.toString(16)}")
        appendLine("Media ID: 0x${mediaId.toString(16).uppercase()}")
        appendLine("Profile ID: $profileId")
        appendLine("Console ID: $consoleId")
        appendLine("Files: ${files.count { !it.isDirectory }}")
        files.filter { !it.isDirectory }.forEach {
            appendLine("  - ${it.name} (${it.size} bytes)")
        }
    }

    companion object {
        fun isStfs(bytes: ByteArray): Boolean =
            bytes.size > 0xD000 && bytes.size >= 4 &&
                (String(bytes, 0, 4, Charsets.US_ASCII) == "CON " ||
                    String(bytes, 0, 4, Charsets.US_ASCII) == "LIVE" ||
                    String(bytes, 0, 4, Charsets.US_ASCII) == "PIRS")

        fun parse(bytes: ByteArray): StfsPackage = StfsPackage(bytes)

        fun sha1(data: ByteArray, offset: Int, length: Int): ByteArray {
            val md = MessageDigest.getInstance("SHA-1")
            md.update(data, offset, length)
            return md.digest()
        }
    }

    private fun readBe16(off: Int): Int {
        if (off + 2 > bytes.size) return 0
        return ((bytes[off].toInt() and 0xFF) shl 8) or (bytes[off + 1].toInt() and 0xFF)
    }

    private fun readBe32(off: Int): Int {
        if (off + 4 > bytes.size) return 0
        return ((bytes[off].toInt() and 0xFF) shl 24) or ((bytes[off + 1].toInt() and 0xFF) shl 16) or
            ((bytes[off + 2].toInt() and 0xFF) shl 8) or (bytes[off + 3].toInt() and 0xFF)
    }

    private fun readBe24(off: Int): Int {
        if (off + 3 > bytes.size) return 0
        return ((bytes[off].toInt() and 0xFF) shl 16) or ((bytes[off + 1].toInt() and 0xFF) shl 8) or
            (bytes[off + 2].toInt() and 0xFF)
    }

    private fun readLe24(off: Int): Int {
        if (off + 3 > bytes.size) return 0
        return (bytes[off].toInt() and 0xFF) or ((bytes[off + 1].toInt() and 0xFF) shl 8) or
            ((bytes[off + 2].toInt() and 0xFF) shl 16)
    }

    private fun readBe64(off: Int): Long {
        var v = 0L
        for (i in 0 until 8) v = (v shl 8) or (bytes[off + i].toLong() and 0xFF)
        return v
    }

    private fun hex(src: ByteArray, off: Int, len: Int): String {
        val sb = StringBuilder(len * 2)
        for (i in 0 until len) sb.append(String.format("%02X", src[off + i]))
        return sb.toString()
    }
}

data class StfsFile(
    val name: String,
    val isDirectory: Boolean,
    val consecutive: Boolean,
    val allocatedBlocks: Int,
    val startBlock: Int,
    val parentPath: Int,
    val size: Int
) {
    val atRoot: Boolean get() = parentPath == 0xFFFF
}

data class StfsVerification(val blocksChecked: Int, val blocksBad: Int, val headerHashOk: Boolean) {
    val isValid: Boolean get() = blocksBad == 0 && headerHashOk
}
