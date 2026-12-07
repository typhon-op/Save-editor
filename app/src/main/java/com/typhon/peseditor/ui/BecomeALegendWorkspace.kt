package com.typhon.peseditor.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.typhon.peseditor.pes.GameProfile
import com.typhon.peseditor.save.CareerSlot
import com.typhon.peseditor.save.FieldKind
import com.typhon.peseditor.save.FieldRow
import com.typhon.peseditor.save.FieldStatus
import com.typhon.peseditor.save.NativeFormat
import com.typhon.peseditor.save.SectionId

private enum class BalTab(val label: String) {
    PLAYER("Created player"),
    ATTRIBUTES("Attributes"),
    CHARACTERISTICS("Characteristics"),
    TRAINING("Training"),
    EDIT("Edit & export")
}

/**
 * The Become a Legend workspace.
 *
 * It reads the Become a Legend slot only. A Master League package is reported as detected and
 * its records are never used to fill anything here.
 */
@Composable
fun BecomeALegendWorkspace(state: EditorState, accent: Color, onExport: () -> Unit) {
    val slot = state.slotBAL
    val mlSlot = state.slotML
    var tab by remember { mutableStateOf(BalTab.PLAYER) }

    Column(
        Modifier.fillMaxSize().padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        GlassPanel(Modifier.fillMaxWidth(), accent = accent, glow = true) {
            SectionHeader(
                "Become a Legend",
                "Created player, personal attributes, skills and BAL training only",
                accent,
                trailing = {
                    StatusChip(if (slot == null) FieldStatus.NOT_LOADED else FieldStatus.VERIFIED, accent)
                }
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                ChipRow(
                    options = listOf(GameProfile.PES2017, GameProfile.PES2018),
                    selected = state.careerGame ?: GameProfile.PES2017,
                    label = { it.displayName },
                    accent = accent
                ) { state.selectGame(it) }
                Spacer(Modifier.weight(1f))
                Text(
                    slot?.let { "${it.legendName.ifBlank { "unnamed player" }} · ${it.workspace.changedCount} edited" }
                        ?: "No Become a Legend package loaded",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                    color = if (slot != null) Cyber.TextMuted else Cyber.TextFaint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(8.dp))
            ChipRow(BalTab.entries.toList(), tab, { it.label }, accent) { tab = it }
        }

        if (slot == null) {
            GlassPanel(Modifier.fillMaxWidth().weight(1f), accent = accent) {
                SectionHeader("Become a Legend workspace", "Nothing loaded for this career mode", accent)
                Spacer(Modifier.height(8.dp))
                if (mlSlot != null) {
                    EmptyWorkspaceNote(
                        "Master League package detected.",
                        "Import a Become a Legend save to populate this section. The Master League " +
                            "records stay in their own workspace and are never used here.",
                        accent
                    )
                } else {
                    EmptyWorkspaceNote(
                        "No Become a Legend package loaded",
                        "Import a PES 2017 or PES 2018 Become a Legend save. Its created player, " +
                            "attributes, characteristics and training rows appear here.",
                        accent
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "The rows below exist before a load and stay visible with their real status.",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                    color = Cyber.TextFaint
                )
                Spacer(Modifier.height(6.dp))
                placeholderRows().forEach { (label, status) ->
                    FieldRowView(
                        FieldRow("bal.placeholder." + label.lowercase().replace(' ', '.'), SectionId.BECOME_A_LEGEND, label, status),
                        accent
                    ) { }
                }
            }
            return
        }

        Column(
            Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (tab) {
                BalTab.PLAYER -> CreatedPlayerCard(state, slot, accent)
                BalTab.ATTRIBUTES -> AttributesCard(slot, accent)
                BalTab.CHARACTERISTICS -> CharacteristicsCard(slot, accent)
                BalTab.TRAINING -> TrainingCard(slot, accent)
                BalTab.EDIT -> EditCard(state, slot, accent, onExport)
            }
        }
    }
}

private fun placeholderRows(): List<Pair<String, FieldStatus>> = listOf(
    "Overall rating" to FieldStatus.NOT_LOADED,
    "Shooting" to FieldStatus.NOT_LOADED,
    "Passing" to FieldStatus.NOT_LOADED,
    "Dribbling" to FieldStatus.NOT_LOADED,
    "Defence" to FieldStatus.NOT_LOADED,
    "Speed" to FieldStatus.NOT_LOADED,
    "Physical" to FieldStatus.NOT_LOADED,
    "Stamina" to FieldStatus.NOT_LOADED,
    "Height" to FieldStatus.NOT_LOADED,
    "Weight" to FieldStatus.NOT_LOADED,
    "Stronger foot" to FieldStatus.NOT_LOADED,
    "Form" to FieldStatus.NOT_LOADED,
    "Manager trust" to FieldStatus.NOT_LOADED,
    "Focus points" to FieldStatus.NOT_LOADED
)

// ----------------------------------------------------------------- created player

@Composable
private fun CreatedPlayerCard(state: EditorState, slot: CareerSlot, accent: Color) {
    val player = slot.legendPlayer
    val nameStatus = if (player != null) FieldStatus.VERIFIED else FieldStatus.NOT_VERIFIED
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        GlassPanel(Modifier.fillMaxWidth(), accent = accent) {
            SectionHeader("Created player", "Decoded from this Become a Legend package", accent) {
                StatusChip(nameStatus, accent)
            }
            Spacer(Modifier.height(6.dp))
            KeyValue("Created player's name", slot.legendName.ifBlank { "—" })
            KeyValue("Game version", slot.game.displayName)
            KeyValue("Career mode", "Become a Legend")
            KeyValue("Club", slot.club)
            KeyValue("League", slot.league)
            KeyValue("Season date", slot.seasonDate)
            KeyValue("Save data", slot.pkg.dataPath)
            KeyValue("Package", slot.pkg.label())
            KeyValue("Player ID", "— (not stored as a plain id in this payload)")
            KeyValue("Position", "— (no verified column)")
            KeyValue(
                "Player record",
                player?.let { "#${it.index + 1} · 0x%X".format(it.offset) } ?: "not in this save's name table"
            )
            Spacer(Modifier.height(6.dp))
            FieldRowView(
                FieldRow(
                    id = "bal.player",
                    section = SectionId.BECOME_A_LEGEND,
                    label = "Created player name",
                    status = nameStatus,
                    value = slot.legendName.ifBlank { "—" },
                    offset = player?.let { it.offset + NativeFormat.PLAYER_NAME } ?: -1,
                    width = 46,
                    editable = player != null,
                    kind = FieldKind.TEXT,
                    note = if (player != null) {
                        "Written through the verified 46-byte name field of record #${player.index + 1}."
                    } else {
                        "The package names the career player, but that player is a real roster record and " +
                            "has no entry in this save's name table, so no field is exposed for writing."
                    }
                ),
                accent
            ) { text ->
                val target = player ?: return@FieldRowView
                state.notify(state.wsSetPlayerName(target.index, text) ?: "Created player name updated")
            }
        }

        GlassPanel(Modifier.fillMaxWidth(), accent = accent) {
            SectionHeader("Actual player information", "Where the name really lives", accent)
            Spacer(Modifier.height(6.dp))
            KeyValue("Career description name", slot.careerMeta?.playerName ?: "—")
            KeyValue(
                "Name text offsets",
                slot.workspace.balNameOffsets().take(4).joinToString(", ") { "0x%X".format(it) }
                    .ifBlank { "not found in this payload" }
            )
            KeyValue("Named records in this package", "${slot.workspace.namedCount} of ${slot.workspace.players.size}")
            Spacer(Modifier.height(6.dp))
            Text(
                "The offsets above are reported as evidence, not written: the field width and terminator " +
                    "of the career block were not established, so editing them could corrupt the save.",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                color = Cyber.TextFaint
            )
        }
    }
}

// -------------------------------------------------------------------- attributes

@Composable
private fun AttributesCard(slot: CareerSlot, accent: Color) {
    val labels = listOf(
        "Overall rating", "Shooting", "Passing", "Dribbling", "Defence", "Speed", "Physical", "Stamina"
    )
    GlassPanel(Modifier.fillMaxWidth(), accent = accent) {
        SectionHeader("Player attributes", "Become a Legend only · ${labels.size} rows", accent) {
            StatusChip(FieldStatus.NOT_VERIFIED, accent)
        }
        Spacer(Modifier.height(6.dp))
        labels.forEach { label ->
            FieldRowView(
                FieldRow(
                    id = "bal." + label.lowercase().replace(' ', '.'),
                    section = SectionId.ATTRIBUTES,
                    label = label,
                    status = FieldStatus.NOT_VERIFIED,
                    value = "—",
                    kind = FieldKind.NUMBER
                ),
                accent
            ) { }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "No attribute column inside the 632-byte record could be tied to a named game value from " +
                "the supplied saves, so none of these rows is editable and no number is invented.",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
            color = Cyber.TextFaint
        )
    }
}

// -------------------------------------------------------------- characteristics

@Composable
private fun CharacteristicsCard(slot: CareerSlot, accent: Color) {
    GlassPanel(Modifier.fillMaxWidth(), accent = accent) {
        SectionHeader("Player characteristics", "Skills, styles and physical traits", accent) {
            StatusChip(FieldStatus.NOT_VERIFIED, accent)
        }
        Spacer(Modifier.height(6.dp))
        ExpandableGroup("Skills", accent) {
            listOf("Skills", "Playing styles", "Form", "Injury resistance").forEach { label ->
                FieldRowView(balRow("skill." + label.lowercase().replace(' ', '.'), label), accent) { }
            }
        }
        ExpandableGroup("Physical", accent) {
            listOf("Height", "Weight", "Stronger foot", "Weak foot usage", "Weak foot accuracy").forEach { label ->
                FieldRowView(balRow("phys." + label.lowercase().replace(' ', '.'), label), accent) { }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "These are listed because the game shows them, but no byte range in the supplied Become a " +
                "Legend packages could be tied to any of them.",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
            color = Cyber.TextFaint
        )
    }
}

// ----------------------------------------------------------------- BAL training

@Composable
private fun TrainingCard(slot: CareerSlot, accent: Color) {
    GlassPanel(Modifier.fillMaxWidth(), accent = accent) {
        SectionHeader("BAL training", "Training categories, focus points, trust", accent) {
            StatusChip(FieldStatus.NOT_VERIFIED, accent)
        }
        Spacer(Modifier.height(6.dp))
        listOf("Skill training", "Position training", "Focus points", "Manager trust").forEach { label ->
            FieldRowView(balRow("bal." + label.lowercase().replace(' ', '.'), label), accent) { }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "Training state changes every match, so binding it needs two saves of the same career taken " +
                "before and after a single in-game change. Until then these rows stay read-only.",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
            color = Cyber.TextFaint
        )
    }
}

private fun balRow(id: String, label: String) = FieldRow(
    id = id,
    section = SectionId.BAL_TRAINING,
    label = label,
    status = FieldStatus.NOT_VERIFIED,
    value = "—",
    kind = FieldKind.NUMBER
)

// ------------------------------------------------------------------- edit/export

@Composable
private fun EditCard(state: EditorState, slot: CareerSlot, accent: Color, onExport: () -> Unit) {
    val player = slot.legendPlayer
    GlassPanel(Modifier.fillMaxWidth(), accent = accent) {
        SectionHeader("BAL editing", "This package only · ${slot.workspace.changedCount} field(s) edited", accent)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NeonButton(
                "Undo",
                { state.wsUndo() },
                accent = Cyber.Magenta,
                enabled = slot.workspace.canUndo
            )
            NeonButton(
                "Revert changes",
                { state.wsRevertAll() },
                accent = Cyber.Magenta,
                enabled = slot.workspace.changedCount > 0
            )
            NeonButton("Export BAL package", onExport, accent = accent, filled = true, enabled = state.canExport)
        }
        Spacer(Modifier.height(8.dp))
        KeyValue("Selected player", player?.name ?: slot.legendName.ifBlank { "—" })
        KeyValue("Undo stack", "${slot.workspace.undoStack.size} change(s)")
        KeyValue("Exported", state.lastExported ?: "—")
        Spacer(Modifier.height(6.dp))
        val check = slot.exportVerification
        if (check == null) {
            Text(
                "Export rebuilds the package, re-imports it, re-reads every edited field and only then " +
                    "writes the file. The result appears here.",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                color = Cyber.TextFaint
            )
        } else {
            StatusChip(if (check.ok) FieldStatus.VERIFIED else FieldStatus.UNSUPPORTED, accent)
            Spacer(Modifier.height(4.dp))
            KeyValue("Fields rewritten", "${check.changedFields}")
            KeyValue("Bytes rewritten", "${check.changedBytes}")
            Text(check.detail, style = MaterialTheme.typography.bodySmall, color = Cyber.TextMuted)
            check.issues.forEach {
                Text(it, style = MaterialTheme.typography.bodySmall, color = Cyber.Magenta)
            }
        }
    }
}
