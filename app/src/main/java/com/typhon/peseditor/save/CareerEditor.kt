package com.typhon.peseditor.save

import com.typhon.peseditor.pes.GameProfile

/** Display helpers shared by the career editor and its screens. */
object CareerValueFormat {

    fun typeMax(kind: CareerFieldKind, byteLength: Int): Long = when (kind) {
        CareerFieldKind.U8 -> 0xFFL
        CareerFieldKind.U16 -> 0xFFFFL
        CareerFieldKind.U32 -> 0xFFFF_FFFFL
        CareerFieldKind.FLAG_MASK -> if (byteLength >= 8) Long.MAX_VALUE else (1L shl (byteLength * 8)) - 1
        else -> 0xFFL
    }

    fun limit(field: CareerField): Long {
        val ceiling = typeMax(field.kind, field.byteLength)
        return if (field.max > 0) minOf(field.max, ceiling) else ceiling
    }

    /** A field value the way a player should read it. */
    fun number(field: CareerField, value: Long): String {
        val scaled = value * field.scale.coerceAtLeast(1L)
        return if (field.currency) money(scaled) else scaled.toString()
    }

    fun money(value: Long): String = String.format(java.util.Locale.US, "%,d", value)

    /** Parses user input, accepting spaces, dots and commas as thousands separators. */
    fun parse(userText: String): Long? {
        val cleaned = userText.trim().replace(" ", "").replace(",", "").replace(".", "")
        if (cleaned.isEmpty()) return null
        if (!cleaned.all { it.isDigit() }) return null
        return cleaned.toLongOrNull()
    }
}

/**
 * Live state of one career field inside one loaded payload.
 *
 * The original values are captured at parse time and never overwritten, so the UI can always
 * show original vs modified and revert a single field.
 */
class CareerFieldState(val spec: CareerField) {

    /** The field specification this state belongs to. */
    val field: CareerField get() = spec

    private var originalText: String = ""
    private var currentText: String = ""
    private var originalNumbers: LongArray = LongArray(0)
    private var currentNumbers: LongArray = LongArray(0)

    var readError: String? = null
        private set

    val isText: Boolean get() = spec.kind == CareerFieldKind.TEXT
    val isFlags: Boolean get() = spec.kind == CareerFieldKind.FLAG_MASK
    val isStats: Boolean get() = spec.kind == CareerFieldKind.STAT_RUN

    val isDirty: Boolean
        get() = if (isText) currentText != originalText else !currentNumbers.contentEquals(originalNumbers)

    val maxValue: Long get() = CareerValueFormat.limit(spec)

    fun textValue(): String = currentText
    fun originalTextValue(): String = originalText
    fun values(): LongArray = currentNumbers
    fun originalValues(): LongArray = originalNumbers
    fun value(index: Int = 0): Long = currentNumbers.getOrElse(index) { 0L }
    fun originalValue(index: Int = 0): Long = originalNumbers.getOrElse(index) { 0L }

    fun display(value: Long = value()): String = CareerValueFormat.number(spec, value)

    fun categoryLabel(index: Int): String =
        spec.labels.getOrNull(index) ?: "Category ${index + 1}"

    fun setText(value: String): String? {
        if (!isText) return "Not a text field"
        if (value.length > spec.size - 1) {
            return "Too long: ${spec.size - 1} bytes of text fit this field"
        }
        if (value.any { it.code < 32 || it.code == 127 }) return "Control characters are not allowed"
        currentText = value
        return null
    }

    /** Validates and stores one numeric value. Returns an error message, or null on success. */
    fun setNumber(index: Int, raw: Long): String? {
        if (isText) return "Not a numeric field"
        if (index !in currentNumbers.indices) return "No such value"
        if (raw < spec.min) return "Minimum is ${spec.min}"
        if (raw > maxValue) return "Maximum is $maxValue"
        currentNumbers[index] = raw
        return null
    }

    fun toggleBit(bit: Int) {
        if (currentNumbers.isEmpty()) return
        val mask = 1L shl bit
        currentNumbers[0] = currentNumbers[0] xor mask
    }

    fun bitSet(bit: Int): Boolean =
        currentNumbers.isNotEmpty() && (currentNumbers[0] and (1L shl bit)) != 0L

