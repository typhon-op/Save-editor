package com.typhon.peseditor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.typhon.peseditor.save.CareerCalibration
import com.typhon.peseditor.save.CareerFieldKind
import com.typhon.peseditor.save.CareerFieldState
import com.typhon.peseditor.save.CareerGroup
import com.typhon.peseditor.save.CareerMode
import com.typhon.peseditor.save.CareerValueFormat
import com.typhon.peseditor.save.FieldConfidence

/**
 * The Master League / Become a Legend workspace.
 *
 * Everything here is rendered from the loaded career package: the club or player named by the
 * package description, the verified fields bound to this save, and the calibration workbench
 * that turns a baseline/changed save pair into verified offsets. Controls exist only for fields
 * that are bound; nothing is displayed as editable without a byte range behind it.
 */
@Composable
fun CareerWorkspace(
    state: EditorState,
    accent: Color,
    mode: CareerMode,
    onExport: () -> Unit
) {
    val editor = state.careerEditor
    val profile = state.careerProfile
    if (editor == null || profile == null) {
        EmptyState(
            "${mode.label} not loaded",
            "Open a ${mode.label} package from a native-port backup. " +
                "Master League and Become a Legend packages are classified from the save header."
        )
        return
    }

    Row(Modifier.fillMaxSize().padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1.05f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            CareerHeaderPanel(state, accent, mode, onExport)
            GlassPanel(Modifier.fillMaxWidth().weight(1f), accent = accent) {
                SectionHeader(
                    "${mode.label} fields",
                    "${profile.fields.size} bound field(s) · ${editor.changedCount} edited",
                    accent
                )
                Spacer(Modifier.height(8.dp))
                if (mode == CareerMode.MASTER_LEAGUE) {
                    FollowersSection(state, accent)
                    Spacer(Modifier.height(10.dp))
                }
                if (profile.fields.isEmpty()) {
                    EmptyState(
                        "No career field bound yet",
                        "This save's career tables have not been calibrated. Use the calibration panel " +
                            "on the right with two saves of the same career - a baseline, then the same " +
                            "career after changing one value in the game - to bind a field. " +
                            "Offsets are never guessed."
                    )
                } else {
                    val groups = profile.grouped()
                    LazyColumn(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        groups.forEach { (group, fields) ->
                            item(key = group.name) { GroupHeader(group, accent) }
                            items(fields, key = { it.id }) { field ->
                                val fieldState = state.careerState(field.id)
                                if (fieldState != null) {
                                    CareerFieldCard(state, fieldState, accent)
                                }
                            }
                        }
                    }
                }
            }
        }

        Column(Modifier.weight(0.95f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            CareerVerificationPanel(state, accent)
            CalibrationPanel(state, accent, mode, Modifier.weight(1f))
        }
    }
}

@Composable
private fun CareerHeaderPanel(
    state: EditorState,
    accent: Color,
    mode: CareerMode,
    onExport: () -> Unit
) {
    val pkg = state.nativePackage
    val save = pkg?.save
    val meta = state.careerMeta
    val balPlayer = if (mode == CareerMode.BECOME_A_LEGEND && save != null) {
        com.typhon.peseditor.save.CareerDiscovery.careerPlayer(save, meta)
    } else {
        null
    }
    val mlClub = if (mode == CareerMode.MASTER_LEAGUE && save != null) {
        com.typhon.peseditor.save.CareerDiscovery.careerClub(save, meta)
    } else {
        null
    }
    GlassPanel(Modifier.fillMaxWidth(), accent = accent, glow = true) {
        SectionHeader(
            mode.label,
            "Android native port · plain package, no STFS container",
            accent
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Metric("Game", save?.header?.gameLabel ?: "—", accent)
            Metric("Package", pkg?.folder?.trimEnd('/')?.ifBlank { "data.bin" } ?: "—", accent)
            Metric("Edited", "${state.careerChangedCount}", accent)
        }
        Spacer(Modifier.height(8.dp))
        if (mode == CareerMode.BECOME_A_LEGEND) {
            InfoRow("Career player", meta?.playerName ?: balPlayer?.name ?: "not named in package")
            if (balPlayer != null) {
                InfoRow("Player record", "#${balPlayer.index} · id ${balPlayer.id} · 0x%X".format(balPlayer.offset))
                InfoRow("Resolution", "${balPlayer.matchedOn} match in the player name table")
            }
            InfoRow("Club", meta?.club ?: "—")
        } else {
            InfoRow("Career club", meta?.club ?: mlClub?.name ?: "—")
            InfoRow(
                "Team record",
                mlClub?.let { "#${it.index} · id ${it.id} · 0x%X".format(it.offset) } ?: "—"
            )
        }
        InfoRow("League", meta?.league ?: "—")
        InfoRow("Season date", meta?.seasonDate ?: "—")
        InfoRow("Package title", pkg?.title ?: "—")
        Spacer(Modifier.height(8.dp))
        Divider()
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NeonButton("Export + verify", onExport, accent = accent, filled = true, enabled = state.canExport)
            NeonButton("Backup original", { state.ensureCareerBackup(); state.makeBackup() }, accent = Cyber.Lime)
            NeonButton(
                "Undo",
                { state.undoCareer() },
                accent = Cyber.Magenta,
                enabled = state.careerEditor?.canUndo == true
            )
            NeonButton("Revert all", { state.revertAll() }, accent = Cyber.Magenta)
        }
    }
}

