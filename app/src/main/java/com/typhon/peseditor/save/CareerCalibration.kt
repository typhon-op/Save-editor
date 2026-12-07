package com.typhon.peseditor.save

import com.typhon.peseditor.pes.GameProfile

/**
 * Controlled reverse engineering.
 *
 * The only honest way to establish a career offset without the game's symbols is a
 * *controlled comparison*: save a baseline, change exactly one thing in the game, save again,
 * and diff the two payloads. Every byte that moved belongs to that one field (plus its
 * neighbours, which this engine reports and refuses to auto-bind).
 *
 * The calibration engine performs that diff on two real saves of the same game and mode,
 * classifies each changed region, and lets the caller bind a region to a named career field.
 * A bound field is marked VERIFIED with the values observed on both sides as its range
 * evidence.
 */
object CareerCalibration {

    /** One contiguous run of bytes that differs between the two saves. */
    data class Change(
        val offset: Int,
        val before: ByteArray,
        val after: ByteArray
    ) {
        val length: Int get() = before.size
        val end: Int get() = offset + length

        fun beforeU32(order: ByteOrder): Long = number(before, order)
        fun afterU32(order: ByteOrder): Long = number(after, order)

        private fun number(bytes: ByteArray, order: ByteOrder): Long {
            if (bytes.size > 8) return 0L
            var value = 0L
            if (order == ByteOrder.LITTLE) {
                for (i in bytes.indices) value = value or ((bytes[i].toLong() and 0xFF) shl (8 * i))
            } else {
                for (b in bytes) value = (value shl 8) or (b.toLong() and 0xFF)
            }
            return value
        }

        fun text(bytes: ByteArray): String {
            val end = bytes.indexOf(0.toByte()).let { if (it < 0) bytes.size else it }
            return String(bytes, 0, end, Charsets.UTF_8)
        }
    }

    /** A change that looks like a single editable value, with the evidence behind it. */
    data class Proposal(
        val offset: Int,
        val length: Int,
        val kind: CareerFieldKind,
        val before: Long,
        val after: Long,
        val textBefore: String?,
        val textAfter: String?,
        val reason: String
    )

    /**
     * Every differing run between two payloads. Returns null-safe output: an empty list means
     * the saves are identical, which cannot identify a field.
     */
    fun changes(baseline: ByteArray, changed: ByteArray): List<Change> {
        val limit = minOf(baseline.size, changed.size)
        val out = ArrayList<Change>()
        var i = 0
        while (i < limit) {
            if (baseline[i] != changed[i]) {
                val start = i
                while (i < limit && baseline[i] != changed[i]) i++
                out.add(
                    Change(
                        offset = start,
                        before = baseline.copyOfRange(start, i),
                        after = changed.copyOfRange(start, i)
                    )
                )
            } else {
                i++
            }
        }
        return out
    }

    /**
     * Classifies each changed run. Long runs, or runs whose width is not a whole number of
     * bytes for one value, are reported as `STAT_RUN`/unresolved instead of being forced into
     * a scalar.
     */
    fun proposals(baseline: ByteArray, changed: ByteArray): List<Proposal> {
        val out = ArrayList<Proposal>()
        changes(baseline, changed).forEach { change ->
            val primary = classify(baseline, changed, change)
            out.add(primary)
            // A field can change in only some of its bytes (500 -> 501). Whenever the run fits
            // inside one aligned four-byte window, offer that window as a second candidate so a
            // two-byte change inside a four-byte budget is not mistaken for a u16 field.
            if (change.length in 1..4) {
                val base = align(change.offset, 4, baseline.size)
                if (base != null && (primary.kind != CareerFieldKind.U32 || primary.offset != base)) {
                    out.add(
                        Proposal(
                            base, 4, CareerFieldKind.U32,
                            read(baseline, base, 4, ByteOrder.LITTLE),
                            read(changed, base, 4, ByteOrder.LITTLE),
                            null, null,
                            "aligned four-byte window (${change.length} byte(s) changed inside it)"
                        )
                    )
                }
            }
        }
        return out.distinctBy { it.offset to it.kind }
    }