    fun revert() {
        currentText = originalText
        currentNumbers = originalNumbers.copyOf()
    }

    internal fun read(bytes: ByteArray) {
        readError = null
        if (!spec.fitsIn(bytes.size)) {
            readError = "Outside the payload (${spec.offset} + ${spec.byteLength} > ${bytes.size})"
            return
        }
        when (spec.kind) {
            CareerFieldKind.TEXT -> {
                val slice = bytes.copyOfRange(spec.offset, spec.offset + spec.byteLength)
                val end = slice.indexOf(0).let { if (it < 0) slice.size else it }
                val raw = slice.copyOfRange(0, end)
                val utf8 = String(raw, java.nio.charset.Charset.forName(spec.encoding))
                originalText = utf8
                currentText = utf8
            }
            CareerFieldKind.STAT_RUN -> {
                val list = LongArray(spec.byteLength) { i ->
                    (bytes[spec.offset + i].toLong() and 0xFF)
                }
                originalNumbers = list
                currentNumbers = list.copyOf()
            }
            CareerFieldKind.FLAG_MASK -> {
                var mask = 0L
                for (i in 0 until spec.byteLength) {
                    mask = mask or ((bytes[spec.offset + i].toLong() and 0xFF) shl (8 * i))
                }
                originalNumbers = longArrayOf(mask)
                currentNumbers = longArrayOf(mask)
            }
            else -> {
                var value = 0L
                if (spec.order == ByteOrder.LITTLE) {
                    for (i in 0 until spec.byteLength) {
                        value = value or ((bytes[spec.offset + i].toLong() and 0xFF) shl (8 * i))
                    }
                } else {
                    for (i in 0 until spec.byteLength) {
                        value = (value shl 8) or (bytes[spec.offset + i].toLong() and 0xFF)
                    }
                }
                originalNumbers = longArrayOf(value)
                currentNumbers = longArrayOf(value)
            }
        }
    }

    internal fun write(target: ByteArray) {
        if (isText) {
            for (i in 0 until spec.byteLength) target[spec.offset + i] = 0
            val encoded = currentText.toByteArray(java.nio.charset.Charset.forName(spec.encoding))
            val copy = minOf(encoded.size, spec.byteLength - 1)
            System.arraycopy(encoded, 0, target, spec.offset, copy)
            return
        }
        if (spec.kind == CareerFieldKind.STAT_RUN) {
            for (i in 0 until spec.byteLength) {
                target[spec.offset + i] = currentNumbers[i].toByte()
            }
            return
        }
        if (spec.kind == CareerFieldKind.FLAG_MASK) {
            var mask = currentNumbers.firstOrNull() ?: 0L
            for (i in 0 until spec.byteLength) {
                target[spec.offset + i] = (mask and 0xFF).toByte()
                mask = mask ushr 8
            }
            return
        }
        val value = currentNumbers.firstOrNull() ?: 0L
        if (spec.order == ByteOrder.LITTLE) {
            for (i in 0 until spec.byteLength) {
                target[spec.offset + i] = ((value ushr (8 * i)) and 0xFF).toByte()
            }
        } else {
            for (i in 0 until spec.byteLength) {
                val shift = 8 * (spec.byteLength - 1 - i)
                target[spec.offset + i] = ((value ushr shift) and 0xFF).toByte()
            }
        }
    }
}

data class CareerVerification(
    val ok: Boolean,
    val issues: List<String>,
    val changedBytes: Int,
    val changedFields: Int,
    val detail: String
)

/**
 * Reads, edits and writes the career fields of one native-port payload.
 *
 * Only bytes belonging to a bound field are ever rewritten; every other byte is copied.
 * Export verification re-reads the produced payload, compares every edited field and fails if
 * a single byte outside the edited ranges changed.
 */
