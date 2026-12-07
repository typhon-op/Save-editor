package com.typhon.peseditor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.typhon.peseditor.save.DiagnosticStatus
import com.typhon.peseditor.save.ImportDiagnostic
import com.typhon.peseditor.save.NativePackage
import com.typhon.peseditor.save.NativeSaveType

@Composable
fun CareerScreen(state: EditorState, accent: Color, onExport: () -> Unit) {
    val session = state.nativeSession
    val backup = state.native
    if (session == null || backup == null) {
        EmptyState(
            "No career backup loaded",
            "Import a backup ZIP from the Android native port, or an extracted saves folder. " +
                "Master League, Become a Legend and system data packages are all recognised."
        )
        return
    }

    val pkg = session.pkg
    val save = pkg.save
    var revision by remember(pkg.dataPath) { mutableStateOf(0) }
    var tab by remember(pkg.dataPath) { mutableStateOf(if (save.players.isNotEmpty()) 1 else 0) }
    var query by remember(pkg.dataPath) { mutableStateOf("") }
    var selectedTeam by remember(pkg.dataPath) { mutableStateOf(-1) }
    var selectedPlayer by remember(pkg.dataPath) { mutableStateOf(-1) }

    Row(Modifier.fillMaxSize().padding(18.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(
            Modifier.weight(1f).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            GlassPanel(Modifier.fillMaxWidth(), accent = accent, glow = true) {
                SectionHeader("Native backup", "Android port save · plain directory, no STFS container", accent) {
                    NeonButton("Report", { state.showDiagnostics() }, accent = Cyber.TextMuted)
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Metric("Game", save.header.gameLabel, accent)
                    Metric("Save type", save.saveType.label.substringBefore(" /"), accent)
                    Metric("Teams", "${save.teams.size}", accent)
                    Metric("Players", "${save.players.size}", accent)
                }
                Spacer(Modifier.height(10.dp))
                InfoRow("Backup file", backup.sourceName)
                InfoRow("Package", if (pkg.folder.isBlank()) pkg.dataPath else pkg.folder.trimEnd('/'))
                InfoRow("Save data", pkg.dataPath)
                InfoRow("Payload size", sizeText(save.bytes.size.toLong()))
                InfoRow("Declared size", "${save.header.declaredSize} bytes")
                InfoRow("Version marker", "${save.header.versionMarker}")
                InfoRow("Integrity block", "0x30 · 32 bytes preserved unchanged")
                InfoRow("Package title", pkg.title)
                if (save.players.isNotEmpty()) {
                    InfoRow("Player table", "0x%X · stride 632".format(save.playerTableOffset))
                }
                Spacer(Modifier.height(10.dp))
                Divider()
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NeonButton("Export + verify", onExport, accent = accent, filled = true, enabled = state.canExport)
                    NeonButton("Backup original", { state.makeBackup() }, accent = Cyber.Lime)
                    NeonButton("Revert all", { state.revertAll(); revision++ }, accent = Cyber.Magenta)
                }
            }

            GlassPanel(Modifier.fillMaxWidth(), accent = accent) {
                SectionHeader("Editable fields", "Only verified offsets are opened for writing", accent)
                Spacer(Modifier.height(8.dp))
                CapabilityRow("Team names (46-byte field at +0x04)", save.teams.isNotEmpty(), accent)
                CapabilityRow("Team short names (+0x4A)", save.teams.isNotEmpty(), accent)
                CapabilityRow("Player names (+0x84, stride 632)", save.players.isNotEmpty(), accent)
                CapabilityRow("Attributes / skills", false, accent)
                CapabilityRow("Budget, salary, contracts", false, accent)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Career saves keep player attributes and finances in tables that are not decoded yet, " +
                        "so those controls stay closed instead of writing guesses. Import an EDIT payload " +
                        "for full attribute editing.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Cyber.TextFaint
                )
            }

            state.nativeVerification?.let { check ->
                GlassPanel(Modifier.fillMaxWidth(), accent = if (check.ok) Cyber.Lime else Cyber.Magenta) {
                    SectionHeader(
                        "Export verification",
                        if (check.ok) "Round trip passed" else "Round trip failed",
                        if (check.ok) Cyber.Lime else Cyber.Magenta
                    )
                    Spacer(Modifier.height(6.dp))
                    InfoRow("Result", if (check.ok) "REBUILT · RE-IMPORTED · VERIFIED" else "FAILED", if (check.ok) Cyber.Lime else Cyber.Magenta)
                    InfoRow("Fields", "${check.changedFields} edited field(s)")
                    InfoRow("Bytes", "${check.changedBytes} byte(s) rewritten")
                    if (check.issues.isNotEmpty()) {
                        Text(check.issues.joinToString("\n"), style = MaterialTheme.typography.bodySmall, color = Cyber.Magenta)
                    }
                }
            }
        }

        Column(Modifier.weight(1.15f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            GlassPanel(Modifier.fillMaxWidth(), accent = accent) {
                SectionHeader("Save packages in this backup", backup.packages.size.toString() + " package(s)", accent)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    backup.packages.forEach { p ->
                        Chip(
                            text = p.saveType.label.substringBefore(" /") + " · " + p.save.header.gameLabel.replace("PES ", ""),
                            selected = p.dataPath == pkg.dataPath,
                            accent = accent
                        ) { state.selectNativePackage(p) }
                    }
                }
            }

            GlassPanel(Modifier.fillMaxWidth().weight(1f), accent = accent) {
                SectionHeader("Career data", "Names are written back at their verified offsets", accent)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip("Teams ${save.teams.size}", tab == 0, accent) { tab = 0 }
                    if (save.players.isNotEmpty()) {
                        Chip("Players ${save.players.size}", tab == 1, accent) { tab = 1 }
                    }
                    Spacer(Modifier.weight(1f))
                    Text(
                        "${state.nativeSession?.changedCount ?: 0} edited",
                        style = MaterialTheme.typography.labelMedium,
                        color = if ((state.nativeSession?.changedCount ?: 0) > 0) Cyber.Lime else Cyber.TextFaint
                    )
                }
                Spacer(Modifier.height(8.dp))

                if (tab == 0) {
                    selectedTeam = TeamList(
                        pkg = pkg,
                        selected = selectedTeam,
                        accent = accent,
                        modifier = Modifier.fillMaxWidth().weight(1f)
                    ) { revision++ }
                } else {
                    NameSearch(query) { query = it }
                    Spacer(Modifier.height(8.dp))
                    selectedPlayer = PlayerList(
                        pkg = pkg,
                        selected = selectedPlayer,
                        query = query,
                        revision = revision,
                        accent = accent,
                        modifier = Modifier.fillMaxWidth().weight(1f)
                    ) { revision++ }
                }
            }
        }
    }
}