    private fun classify(baseline: ByteArray, changed: ByteArray, change: Change): Proposal {
        return run {
            // A value can change in only some of its bytes (500 -> 501 touches one byte of a
            // four-byte number), so an aligned scalar is read from the aligned window that
            // contains the run rather than from the first byte that happened to change.
            val u16Base = align(change.offset, 2, baseline.size)
            val u32Base = align(change.offset, 4, baseline.size)
            when {
                change.length <= 1 -> Proposal(
                    change.offset,
                    1,
                    CareerFieldKind.U8,
                    change.beforeU32(ByteOrder.LITTLE),
                    change.afterU32(ByteOrder.LITTLE),
                    null,
                    null,
                    "single byte"
                )

                change.length == 2 && u16Base != null -> Proposal(
                    u16Base,
                    2,
                    CareerFieldKind.U16,
                    read(baseline, u16Base, 2, ByteOrder.LITTLE),
                    read(changed, u16Base, 2, ByteOrder.LITTLE),
                    null,
                    null,
                    "two-byte little-endian value"
                )

                change.length in 3..4 && u32Base != null -> Proposal(
                    u32Base,
                    4,
                    CareerFieldKind.U32,
                    read(baseline, u32Base, 4, ByteOrder.LITTLE),
                    read(changed, u32Base, 4, ByteOrder.LITTLE),
                    null,
                    null,
                    "four-byte little-endian value (${change.length} byte(s) changed inside it)"
                )

                isText(change.before) && isText(change.after) -> Proposal(
                    change.offset,
                    change.length,
                    CareerFieldKind.TEXT,
                    0L,
                    0L,
                    change.text(change.before),
                    change.text(change.after),
                    "printable text"
                )

                else -> Proposal(
                    change.offset,
                    change.length,
                    CareerFieldKind.STAT_RUN,
                    change.beforeU32(ByteOrder.LITTLE),
                    change.afterU32(ByteOrder.LITTLE),
                    null,
                    null,
                    "run of ${change.length} byte(s); may be several adjacent fields"
                )
            }
        }
    }

    /** Rounds an offset down to a value boundary, or null when the window would not fit. */
    private fun align(offset: Int, width: Int, size: Int): Int? {
        if (width <= 0) return null
        val mask = width - 1
        val base = offset and mask.inv()
        if (base < 0) return null
        if (base + width > size) return null
        return base
    }

    private fun read(bytes: ByteArray, offset: Int, width: Int, order: ByteOrder): Long {
        var value = 0L
        if (order == ByteOrder.LITTLE) {
            for (i in 0 until width) value = value or ((bytes[offset + i].toLong() and 0xFF) shl (8 * i))
        } else {
            for (i in 0 until width) value = (value shl 8) or (bytes[offset + i].toLong() and 0xFF)
        }
        return value
    }

    private fun isText(bytes: ByteArray): Boolean = bytes.isNotEmpty() && bytes.all {
        val value = it.toInt() and 0xFF
        value == 0 || (value in 32..126) || value >= 0x80
    }

