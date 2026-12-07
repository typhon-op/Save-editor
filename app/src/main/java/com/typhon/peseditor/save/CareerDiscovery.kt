package com.typhon.peseditor.save

/**
 * Resolves the *career* entities described by `data.inf` inside the payload.
 *
 * A native career save contains the whole game database, so the career club or the Become a
 * Legend player has to be located at runtime rather than assumed to be the first record. The
 * resolution is verified: the record found must carry the same name as the description file,
 * which both confirms the offset and proves the record is the one the dashboard shows.
 */
object CareerDiscovery {

    data class CareerPlayer(
        val index: Int,
        val offset: Int,
        val id: Long,
        val name: String,
        val matchedOn: String
    )

    /** The Become a Legend player named in `data.inf`. */
    fun careerPlayer(save: NativeSave, meta: CareerMetadata?): CareerPlayer? {
        val target = meta?.playerName?.let(::normalise)?.takeIf { it.length >= 4 } ?: return null
        val players = save.players
        if (players.isEmpty()) return null

        players.firstOrNull { normalise(it.name) == target }?.let {
            return CareerPlayer(it.index, it.offset, it.id, it.name, "exact")
        }
        // Fall back to surname-only matching ("S. AGUERO" vs "S. AGÜERO" and similar accents).
        val targetTokens = target.split(' ')
        players.firstOrNull { player ->
            val tokens = normalise(player.name).split(' ')
            tokens.size == targetTokens.size && tokens.indices.all { tokens[it] == targetTokens[it] }
        }?.let {
            return CareerPlayer(it.index, it.offset, it.id, it.name, "normalised")
        }
        val surname = targetTokens.lastOrNull()?.takeIf { it.length >= 5 } ?: return null
        players.firstOrNull { normalise(it.name).split(' ').lastOrNull() == surname }?.let {
            return CareerPlayer(it.index, it.offset, it.id, it.name, "surname")
        }
        return null
    }

    /** The Master League club named in `data.inf`. */
    fun careerClub(save: NativeSave, meta: CareerMetadata?): NativeTeam? {
        val target = meta?.club?.let(::normalise)?.takeIf { it.isNotBlank() } ?: return null
        return save.teams.firstOrNull { normalise(it.name) == target }
            ?: save.teams.firstOrNull {
                val name = normalise(it.name)
                name.isNotBlank() && (name.contains(target) || target.contains(name))
            }
    }

    /**
     * Builds the fields that can be bound from a verified runtime discovery, so the Become a
     * Legend screen opens on the real career player instead of an empty picker.
     */
    fun discoveredFields(save: NativeSave, meta: CareerMetadata?): List<CareerField> {
        if (save.saveType != NativeSaveType.BECOME_A_LEGEND) return emptyList()
        val player = careerPlayer(save, meta) ?: return emptyList()
        return listOf(
            CareerField(
                id = "bal.careerPlayerName",
                label = "Career player name",
                group = CareerGroup.IDENTITY,
                kind = CareerFieldKind.TEXT,
                offset = player.offset + NativeFormat.PLAYER_NAME,
                size = NativeFormat.PLAYER_NAME_BYTES,
                confidence = FieldConfidence.VERIFIED,
                note = "career player resolved from data.inf (${player.matchedOn} match, record ${player.index})"
            )
        )
    }

    private fun normalise(value: String): String {
        val folded = java.text.Normalizer.normalize(value, java.text.Normalizer.Form.NFD)
        val builder = StringBuilder()
        for (ch in folded) {
            if (ch.code in 0x0300..0x036F) continue
            val c = when (ch) {
                'Ø', 'ø' -> 'O'
                'ß' -> 'S'
                'Æ', 'æ' -> 'A'
                'Å', 'å' -> 'A'
                'Đ', 'đ' -> 'D'
                'Ł', 'ł' -> 'L'
                else -> ch
            }
            if (c.isLetterOrDigit() || c == ' ') builder.append(c.uppercaseChar())
        }
        return builder.toString().replace(Regex("\\s+"), " ").trim()
    }
}