@Composable
private fun TeamList(
    pkg: NativePackage,
    selected: Int,
    accent: Color,
    modifier: Modifier = Modifier,
    onChanged: () -> Unit
): Int {
    var chosen by remember(pkg.dataPath) { mutableStateOf(selected) }
    val teams = pkg.save.teams
    Column(modifier) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items(teams) { team ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (chosen == team.index) accent.copy(alpha = 0.12f) else Cyber.Panel.copy(alpha = 0.5f))
                        .border(
                            1.dp,
                            if (chosen == team.index) accent.copy(alpha = 0.5f) else Cyber.Border,
                            RoundedCornerShape(8.dp)
                        )
                        .clickable { chosen = team.index }
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "%02d".format(team.index + 1),
                        style = NumberStyle.copy(fontSize = 10.sp),
                        color = Cyber.TextFaint,
                        modifier = Modifier.width(26.dp)
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            team.name.ifBlank { "(empty)" },
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (team.isDirty) Cyber.Lime else Cyber.Text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "${team.shortName} · id ${team.id}",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                            color = Cyber.TextFaint
                        )
                    }
                    if (team.isDirty) {
                        Text("EDITED", style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp), color = Cyber.Lime)
                    }
                }
            }
        }
        if (chosen >= 0) {
            Spacer(Modifier.height(8.dp))
            val team = teams.getOrNull(chosen)
            if (team != null) {
                NameEditor(
                    label = "Team ${team.index + 1} name",
                    initial = team.name,
                    maxLength = 45,
                    accent = accent,
                    onApply = { value ->
                        team.name = value
                        onChanged()
                    },
                    onRevert = {
                        team.revert()
                        onChanged()
                    }
                )
                Spacer(Modifier.height(6.dp))
                NameEditor(
                    label = "Short name (3-4 chars)",
                    initial = team.shortName,
                    maxLength = 4,
                    accent = accent,
                    onApply = { value ->
                        team.shortName = value
                        onChanged()
                    },
                    onRevert = {
                        team.revert()
                        onChanged()
                    }
                )
            }
        }
    }
    return chosen
}

