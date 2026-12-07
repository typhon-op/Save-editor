package com.typhon.peseditor.save

import com.typhon.peseditor.pes.GameProfile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** The two career modes this editor understands. */
enum class CareerMode(val code: String, val label: String) {
    MASTER_LEAGUE("ML", "Master League"),
    BECOME_A_LEGEND("BAL", "Become a Legend");

    companion object {
        fun forSaveType(type: NativeSaveType): CareerMode? = when (type) {
            NativeSaveType.MASTER_LEAGUE -> MASTER_LEAGUE
            NativeSaveType.BECOME_A_LEGEND -> BECOME_A_LEGEND
            else -> null
        }

        fun fromCode(code: String): CareerMode? = entries.firstOrNull { it.code == code }
    }
}

/** How a career field is stored in the save payload. */
enum class CareerFieldKind {
    /** Fixed-width, NUL-terminated text. */
    TEXT,
    U8,
    U16,
    U32,
    /** A run of single-byte values, e.g. the nine training categories. */
    STAT_RUN,
    /** One or more bytes read as a little-endian bit set. */
    FLAG_MASK
}

/**
 * Evidence level of a field.
 *
 * VERIFIED means the offset, width, type, range and dependencies were established from a
 * real save (or a controlled baseline -> changed pair) and the value survives a rebuild.
 * EXPERIMENTAL fields are never enabled without an explicit opt-in and a warning.
 */
enum class FieldConfidence { VERIFIED, EXPERIMENTAL }

/** Logical grouping used by the career screens. */
enum class CareerGroup(val label: String) {
    IDENTITY("Identity"),
    FOLLOWERS("Followers"),
    FINANCE("Finances"),
    TRAINING("Training"),
    DEVELOPMENT("Development"),
    SKILLS("Skills"),
    STYLE("Playing style")
}

enum class ByteOrder { LITTLE, BIG }

/**
 * One editable career field.
 *
 * `offset` is absolute inside the career payload (`data.bin`). `size` is the byte width for
 * TEXT and FLAG_MASK, the category count for STAT_RUN (one byte each) and ignored otherwise.
 */
data class CareerField(
    val id: String,
    val label: String,
    val group: CareerGroup,
    val kind: CareerFieldKind,
    val offset: Int,
    val size: Int = 1,
    val min: Long = 0L,
    val max: Long = 0L,
    val order: ByteOrder = ByteOrder.LITTLE,
    val encoding: String = "UTF-8",
    /** Multiplier applied for display, e.g. 100 when the game stores pennies. */
    val scale: Long = 1L,
    val currency: Boolean = false,
    val confidence: FieldConfidence = FieldConfidence.EXPERIMENTAL,
    val note: String = "",
    /** Display names for STAT_RUN categories or FLAG_MASK bits, in storage order. */
    val labels: List<String> = emptyList()
) {
    val isVerified: Boolean get() = confidence == FieldConfidence.VERIFIED

    /** Number of bytes this field occupies. */
    val byteLength: Int
        get() = when (kind) {
            CareerFieldKind.TEXT, CareerFieldKind.FLAG_MASK -> size
            CareerFieldKind.STAT_RUN -> size
            else -> if (size > 0) size else 1
        }

    val range: IntRange get() = offset until (offset + byteLength)

    fun fitsIn(payloadSize: Int): Boolean = offset >= 0 && byteLength > 0 && offset + byteLength <= payloadSize
}

/**
 * Every career field that has been bound for one game/mode combination.
 *
 * A profile is deliberately data, not code: it is produced from verified offsets (or from a
 * controlled calibration) and persisted, so an offset is never hard-coded as editable
 * without evidence.
 */