class CareerEditor(
    private val base: ByteArray,
    val profile: CareerProfile,
    private val save: NativeSave? = null
) {
    val states: List<CareerFieldState> = profile.fields.map { CareerFieldState(it) }
    private val undo = ArrayDeque<Pair<String, String>>()

    val mode: CareerMode get() = profile.mode
    val game: GameProfile? get() = profile.game
    val hasCalibration: Boolean get() = states.isNotEmpty()

    init {
        states.forEach { it.read(base) }
    }

    fun state(fieldId: String): CareerFieldState? = states.firstOrNull { it.field.id == fieldId }

    fun enabledStates(): List<CareerFieldState> = states.filter { it.readError == null }

    fun changedStates(): List<CareerFieldState> = states.filter { it.isDirty && it.readError == null }

    val changedCount: Int get() = changedStates().size

    val canUndo: Boolean get() = undo.isNotEmpty()

    fun recordUndo(state: CareerFieldState) {
        undo.addLast(state.field.id to snapshot(state))
        while (undo.size > 64) undo.removeFirst()
    }

    fun undoLast(): String? {
        val (id, snapshot) = undo.removeLastOrNull() ?: return null
        val state = state(id) ?: return null
        restore(state, snapshot)
        return state.field.label
    }

    fun revertAll() {
        states.forEach { it.revert() }
        undo.clear()
    }

    /** Applies every dirty field on top of [source] (defaults to the imported payload). */
    fun apply(source: ByteArray = base): ByteArray {
        require(source.size == base.size) {
            "Career edits keep the payload the same size (${base.size} vs ${source.size})"
        }
        val target = source.copyOf()
        changedStates().forEach { it.write(target) }
        return target
    }

    /**
     * Full check of a produced payload: size, header, integrity block, re-read of every
     * edited field, and that no byte outside the edited ranges moved.
     */
    fun verify(exported: ByteArray): CareerVerification {
        val issues = ArrayList<String>()
        if (exported.size != base.size) {
            issues.add("Payload size changed (${base.size} -> ${exported.size})")
            return CareerVerification(false, issues, 0, changedCount, "size changed")
        }
        val probe = NativeFormat.probe(exported)
        if (probe !is NativeProbe.Match) {
            issues.add("Rebuilt payload is no longer a native save: ${(probe as NativeProbe.Reject).reason}")
            return CareerVerification(false, issues, 0, changedCount, "structure rejected")
        }
        if (save != null) {
            if (probe.header.type != save.header.type) {
                issues.add("Save type changed to ${probe.header.type.label}")
            }
            if (probe.header.game != save.header.game) {
                issues.add("Detected game changed to ${probe.header.gameLabel}")
            }
            if (!probe.header.integrity.contentEquals(save.header.integrity)) {
                issues.add("Opaque integrity block at 0x30 changed unexpectedly")
            }
        }

        // Every edited field must read back with the value the user set.
        changedStates().forEach { state ->
            val reread = CareerFieldState(state.field).apply { read(exported) }
            if (reread.readError != null) {
                issues.add("${state.field.label}: ${reread.readError}")
                return@forEach
            }
            if (state.isText) {
                if (reread.textValue() != state.textValue()) {
                    issues.add("${state.field.label} did not survive the rebuild")
                }
            } else if (!reread.values().contentEquals(state.values())) {
                issues.add("${state.field.label} did not survive the rebuild")
            }
        }

        // Only bytes owned by edited fields (career or name) may differ.
        val allowed = ArrayList<IntRange>()
        changedStates().forEach { allowed.add(it.field.range) }
        save?.editedRanges()?.let { allowed.addAll(it) }
        var changed = 0
        var outside = 0
        for (i in base.indices) {
            if (exported[i] != base[i]) {
                changed++
                if (allowed.none { i in it }) outside++
            }
        }
        if (outside > 0) issues.add("$outside byte(s) changed outside the edited fields")

        return CareerVerification(
            ok = issues.isEmpty(),
            issues = issues,
            changedBytes = changed,
            changedFields = changedCount,
            detail = "${profile.game?.displayName ?: "Unknown"} · ${profile.mode.label} · " +
                "$changedCount career field(s), $changed byte(s) rewritten"
        )
    }

    private fun snapshot(state: CareerFieldState): String =
        if (state.isText) state.textValue()
        else state.values().joinToString(",")

    private fun restore(state: CareerFieldState, snapshot: String) {
        if (state.isText) {
            state.setText(snapshot)
            return
        }
        val numbers = snapshot.split(',').mapNotNull { it.toLongOrNull() }
        numbers.forEachIndexed { index, value -> state.setNumber(index, value) }
    }
}