/**
 * Master League Followers section.
 *
 * The control appears once a followers field is bound for this game/mode by the calibration
 * workbench. Until then the section states exactly what is missing instead of showing a
 * number that would be a guess.
 */
@Composable
private fun FollowersSection(state: EditorState, accent: Color) {
    val followers = state.careerState("ml.followers")
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Cyber.PanelHigh.copy(alpha = 0.55f))
            .border(
                1.dp,
                if (followers != null) accent.copy(alpha = 0.55f) else Cyber.Border,
                RoundedCornerShape(10.dp)
            )
            .padding(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "FOLLOWERS",
                style = MaterialTheme.typography.labelMedium.copy(
                    letterSpacing = 1.5.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = if (followers != null) accent else Cyber.TextMuted,
                modifier = Modifier.weight(1f)
            )
            if (followers != null) {
                ConfidenceBadge(FieldConfidence.VERIFIED, accent)
                Spacer(Modifier.width(6.dp))
                Text(
                    "0x%X".format(followers.field.offset),
                    style = NumberStyle.copy(fontSize = 9.sp),
                    color = Cyber.TextFaint
                )
            } else {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Cyber.Magenta.copy(alpha = 0.15f))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(
                        "NOT BOUND",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 7.sp, fontWeight = FontWeight.Bold),
                        color = Cyber.Magenta
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        if (followers != null) {
            Text(
                "Club followers for this Master League career. The offset was established by a " +
                    "controlled baseline/changed comparison for this save family.",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                color = Cyber.TextFaint
            )
            Spacer(Modifier.height(6.dp))
            NumberCareerField(state, followers, accent)
        } else {
            Text(
                "The followers field is not established for this save yet, so no value is shown " +
                    "and nothing can be written. The supplied ML saves contain no per-team follower " +
                    "table and no text naming it, so it cannot be identified from one save.",
                style = MaterialTheme.typography.bodySmall,
                color = Cyber.TextMuted
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "To enable it: save a baseline, change only the follower count in the game, save " +
                    "again, import both, then use Calibration \u2192 Analyse pair \u2192 Bind as Followers.",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                color = Cyber.TextFaint
            )
        }
    }
}

@Composable
private fun GroupHeader(group: CareerGroup, accent: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(6.dp).clip(RoundedCornerShape(50)).background(accent))
        Spacer(Modifier.width(7.dp))
        Text(
            group.label.uppercase(),
            style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold),
            color = accent
        )
    }
}

