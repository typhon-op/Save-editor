package com.typhon.peseditor.pes

/** Absolute position of a numeric field inside the decrypted PES data block. */
data class FieldRef(val byte: Int, val bit: Int, val width: Int)

data class Change(val label: String, val oldValue: Int, val newValue: Int)

data class StringChange(val label: String, val oldValue: String, val newValue: String)

/**
 * One player entry decoded from an EDIT payload. Numeric values keep their verified
 * bit positions so the writer only touches the fields the user actually changed.
 */
class PlayerRecord(val base: Int) {
    /** Compact storage: 21,000 records must fit comfortably on a low-end phone. */
    val values = IntArray(FIELD_SLOTS)
    val original = IntArray(FIELD_SLOTS)

    var name: String = ""
    var shirtName: String = ""
    var nameOffset: Int = -1
    var shirtOffset: Int = -1
    var nameBytes: Int = 46
    var shirtBytes: Int = 18
    var originalName: String = ""
    var originalShirt: String = ""

    val skills = BooleanArray(41)
    val skillsOriginal = BooleanArray(41)
    var skillRefs: Array<FieldRef?> = emptyArray()

    val comStyles = BooleanArray(7)
    val comStylesOriginal = BooleanArray(7)
    var comStyleRefs: Array<FieldRef?> = emptyArray()

    val playable = BooleanArray(13)
    val playableOriginal = BooleanArray(13)
    var playableRefs: Array<FieldRef?> = emptyArray()

    /** Raw 2-bit position code as stored by the game (3 = playable, 0 = not playable). */
    val playableCodes = IntArray(13)

    fun playableCode(index: Int): Int = playableCodes[index]

    val club: TeamRecord? get() = _club
    internal var _club: TeamRecord? = null

    fun get(key: String): Int = values[F.slot(key)]

    fun set(key: String, value: Int) {
        val range = F.range(key)
        values[F.slot(key)] = value.coerceIn(range.first, range.last)
    }

    internal fun raw(key: String): Int = values[F.slot(key)]

    internal fun putRaw(key: String, value: Int) {
        values[F.slot(key)] = value
    }

    internal fun putOriginal(key: String, value: Int) {
        original[F.slot(key)] = value
    }

    internal fun originalOf(key: String): Int = original[F.slot(key)]

    fun overall(): Int {
        val gk = get(F.GK)
        val isKeeper = get(F.REG_POS) == 0 || gk >= 70
        val outfield = (get(F.ATK) + get(F.BALL_CONTROL) + get(F.DRIBBLING) + get(F.LOW_PASS) +
            get(F.LOFTED_PASS) + get(F.FINISHING) + get(F.SPEED) + get(F.EXPLOSIVE_POWER) +
            get(F.BODY_CONTROL) + get(F.STAMINA)) / 10
        val keeper = (gk + get(F.CATCHING) + get(F.CLEARING) + get(F.REFLEXES) + get(F.COVERAGE) +
            get(F.JUMP) + get(F.BODY_CONTROL)) / 7
        return if (isKeeper) keeper else outfield
    }

    fun isDirty(): Boolean = numericChanges().isNotEmpty() || stringChanges().isNotEmpty() ||
        skills.indices.any { skills[it] != skillsOriginal[it] } ||
        comStyles.indices.any { comStyles[it] != comStylesOriginal[it] } ||
        playable.indices.any { playable[it] != playableOriginal[it] }

    fun numericChanges(): List<Change> = F.numericKeys.mapNotNull { key ->
        val slot = F.slot(key)
        val old = original[slot]
        val new = values[slot]
        if (old != new) Change(F.labels[key] ?: key, old, new) else null
    }

    fun stringChanges(): List<StringChange> = buildList {
        if (name != originalName) add(StringChange("Player name", originalName, name))
        if (shirtName != originalShirt) add(StringChange("Shirt name", originalShirt, shirtName))
    }

    fun skillChanges(): List<Change> = skills.indices.mapNotNull { i ->
        if (skills[i] == skillsOriginal[i]) null
        else Change(Skills.name(i), if (skillsOriginal[i]) 1 else 0, if (skills[i]) 1 else 0)
    }

    fun comStyleChanges(): List<Change> = comStyles.indices.mapNotNull { i ->
        if (comStyles[i] == comStylesOriginal[i]) null
        else Change(Skills.comName(i), if (comStylesOriginal[i]) 1 else 0, if (comStyles[i]) 1 else 0)
    }

    fun playableChanges(): List<Change> = playable.indices.mapNotNull { i ->
        if (playable[i] == playableOriginal[i]) null
        else Change(Positions.playableLabel(i), if (playableOriginal[i]) 1 else 0, if (playable[i]) 1 else 0)
    }

    fun revertAll() {
        original.copyInto(values)
        name = originalName
        shirtName = originalShirt
        skillsOriginal.copyInto(skills)
        comStylesOriginal.copyInto(comStyles)
        playableOriginal.copyInto(playable)
    }

    fun displayName(): String = name.ifBlank { "Player ${get(F.ID)}" }

    companion object {
        const val FIELD_SLOTS = 192
    }

    fun positionLabel(): String = Positions.registeredLabel(get(F.REG_POS))
}

/** A club/team entry (name + 32 player references + squad numbers). */
class TeamRecord(val id: Long) {
    var name: String = ""
    var shortName: String = ""
    var nameOffset: Int = -1
    val playerIds = LongArray(32)
    val numbers = IntArray(32)

    fun playersOnTeam(): Int = playerIds.count { it != 0L }
}