class CareerProfile(
    val game: GameProfile?,
    val mode: CareerMode,
    val fields: List<CareerField>,
    val source: String,
    val calibratedAt: Long = 0L
) {
    fun grouped(): Map<CareerGroup, List<CareerField>> =
        fields.groupBy { it.group }.toSortedMap(compareBy { it.ordinal })

    fun verified(): List<CareerField> = fields.filter { it.isVerified }

    fun experimental(): List<CareerField> = fields.filterNot { it.isVerified }

    fun has(fieldId: String): Boolean = fields.any { it.id == fieldId }

    fun toJson(): String {
        val root = JSONObject()
        root.put("version", 1)
        root.put("game", game?.name ?: "UNKNOWN")
        root.put("mode", mode.code)
        root.put("source", source)
        root.put("calibratedAt", calibratedAt)
        val array = JSONArray()
        fields.forEach { field ->
            array.put(
                JSONObject().apply {
                    put("id", field.id)
                    put("label", field.label)
                    put("group", field.group.name)
                    put("kind", field.kind.name)
                    put("offset", field.offset)
                    put("size", field.size)
                    put("min", field.min)
                    put("max", field.max)
                    put("order", field.order.name)
                    put("encoding", field.encoding)
                    put("scale", field.scale)
                    put("currency", field.currency)
                    put("confidence", field.confidence.name)
                    put("note", field.note)
                    put("labels", JSONArray(field.labels))
                }
            )
        }
        root.put("fields", array)
        return root.toString(2)
    }

    companion object {
        fun empty(game: GameProfile?, mode: CareerMode) =
            CareerProfile(game, mode, emptyList(), "not calibrated")

        fun fromJson(text: String): CareerProfile? = runCatching {
            val root = JSONObject(text)
            val game = runCatching { GameProfile.valueOf(root.optString("game")) }.getOrNull()
            val mode = CareerMode.fromCode(root.optString("mode")) ?: return null
            val array = root.optJSONArray("fields") ?: JSONArray()
            val fields = ArrayList<CareerField>()
            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)
                val labels = ArrayList<String>()
                item.optJSONArray("labels")?.let { list ->
                    for (j in 0 until list.length()) labels.add(list.optString(j))
                }
                fields.add(
                    CareerField(
                        id = item.getString("id"),
                        label = item.optString("label", item.getString("id")),
                        group = runCatching { CareerGroup.valueOf(item.optString("group", "IDENTITY")) }
                            .getOrDefault(CareerGroup.IDENTITY),
                        kind = runCatching { CareerFieldKind.valueOf(item.optString("kind", "U32")) }
                            .getOrDefault(CareerFieldKind.U32),
                        offset = item.getInt("offset"),
                        size = item.optInt("size", 1),
                        min = item.optLong("min", 0L),
                        max = item.optLong("max", 0L),
                        order = runCatching { ByteOrder.valueOf(item.optString("order", "LITTLE")) }
                            .getOrDefault(ByteOrder.LITTLE),
                        encoding = item.optString("encoding", "UTF-8"),
                        scale = item.optLong("scale", 1L).coerceAtLeast(1L),
                        currency = item.optBoolean("currency", false),
                        confidence = runCatching { FieldConfidence.valueOf(item.optString("confidence", "EXPERIMENTAL")) }
                            .getOrDefault(FieldConfidence.EXPERIMENTAL),
                        note = item.optString("note", ""),
                        labels = labels
                    )
                )
            }
            CareerProfile(game, mode, fields, root.optString("source", "profile"), root.optLong("calibratedAt", 0L))
        }.getOrNull()
    }
}

/**
 * Persists one [CareerProfile] per game/mode so calibrated offsets survive an app restart.
 * Profiles live in the app's private storage, never inside the save being edited.
 */
class CareerProfileStore(private val directory: File) {

    init {
        directory.mkdirs()
    }

    private fun key(game: GameProfile?, mode: CareerMode): String =
        "${game?.name ?: "UNKNOWN"}-${mode.code}"

    fun fileFor(game: GameProfile?, mode: CareerMode): File =
        File(directory, "${key(game, mode)}.json")

    fun load(game: GameProfile?, mode: CareerMode): CareerProfile {
        val file = fileFor(game, mode)
        if (!file.exists()) return CareerProfile.empty(game, mode)
        return runCatching { CareerProfile.fromJson(file.readText()) }
            .getOrNull()
            ?: CareerProfile.empty(game, mode)
    }

    fun save(profile: CareerProfile) {
        fileFor(profile.game, profile.mode).writeText(profile.toJson())
    }

    fun delete(game: GameProfile?, mode: CareerMode) {
        fileFor(game, mode).delete()
    }
}