@Composable
private fun CareerFieldCard(state: EditorState, fieldState: CareerFieldState, accent: Color) {
    val field = fieldState.field
    val locked = field.confidence == FieldConfidence.EXPERIMENTAL && !state.experimentalEnabled
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Cyber.Panel.copy(alpha = 0.55f))
            .border(
                1.dp,
                if (fieldState.isDirty) Cyber.Lime.copy(alpha = 0.7f)
                else if (locked) Cyber.Magenta.copy(alpha = 0.4f)
                else Cyber.Border,
                RoundedCornerShape(10.dp)
            )
            .padding(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                field.label,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = if (locked) Cyber.TextFaint else Cyber.Text,
                modifier = Modifier.weight(1f)
            )
            ConfidenceBadge(field.confidence, accent)
            Spacer(Modifier.width(6.dp))
            Text(
                "0x%X".format(field.offset),
                style = NumberStyle.copy(fontSize = 9.sp),
                color = Cyber.TextFaint
            )
        }
        if (field.note.isNotBlank()) {
            Text(field.note, style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp), color = Cyber.TextFaint)
        }
        Spacer(Modifier.height(6.dp))
        when {
            fieldState.readError != null ->
                Text(fieldState.readError ?: "", style = MaterialTheme.typography.bodySmall, color = Cyber.Magenta)

            locked -> Text(
                "Experimental field: enable experimental editing on the right to unlock it.",
                style = MaterialTheme.typography.bodySmall,
                color = Cyber.Magenta
            )

            field.kind == CareerFieldKind.TEXT -> TextCareerField(state, fieldState, accent)
            field.kind == CareerFieldKind.STAT_RUN -> StatRunCareerField(state, fieldState, accent)
            field.kind == CareerFieldKind.FLAG_MASK -> FlagCareerField(state, fieldState, accent)
            else -> NumberCareerField(state, fieldState, accent)
        }
    }
}

@Composable
private fun ConfidenceBadge(confidence: FieldConfidence, accent: Color) {
    val verified = confidence == FieldConfidence.VERIFIED
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background((if (verified) accent else Cyber.Magenta).copy(alpha = 0.15f))
            .padding(horizontal = 7.dp, vertical = 2.dp)
    ) {
        Text(
            if (verified) "VERIFIED" else "EXPERIMENTAL",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 7.sp, fontWeight = FontWeight.Bold),
            color = if (verified) accent else Cyber.Magenta
        )
    }
}

@Composable
private fun TextCareerField(state: EditorState, fieldState: CareerFieldState, accent: Color) {
    var draft by remember(fieldState.field.id, fieldState.originalTextValue()) {
        mutableStateOf(fieldState.textValue())
    }
    var error by remember(fieldState.field.id) { mutableStateOf<String?>(null) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            Modifier
                .weight(1f)
                .clip(RoundedCornerShape(8.dp))
                .background(Cyber.PanelHigh)
                .border(1.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                .padding(horizontal = 9.dp, vertical = 7.dp)
        ) {
            BasicTextField(
                value = draft,
                onValueChange = { draft = it },
                singleLine = true,
                textStyle = TextStyle(color = Cyber.Text, fontSize = 13.sp),
                cursorBrush = SolidColor(accent),
                modifier = Modifier.fillMaxWidth()
            )
        }
        NeonButton("Set", {
            error = state.setCareerText(fieldState.field.id, draft.trim())
        }, accent = accent)
        NeonButton("Reset", {
            state.revertCareerField(fieldState.field.id)
            draft = fieldState.originalTextValue()
            error = null
        }, accent = Cyber.TextMuted)
    }
    if (error != null) {
        Text(error ?: "", style = MaterialTheme.typography.bodySmall, color = Cyber.Magenta)
    }
    Text(
        "Stored ${fieldState.originalTextValue().length} of ${fieldState.field.size - 1} bytes · " +
            "original \"${fieldState.originalTextValue()}\"",
        style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
        color = Cyber.TextFaint
    )
}