    /** Named career roles a calibration region can be bound to. */
    enum class Role(
        val id: String,
        val label: String,
        val mode: CareerMode,
        val group: CareerGroup,
        val kind: CareerFieldKind,
        val size: Int,
        val min: Long,
        val max: Long,
        val labels: List<String> = emptyList()
    ) {
        ML_MANAGER_NAME(
            "ml.managerName", "Manager name", CareerMode.MASTER_LEAGUE, CareerGroup.IDENTITY,
            CareerFieldKind.TEXT, 46, 0, 0
        ),
        ML_TRANSFER_FUNDS(
            "ml.transferFunds", "Transfer funds", CareerMode.MASTER_LEAGUE, CareerGroup.FINANCE,
            CareerFieldKind.U32, 4, 0, 99_999_999_900L
        ),
        ML_SALARY_BUDGET(
            "ml.salaryBudget", "Salary budget", CareerMode.MASTER_LEAGUE, CareerGroup.FINANCE,
            CareerFieldKind.U32, 4, 0, 99_999_999_900L
        ),

        /**
         * The Master League club's follower count.
         *
         * Deliberately has no built-in offset: the two supplied ML saves contain no per-team
         * follower table (a per-team scan of every aligned u32 inside the 0x520-byte team
         * record yields only 16-bit roster values, max 65535) and no text, so the value can
         * only be pinpointed by changing it in the game and diffing the two saves. The upper
         * bound is a safety limit for the control, not the game's own limit.
         */
        ML_FOLLOWERS(
            "ml.followers", "Followers", CareerMode.MASTER_LEAGUE, CareerGroup.FOLLOWERS,
            CareerFieldKind.U32, 4, 0, 100_000_000L
        ),
        BAL_PLAYER_NAME(
            "bal.playerName", "Career player name", CareerMode.BECOME_A_LEGEND, CareerGroup.IDENTITY,
            CareerFieldKind.TEXT, 46, 0, 0
        ),
        BAL_TRAINING(
            "bal.training", "Training progress", CareerMode.BECOME_A_LEGEND, CareerGroup.TRAINING,
            CareerFieldKind.STAT_RUN, 9, 0, 6,
            listOf(
                "Shooting", "Passing", "Dribbling", "Defence", "Speed",
                "Physical", "Stamina", "Skill training", "Position training"
            )
        ),
        BAL_FOCUS_POINTS(
            "bal.focusPoints", "Focus points", CareerMode.BECOME_A_LEGEND, CareerGroup.DEVELOPMENT,
            CareerFieldKind.U32, 4, 0, 99_999
        ),
        BAL_MANAGER_TRUST(
            "bal.managerTrust", "Manager's trust", CareerMode.BECOME_A_LEGEND, CareerGroup.DEVELOPMENT,
            CareerFieldKind.U8, 1, 0, 100
        ),
        BAL_OVERALL(
            "bal.overall", "Overall rating", CareerMode.BECOME_A_LEGEND, CareerGroup.IDENTITY,
            CareerFieldKind.U8, 1, 0, 109
        )
    }

    fun rolesFor(mode: CareerMode): List<Role> = Role.entries.filter { it.mode == mode }

    /**
     * Binds a calibrated region to a named role. The offset comes from the diff, never from a
     * constant; the role only supplies the label, bounds and grouping.
     */
    fun bind(role: Role, proposal: Proposal): CareerField = CareerField(
        id = role.id,
        label = role.label,
        group = role.group,
        kind = role.kind,
        offset = proposal.offset,
        size = role.size,
        min = role.min,
        max = role.max,
        labels = role.labels,
        confidence = FieldConfidence.VERIFIED,
        note = "calibrated: ${proposal.textBefore ?: proposal.before} -> ${proposal.textAfter ?: proposal.after} " +
            "at 0x${proposal.offset.toString(16)}"
    )

    /** Adds or replaces a bound field in a profile and returns the new profile. */
    fun withField(profile: CareerProfile, field: CareerField): CareerProfile {
        val fields = profile.fields.filterNot { it.id == field.id } + field
        return CareerProfile(
            game = profile.game,
            mode = profile.mode,
            fields = fields.sortedBy { it.offset },
            source = "calibrated",
            calibratedAt = System.currentTimeMillis()
        )
    }

    /**
     * Rejects a calibration that cannot describe the loaded payload: the offsets must be
     * inside it, and a baseline/changed pair must come from the same game and mode.
     */
    fun validatePair(
        baseline: NativeSave,
        changed: NativeSave
    ): String? {
        if (baseline.header.type.code != changed.header.type.code) {
            return "The two saves are different types (${baseline.header.type.label} vs " +
                "${changed.header.type.label}); change one thing inside the same career."
        }
        if (baseline.header.game != changed.header.game) {
            return "The two saves are from different games (${baseline.header.gameLabel} vs " +
                "${changed.header.gameLabel})."
        }
        if (baseline.bytes.size != changed.bytes.size) {
            return "The two payloads have different sizes (${baseline.bytes.size} vs " +
                "${changed.bytes.size}); a save that grew cannot be diffed field by field."
        }
        return null
    }

    /** Convenience wrapper: diff two saved files and reject mismatched pairs. */
    fun analyse(
        baseline: NativeSave,
        changed: NativeSave,
        game: GameProfile?
    ): Result {
        validatePair(baseline, changed)?.let { return Result.Rejected(it) }
        val proposals = proposals(baseline.bytes, changed.bytes)
        return if (proposals.isEmpty()) {
            Result.Rejected("The two saves are byte-identical: nothing changed, so no field can be identified.")
        } else {
            Result.Ready(proposals, game)
        }
    }

    sealed class Result {
        data class Ready(val proposals: List<Proposal>, val game: GameProfile?) : Result()
        data class Rejected(val reason: String) : Result()
    }
}