@Composable
private fun PlayerList(
    pkg: NativePackage,
    selected: Int,
    query: String,
    revision: Int,
    accent: Color,
    modifier: Modifier = Modifier,
    onChanged: () -> Unit
): Int {
    var chosen by remember(pkg.dataPath) { mutableStateOf(selected) }
    val filtered = remember(pkg.dataPath, query, revision) {
        val q = query.trim().lowercase()
        pkg.save.players.filter { q.isEmpty() || it.name.lowercase().contains(q) }
    }
    Column(modifier) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            items(filtered) { player ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (chosen == player.index) accent.copy(alpha = 0.12f) else Cyber.Panel.copy(alpha = 0.4f))
                        .clickable { chosen = player.index }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "%04d".format(player.index + 1),
                        style = NumberStyle.copy(fontSize = 10.sp),
                        color = Cyber.TextFaint,
                        modifier = Modifier.width(38.dp)
                    )
                    Text(
                        player.name,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (player.isDirty) Cyber.Lime else Cyber.Text,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (player.isDirty) {
                        Text("EDITED", style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp), color = Cyber.Lime)
                    }
                }
            }
        }
        val player = pkg.save.players.firstOrNull { it.index == chosen }
        if (player != null) {
            Spacer(Modifier.height(8.dp))
            NameEditor(
                label = "Player name",
                initial = player.name,
                maxLength = 45,
                accent = accent,
                onApply = { value ->
                    player.name = value
                    onChanged()
                },
                onRevert = {
                    player.revert()
                    onChanged()
                }
            )
        }
    }
    return chosen
}

@Composable
private fun NameSearch(query: String, onChange: (String) -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(9.dp))
            .background(Cyber.PanelHigh)
            .border(1.dp, Cyber.Border, RoundedCornerShape(9.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        BasicTextField(
            value = query,
            onValueChange = onChange,
            singleLine = true,
            textStyle = TextStyle(color = Cyber.Text, fontSize = 13.sp),
            cursorBrush = SolidColor(Cyber.Cyan),
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { inner ->
                if (query.isEmpty()) {
                    Text("Search players", style = MaterialTheme.typography.bodyMedium, color = Cyber.TextFaint)
                }
                inner()
            }
        )
    }
}

@Composable
private fun NameEditor(
    label: String,
    initial: String,
    maxLength: Int,
    accent: Color,
    onApply: (String) -> Unit,
    onRevert: () -> Unit
) {
    var text by remember(label, initial) { mutableStateOf(initial) }
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(label.uppercase(), style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp), color = Cyber.TextFaint)
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Cyber.PanelHigh)
                    .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 7.dp)
            ) {
                BasicTextField(
                    value = text,
                    onValueChange = { if (it.length <= maxLength) text = it },
                    singleLine = true,
                    textStyle = TextStyle(color = Cyber.Text, fontSize = 13.sp, fontWeight = FontWeight.Medium),
                    cursorBrush = SolidColor(accent),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        NeonButton("Apply", { onApply(text.trim()) }, accent = accent, filled = true, enabled = text.trim().isNotEmpty())
        NeonButton("Reset", onRevert, accent = Cyber.TextMuted)
    }
}

@Composable
fun DiagnosticsDialog(state: EditorState) {
    if (!state.diagnosticsOpen) return
    val accent = state.accent.color
    AlertDialog(
        onDismissRequest = { state.diagnosticsOpen = false },
        title = { Text(state.reportTitle, color = Cyber.Text) },
        text = {
            Column {
                Text(
                    "${state.diagnostics.size} entry evaluation(s). Only structural evidence is used - " +
                        "no filename decides the format.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Cyber.TextMuted
                )
                Spacer(Modifier.height(8.dp))
                LazyColumn(
                    Modifier.fillMaxWidth().heightIn(max = 340.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(state.diagnostics) { item -> DiagnosticRow(item, accent) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { state.diagnosticsOpen = false }) { Text("CLOSE", color = accent) }
        },
        containerColor = Cyber.Panel
    )
}

@Composable
private fun DiagnosticRow(item: ImportDiagnostic, accent: Color) {
    val (colour, tag) = when (item.status) {
        DiagnosticStatus.ACCEPTED -> Cyber.Lime to "ACCEPTED"
        DiagnosticStatus.REJECTED -> Cyber.Magenta to "REJECTED"
        DiagnosticStatus.SKIPPED -> Cyber.TextFaint to "SKIPPED"
        DiagnosticStatus.DETAIL -> accent to "INFO"
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Cyber.PanelHigh.copy(alpha = 0.6f))
            .padding(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(6.dp).clip(RoundedCornerShape(50)).background(colour))
            Spacer(Modifier.width(6.dp))
            Text(tag, style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp), color = colour)
            Spacer(Modifier.width(6.dp))
            Text(
                sizeText(item.size),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                color = Cyber.TextFaint
            )
        }
        Text(
            item.path,
            style = MaterialTheme.typography.labelMedium,
            color = Cyber.Text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(item.detail, style = MaterialTheme.typography.bodySmall, color = Cyber.TextMuted)
    }
}

private fun sizeText(bytes: Long): String = when {
    bytes >= 1024L * 1024 -> "%.2f MB".format(bytes / (1024.0 * 1024.0))
    bytes >= 1024 -> "%.1f KB".format(bytes / 1024.0)
    else -> "$bytes B"
}