@Composable
private fun NumberCareerField(state: EditorState, fieldState: CareerFieldState, accent: Color) {
    val field = fieldState.field
    var draft by remember(field.id, fieldState.value()) { mutableStateOf(fieldState.value().toString()) }
    var error by remember(field.id) { mutableStateOf<String?>(null) }
    val value = fieldState.value()
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        NeonButton("−", { state.adjustCareerNumber(field.id, 0, -step(field)) }, accent = Cyber.TextMuted)
        Column(Modifier.weight(1f)) {
            Text(
                CareerValueFormat.number(field, value),
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = if (fieldState.isDirty) Cyber.Lime else Cyber.Text
            )
            Text(
                "original ${CareerValueFormat.number(field, fieldState.originalValue())} · " +
                    "range ${field.min}..${fieldState.maxValue}",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                color = Cyber.TextFaint
            )
        }
        NeonButton("+", { state.adjustCareerNumber(field.id, 0, step(field)) }, accent = accent)
    }
    Spacer(Modifier.height(6.dp))
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            Modifier
                .weight(1f)
                .clip(RoundedCornerShape(8.dp))
                .background(Cyber.PanelHigh)
                .border(1.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                .padding(horizontal = 9.dp, vertical = 7.dp)
        ) {
            BasicTextField(
                value = draft,
                onValueChange = { draft = it.filter { ch -> ch.isDigit() } },
                singleLine = true,
                textStyle = TextStyle(color = Cyber.Text, fontSize = 13.sp),
                cursorBrush = SolidColor(accent),
                modifier = Modifier.fillMaxWidth()
            )
        }
        NeonButton("Set", {
            val parsed = CareerValueFormat.parse(draft)
            if (parsed == null) {
                error = "Enter a whole number"
            } else {
                error = state.setCareerNumber(field.id, 0, parsed)
            }
        }, accent = accent)
    }
    if (field.currency || field.kind == CareerFieldKind.U32) {
        Spacer(Modifier.height(6.dp))
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(1_000_000L, 10_000_000L, 50_000_000L, 250_000_000L).forEach { preset ->
                if (preset <= fieldState.maxValue) {
                    Chip(
                        CareerValueFormat.number(field, preset),
                        selected = value == preset,
                        accent = accent
                    ) { state.setCareerNumber(field.id, 0, preset) }
                }
            }
        }
    }
    if (error != null) {
        Text(error ?: "", style = MaterialTheme.typography.bodySmall, color = Cyber.Magenta)
    }
}

private fun step(field: com.typhon.peseditor.save.CareerField): Long =
    when {
        field.currency -> 1_000_000L
        field.kind == CareerFieldKind.U8 -> 1L
        else -> 1L
    }

@Composable
private fun StatRunCareerField(state: EditorState, fieldState: CareerFieldState, accent: Color) {
    val field = fieldState.field
    val count = fieldState.values().size
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        for (index in 0 until count) {
            val value = fieldState.value(index).toInt()
            val max = fieldState.maxValue.toInt().coerceAtLeast(1)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    fieldState.categoryLabel(index),
                    style = MaterialTheme.typography.bodySmall,
                    color = Cyber.TextMuted,
                    modifier = Modifier.width(104.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Box(
                    Modifier
                        .weight(1f)
                        .height(7.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Cyber.PanelHigh)
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth((value.toFloat() / max).coerceIn(0f, 1f))
                            .height(7.dp)
                            .clip(RoundedCornerShape(50))
                            .background(accent)
                    )
                }
                Spacer(Modifier.width(6.dp))
                SmallStep("−") { state.adjustCareerNumber(field.id, index, -1) }
                Text(
                    "$value",
                    style = NumberStyle.copy(fontSize = 11.sp),
                    color = if (fieldState.value(index) != fieldState.originalValue(index)) Cyber.Lime else Cyber.Text,
                    modifier = Modifier.width(22.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
                SmallStep("+") { state.adjustCareerNumber(field.id, index, 1) }
            }
        }
        Text(
            "0..${fieldState.maxValue} · original " +
                fieldState.originalValues().joinToString(","),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
            color = Cyber.TextFaint
        )
    }
}

@Composable
private fun FlagCareerField(state: EditorState, fieldState: CareerFieldState, accent: Color) {
    val field = fieldState.field
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        field.labels.forEachIndexed { bit, label ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(7.dp))
                    .background(if (fieldState.bitSet(bit)) accent.copy(alpha = 0.13f) else Cyber.Panel.copy(alpha = 0.4f))
                    .clickable { state.toggleCareerBit(field.id, bit) }
                    .padding(horizontal = 9.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(13.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (fieldState.bitSet(bit)) accent else Cyber.PanelHigh)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    label,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (fieldState.bitSet(bit)) Cyber.Text else Cyber.TextMuted
                )
            }
        }
    }
}

@Composable
private fun SmallStep(text: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(21.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(Cyber.PanelHigh)
            .border(1.dp, Cyber.Border, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(text, style = MaterialTheme.typography.labelMedium, color = Cyber.Text)
    }
}

@Composable
private fun CareerVerificationPanel(state: EditorState, accent: Color) {
    val check = state.careerVerification
    val nativeCheck = state.nativeVerification
    GlassPanel(
        Modifier.fillMaxWidth(),
        accent = if (nativeCheck?.ok == false || check?.ok == false) Cyber.Magenta else accent
    ) {
        SectionHeader(
            "Export verification",
            when {
                check != null && check.ok -> "Career round trip passed"
                check != null -> "Career round trip failed"
                else -> "Nothing exported yet"
            },
            if (check != null && !check.ok) Cyber.Magenta else accent
        )
        Spacer(Modifier.height(6.dp))
        InfoRow("Career fields", "${state.careerChangedCount} edited")
        check?.let {
            InfoRow("Result", if (it.ok) "REBUILT · RE-READ · VERIFIED" else "FAILED", if (it.ok) Cyber.Lime else Cyber.Magenta)
            InfoRow("Bytes", "${it.changedBytes} rewritten")
            if (it.issues.isNotEmpty()) {
                Text(it.issues.joinToString("\n"), style = MaterialTheme.typography.bodySmall, color = Cyber.Magenta)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "Export writes to a temporary payload, re-imports the archive, re-reads every edited " +
                "field and rejects the export if any byte outside the edited ranges moved. The opaque " +
                "32-byte block at 0x30 is never rewritten.",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
            color = Cyber.TextFaint
        )
    }
}

@Composable
private fun CalibrationPanel(state: EditorState, accent: Color, mode: CareerMode, modifier: Modifier = Modifier) {
    GlassPanel(modifier.fillMaxWidth(), accent = accent) {
        SectionHeader("Calibration", "Controlled comparison - never a guessed offset", accent)
        Spacer(Modifier.height(6.dp))
        Text(
            "1. Import a baseline save of this career.  2. Change one value in the game and save.  " +
                "3. Import that save too, mark the pair below and analyse.",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
            color = Cyber.TextMuted
        )
        Spacer(Modifier.height(8.dp))
        val candidates = state.saves.take(12)
        if (candidates.isEmpty()) {
            Text("No imported saves in the library yet.", style = MaterialTheme.typography.bodySmall, color = Cyber.TextFaint)
        } else {
            Text("BASELINE", style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp), color = Cyber.TextFaint)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                candidates.forEach { entry ->
                    Chip(
                        entry.file.name.take(26),
                        selected = state.calibrationBaseline == entry.file.name,
                        accent = Cyber.Cyan
                    ) { state.markCalibrationBaseline(entry) }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text("CHANGED", style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp), color = Cyber.TextFaint)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                candidates.forEach { entry ->
                    Chip(
                        entry.file.name.take(26),
                        selected = state.calibrationChanged == entry.file.name,
                        accent = Cyber.Purple
                    ) { state.markCalibrationChanged(entry) }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NeonButton("Analyse pair", { state.runCalibration() }, accent = accent, filled = true)
                NeonButton("Clear", { state.careerProposalsReset() }, accent = Cyber.TextMuted)
                NeonButton(
                    if (state.experimentalEnabled) "Experimental: on" else "Enable experimental",
                    { state.experimentalEnabled = !state.experimentalEnabled },
                    accent = Cyber.Magenta
                )
            }
        }

        state.calibrationNote?.let {
            Spacer(Modifier.height(6.dp))
            Text(it, style = MaterialTheme.typography.bodySmall, color = Cyber.TextMuted)
        }

        if (state.calibrationProposals.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Divider()
            Spacer(Modifier.height(6.dp))
            Column(
                Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                state.calibrationProposals.take(40).forEach { proposal ->
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Cyber.Panel.copy(alpha = 0.5f))
                            .padding(8.dp)
                    ) {
                        Text(
                            "0x%X · %s · %s -> %s · %s".format(
                                proposal.offset,
                                proposal.kind.name,
                                proposal.textBefore ?: proposal.before.toString(),
                                proposal.textAfter ?: proposal.after.toString(),
                                proposal.reason
                            ),
                            style = NumberStyle.copy(fontSize = 9.sp),
                            color = Cyber.TextMuted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(5.dp))
                        Row(
                            Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            CareerCalibration.rolesFor(mode).forEach { role ->
                                Chip("Bind as ${role.label}", selected = false, accent = accent) {
                                    state.bindCalibration(proposal, role)
                                }
                            }
                        }
                    }
                }
            }
        }

        val profile = state.careerProfile
        if (profile != null && profile.fields.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text(
                "Bound: " + profile.fields.joinToString(", ") { it.label },
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                color = Cyber.TextFaint
            )
            Spacer(Modifier.height(4.dp))
            NeonButton("Clear calibration", { state.clearCareerProfile() }, accent = Cyber.Magenta)
        }
    }
}
