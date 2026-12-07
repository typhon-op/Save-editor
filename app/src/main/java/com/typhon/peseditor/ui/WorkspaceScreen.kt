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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.typhon.peseditor.pes.GameProfile
import com.typhon.peseditor.save.CareerMode
import com.typhon.peseditor.save.FieldKind
import com.typhon.peseditor.save.FieldRow
import com.typhon.peseditor.save.FieldStatus
import com.typhon.peseditor.save.NativeSaveType
import com.typhon.peseditor.save.WorkspaceSession

/**
 * The permanent editing workspace.
 *
 * Every editing table exists and is rendered at launch, before any save is imported: rows
 * hold the [FieldStatus.UNKNOWN] marker and their controls are inert. Importing a save
 * fills the same rows with decoded values. Nothing is hidden behind navigation and no
 * control is enabled for a field whose binary location has not been established.
 */
@Composable
fun WorkspaceScreen(state: EditorState, accent: Color, onExport: () -> Unit) {
    val session = state.workspace
    var message by remember { mutableStateOf<String?>(null) }
    var playerQuery by remember { mutableStateOf("") }
    var teamQuery by remember { mutableStateOf("") }

    val game = session?.game
    val mode = session?.mode

    Row(
        Modifier.fillMaxSize().padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(
            Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StatusPanel(state, session, accent)
            MasterLeagueSection(state, session, game, mode, accent) { message = it }
            FinanceSection(session, game, mode, accent)
            FollowersSection(session, game, mode, accent)
            LegendSection(state, session, game, mode, accent) { message = it }
            TrainingSection(session, mode, accent)
        }

        Column(
            Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            PlayerDatabaseSection(state, session, playerQuery, accent, onQuery = { playerQuery = it }) {
                message = it
            }
            TeamDatabaseSection(state, session, teamQuery, accent, onQuery = { teamQuery = it }) { message = it }
            PlayerInfoSection(state, session, accent) { message = it }
            AttributeSection(session, accent)
            CompareSection(state, session, accent)
            BackupSection(state, session, accent, onExport)
            ExportSection(state, accent, onExport)
        }
    }

    if (message != null) {
        Box(
            Modifier
                .fillMaxWidth()
                .padding(6.dp)
        ) {
            Text(
                message ?: "",
                style = MaterialTheme.typography.bodySmall,
                color = Cyber.Magenta,
                modifier = Modifier.clickable { message = null }
            )
        }
    }
}

// --------------------------------------------------------------------- status

@Composable
private fun StatusChip(status: FieldStatus, accent: Color) {
    val colour = when (status) {
        FieldStatus.VERIFIED, FieldStatus.EDITABLE -> Cyber.Lime
        FieldStatus.NOT_FOUND, FieldStatus.UNSUPPORTED -> Cyber.Magenta
        FieldStatus.NOT_VERIFIED -> Color(0xFFFFB300)
        FieldStatus.LOADING -> accent
        FieldStatus.UNKNOWN -> Cyber.TextFaint
    }
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(colour.copy(alpha = 0.14f))
            .border(1.dp, colour.copy(alpha = 0.5f), RoundedCornerShape(50))
            .padding(horizontal = 7.dp, vertical = 2.dp)
    ) {
        Text(
            status.label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 7.sp, fontWeight = FontWeight.Bold),
            color = colour,
            maxLines = 1
        )
    }
}

@Composable
private fun StatusPanel(state: EditorState, session: WorkspaceSession?, accent: Color) {
    GlassPanel(Modifier.fillMaxWidth(), accent = accent, glow = true) {
        SectionHeader(
            "Editing tables",
            session?.let { "${it.game?.displayName ?: "unknown game"} · ${it.saveTypeLabel()}" }
                ?: "No save loaded — every table below is already live",
            accent
        )
        Spacer(Modifier.height(8.dp))
        if (session == null) {
            Text(
                "Import a PES 2017 / PES 2018 Android native-port backup (the ZIP the port writes " +
                    "from Settings → Game files → Back up saves) or a single data.bin. The rows below " +
                    "flip from UNKNOWN — LOAD SAVE to VERIFIED as soon as a real package is decoded.",
                style = MaterialTheme.typography.bodySmall,
                color = Cyber.TextMuted
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FieldRowChip("Master League editor", FieldStatus.UNKNOWN)
                FieldRowChip("Become a Legend", FieldStatus.UNKNOWN)
                FieldRowChip("Players", FieldStatus.UNKNOWN)
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Metric("Game", session.game?.displayName ?: "—", accent)
                Metric("Package", session.saveTypeLabel(), accent)
                Metric("Teams", "${session.teams.size}", accent)
                Metric("Players", "${session.namedPlayers.size}/${session.players.size}", accent)
                Metric("Edited", "${session.changedCount}", accent)
            }
            Spacer(Modifier.height(8.dp))
            InfoRow("Save data", session.pkg.dataPath)
            InfoRow("Payload", "${session.pkg.bytes.size} bytes")
            InfoRow("Team table", "0x50 · stride 0x520 · ${session.teams.size} records")
            session.save.playerTableOffset.takeIf { it >= 0 }?.let {
                InfoRow(
                    "Player table",
                    "0x%X · stride 632 · %d records".format(it, session.players.size)
                )
            }
            session.pkg.title.takeIf { it.isNotBlank() }?.let { InfoRow("Package title", it) }
            session.meta?.let { meta ->
                meta.club?.takeIf { it.isNotBlank() }?.let { InfoRow("Career club", it) }
                meta.league?.takeIf { it.isNotBlank() }?.let { InfoRow("League", it) }
                meta.seasonDate?.takeIf { it.isNotBlank() }?.let { InfoRow("Season date", it) }
                meta.playerName?.takeIf { it.isNotBlank() }?.let { InfoRow("Career player", it) }
            }
        }
    }
}

@Composable
private fun FieldRowChip(label: String, status: FieldStatus) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp), color = Cyber.TextMuted)
        Spacer(Modifier.height(2.dp))
        StatusChip(status, Cyber.Cyan)
    }
}

// ------------------------------------------------------------------ ML / BAL

@Composable
private fun MasterLeagueSection(
    state: EditorState,
    session: WorkspaceSession?,
    game: GameProfile?,
    mode: CareerMode?,
    accent: Color,
    onMessage: (String?) -> Unit
) {
    val isMl = mode == CareerMode.MASTER_LEAGUE
    GlassPanel(Modifier.fillMaxWidth(), accent = accent) {
        SectionHeader(
            "Master League editor",
            "Manager name, main financial value and Followers",
            accent
        )
        Spacer(Modifier.height(6.dp))

        val managerStatus = when {
            session == null -> FieldStatus.UNKNOWN
            !isMl -> FieldStatus.NOT_FOUND
            session.managerRecords.isEmpty() -> FieldStatus.NOT_FOUND
            else -> FieldStatus.VERIFIED
        }
        FieldRowView(
            row = FieldRow(
                id = "ml.manager",
                section = com.typhon.peseditor.save.SectionId.MASTER_LEAGUE,
                label = "Manager name",
                status = managerStatus,
                value = session?.managerName?.takeIf { it.isNotBlank() } ?: "—",
                offset = session?.managerRecords?.firstOrNull()?.let {
                    it.offset + com.typhon.peseditor.save.NativeFormat.PLAYER_NAME
                } ?: -1,
                width = 46,
                editable = managerStatus == FieldStatus.VERIFIED,
                kind = FieldKind.TEXT,
                note = when {
                    session == null -> ""
                    !isMl -> "This package is ${session.saveTypeLabel()}, not a Master League career."
                    managerStatus == FieldStatus.NOT_FOUND -> "No Master League manager record in this package."
                    else -> "ML-only record pair at the end of the player table; the same slots are " +
                        "unnamed in the Become a Legend saves of both games."
                }
            ),
            accent = accent
        ) { text ->
            onMessage(state.wsSetManagerName(text))
        }
        if (session != null && isMl) {
            session.managerRecords.firstOrNull()?.let { record ->
                Text(
                    "Record #${record.index + 1} · 0x%X · field at 0x%X".format(
                        record.offset, record.offset + 0x14
                    ),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                    color = Cyber.TextFaint
                )
            }
        }

        Spacer(Modifier.height(6.dp))
        Divider()
        Spacer(Modifier.height(6.dp))
        Text(
            "FINANCIAL SPECIFICATION",
            style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.2.sp, fontWeight = FontWeight.Bold),
            color = accent
        )
        Spacer(Modifier.height(4.dp))
        Text(
            when {
                session == null ->
                    "PES 2017 has one main club balance. PES 2018 has a separate Transfer Budget and " +
                        "Salary Budget. Both sets are listed until a save identifies the game."
                game == GameProfile.PES2017 ->
                    "PES 2017 · one main club financial balance/budget. No Transfer/Salary split is shown " +
                        "for this game."
                else ->
                    "PES 2018 · Transfer Budget and Salary Budget are independent values and are never merged."
            },
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
            color = Cyber.TextFaint
        )
    }
    // The finance rows themselves live in FinanceSection so they exist even before a load.
}

@Composable
private fun FinanceSection(
    session: WorkspaceSession?,
    game: GameProfile?,
    mode: CareerMode?,
    accent: Color
) {
    val isMl = mode == CareerMode.MASTER_LEAGUE
    val rows = ArrayList<FieldRow>()
    val status = when {
        session == null -> FieldStatus.UNKNOWN
        !isMl -> FieldStatus.NOT_FOUND
        else -> FieldStatus.NOT_VERIFIED
    }
    if (game == GameProfile.PES2018) {
        rows.add(financeRow("ml.transfer", "Transfer Budget", status))
        rows.add(financeRow("ml.salary", "Salary Budget", status))
        rows.add(financeRow("ml.balance", "Club account balance", status))
    } else if (game == GameProfile.PES2017) {
        rows.add(financeRow("ml.balance2017", "Main club financial balance / budget", status))
    } else {
        rows.add(financeRow("ml.balance2017", "Main club financial balance / budget (PES 2017)", status))
        rows.add(financeRow("ml.transfer", "Transfer Budget (PES 2018)", status))
        rows.add(financeRow("ml.salary", "Salary Budget (PES 2018)", status))
        rows.add(financeRow("ml.balance", "Club account balance (PES 2018)", status))
    }

    GlassPanel(Modifier.fillMaxWidth(), accent = accent) {
        SectionHeader("Financial editor", "${rows.size} row(s) · per-game specification", accent)
        Spacer(Modifier.height(6.dp))
        rows.forEach { row -> FieldRowView(row, accent) { } }
        Spacer(Modifier.height(4.dp))
        Text(
            "These rows have no verified byte range in the supplied backups, so they stay read-only " +
                "and show NOT VERIFIED instead of a guessed number. The save does not store money as a " +
                "plain 32-bit counter that can be identified from a single sample: to bind it, take a " +
                "save, change only the balance in-game, save again and compare the pair here.",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
            color = Cyber.TextFaint
        )
    }
}

private fun financeRow(id: String, label: String, status: FieldStatus) = FieldRow(
    id = id,
    section = com.typhon.peseditor.save.SectionId.FINANCE,
    label = label,
    status = status,
    value = "—",
    kind = FieldKind.NUMBER,
    note = if (status == FieldStatus.NOT_FOUND) "Not a Master League package." else ""
)

@Composable
private fun FollowersSection(
    session: WorkspaceSession?,
    game: GameProfile?,
    mode: CareerMode?,
    accent: Color
) {
    val status = when {
        session == null -> FieldStatus.UNKNOWN
        mode != CareerMode.MASTER_LEAGUE -> FieldStatus.NOT_FOUND
        else -> FieldStatus.NOT_VERIFIED
    }
    GlassPanel(Modifier.fillMaxWidth(), accent = accent) {
        SectionHeader(
            "Followers",
            "Manager followers — not club popularity, supporters or attendance",
            accent
        )
        Spacer(Modifier.height(6.dp))
        FieldRowView(
            FieldRow(
                id = "ml.followers",
                section = com.typhon.peseditor.save.SectionId.FOLLOWERS,
                label = "Followers",
                status = status,
                value = "—",
                kind = FieldKind.NUMBER,
                note = "Never bound: no per-team follower table and no naming text exists in the " +
                    "supplied saves, so no offset is guessed and nothing can be written."
            ),
            accent
        ) { }
        Spacer(Modifier.height(4.dp))
        Text(
            "To bind it: export a baseline Master League save, change only the follower count in the " +
                "game, save to a second slot, import both here and diff them. The identical number of " +
                "followers means the value is derived, not stored, and would then be marked UNSUPPORTED.",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
            color = Cyber.TextFaint
        )
    }
}

@Composable
private fun LegendSection(
    state: EditorState,
    session: WorkspaceSession?,
    game: GameProfile?,
    mode: CareerMode?,
    accent: Color,
    onMessage: (String?) -> Unit
) {
    val isBal = mode == CareerMode.BECOME_A_LEGEND
    val bal = if (session != null && isBal) session.balPlayer() else null
    val playerStatus = when {
        session == null -> FieldStatus.UNKNOWN
        !isBal -> FieldStatus.NOT_FOUND
        bal != null -> FieldStatus.VERIFIED
        else -> FieldStatus.NOT_FOUND
    }
    GlassPanel(Modifier.fillMaxWidth(), accent = accent) {
        SectionHeader("Become a Legend editor", "Created player and career fields", accent)
        Spacer(Modifier.height(6.dp))
        FieldRowView(
            FieldRow(
                id = "bal.player",
                section = com.typhon.peseditor.save.SectionId.BECOME_A_LEGEND,
                label = "Created player name",
                status = playerStatus,
                value = when {
                    session == null -> "—"
                    isBal -> (bal?.name ?: session.meta?.playerName.orEmpty()).ifBlank { "—" }
                    else -> "—"
                },
                offset = bal?.let { it.offset + 0x14 } ?: -1,
                width = 46,
                editable = playerStatus == FieldStatus.VERIFIED,
                kind = FieldKind.TEXT,
                note = when {
                    session == null -> ""
                    !isBal -> "This package is ${session.saveTypeLabel()}, not a Become a Legend career."
                    bal == null -> "The package names the career player (" +
                        (session.meta?.playerName ?: "unnamed") + "); that player is a real roster " +
                        "player, so no record exists in this save's name table. The name text is " +
                        "stored in the career block at " + session.balNameOffsets()
                            .take(3).joinToString(", ") { "0x%X".format(it) }
                            .ifBlank { "an offset that could not be located" } + "."
                    else -> "Player record #${bal.index + 1} at 0x%X".format(bal.offset)
                }
            ),
            accent = accent
        ) { text ->
            val target = bal ?: return@FieldRowView
            onMessage(state.wsSetPlayerName(target.index, text))
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "Attribute, training, trust and focus fields are listed below with their real status. " +
                "They are not editable until a byte range is established.",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
            color = Cyber.TextFaint
        )
    }
}

@Composable
private fun TrainingSection(session: WorkspaceSession?, mode: CareerMode?, accent: Color) {
    val status = when {
        session == null -> FieldStatus.UNKNOWN
        mode != CareerMode.BECOME_A_LEGEND -> FieldStatus.NOT_FOUND
        else -> FieldStatus.NOT_VERIFIED
    }
    val labels = listOf(
        "Skill Training", "Position Training", "Focus points", "Manager trust",
        "Skills", "Playing styles", "Height", "Weight", "Stronger foot",
        "Weak foot usage", "Weak foot accuracy", "Form", "Injury resistance"
    )
    GlassPanel(Modifier.fillMaxWidth(), accent = accent) {
        SectionHeader("BAL training editor", "${labels.size} row(s)", accent)
        Spacer(Modifier.height(6.dp))
        labels.forEach { label ->
            FieldRowView(
                FieldRow(
                    id = "bal." + label.lowercase().replace(' ', '.'),
                    section = com.typhon.peseditor.save.SectionId.BAL_TRAINING,
                    label = label,
                    status = status,
                    value = "—",
                    kind = FieldKind.NUMBER
                ),
                accent
            ) { }
        }
    }
}

// -------------------------------------------------------------- player / team

@Composable
private fun PlayerDatabaseSection(
    state: EditorState,
    session: WorkspaceSession?,
    query: String,
    accent: Color,
    onQuery: (String) -> Unit,
    onMessage: (String?) -> Unit
) {
    GlassPanel(Modifier.fillMaxWidth(), accent = accent) {
        SectionHeader(
            "Player database",
            when {
                session == null -> "No save loaded"
                else -> "${session.namedPlayers.size} named of ${session.players.size} records"
            },
            accent
        )
        Spacer(Modifier.height(6.dp))
        if (session == null) {
            StatusChip(FieldStatus.UNKNOWN, accent)
            Spacer(Modifier.height(4.dp))
            Text(
                "0 records shown because no save is loaded. Import a package and this table fills with " +
                    "the real player records read from its 632-byte player table.",
                style = MaterialTheme.typography.bodySmall,
                color = Cyber.TextMuted
            )
            return@GlassPanel
        }
        if (session.players.isEmpty()) {
            StatusChip(FieldStatus.NOT_FOUND, accent)
            Spacer(Modifier.height(4.dp))
            Text(
                "This package contains no player record table (system data holds settings only).",
                style = MaterialTheme.typography.bodySmall,
                color = Cyber.TextMuted
            )
            return@GlassPanel
        }
        StatusChip(FieldStatus.VERIFIED, accent)
        Spacer(Modifier.height(6.dp))
        SearchBox(query, "Search player name", onQuery)
        Spacer(Modifier.height(6.dp))
        val results = remember(session, query, state.wsRevision) { session.searchPlayers(query) }
        LazyColumn(
            Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 260.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            items(results) { player ->
                val selected = state.selectedPlayerIndex == player.index
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (selected) accent.copy(alpha = 0.13f) else Cyber.Panel.copy(alpha = 0.4f))
                        .clickable { state.selectedPlayerIndex = player.index }
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "%04d".format(player.index + 1),
                        style = NumberStyle.copy(fontSize = 9.sp),
                        color = Cyber.TextFaint,
                        modifier = Modifier.width(40.dp)
                    )
                    Text(
                        player.name,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (player.isDirty) Cyber.Lime else Cyber.Text,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "0x%X".format(player.offset),
                        style = NumberStyle.copy(fontSize = 8.sp),
                        color = Cyber.TextFaint
                    )
                }
            }
        }
    }
}

@Composable
private fun TeamDatabaseSection(
    state: EditorState,
    session: WorkspaceSession?,
    query: String,
    accent: Color,
    onQuery: (String) -> Unit,
    onMessage: (String?) -> Unit
) {
    GlassPanel(Modifier.fillMaxWidth(), accent = accent) {
        SectionHeader(
            "Team database",
            session?.let { "${it.teams.size} teams · stride 0x520" } ?: "No save loaded",
            accent
        )
        Spacer(Modifier.height(6.dp))
        if (session == null) {
            StatusChip(FieldStatus.UNKNOWN, accent)
            Spacer(Modifier.height(4.dp))
            Text(
                "0 teams shown because no save is loaded. The team table starts at 0x50 with 1312-byte " +
                    "records: a 4-byte key, the 46-byte name at +0x04 and the short name at +0x4A.",
                style = MaterialTheme.typography.bodySmall,
                color = Cyber.TextMuted
            )
            return@GlassPanel
        }
        StatusChip(if (session.teams.isEmpty()) FieldStatus.NOT_FOUND else FieldStatus.VERIFIED, accent)
        Spacer(Modifier.height(6.dp))
        SearchBox(query, "Search team name", onQuery)
        Spacer(Modifier.height(6.dp))
        val results = remember(session, query) { session.searchTeams(query) }
        var selection by remember(session) { mutableStateOf(-1) }
        LazyColumn(
            Modifier.fillMaxWidth().heightIn(min = 110.dp, max = 200.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            items(results) { team ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (selection == team.index) accent.copy(alpha = 0.13f) else Cyber.Panel.copy(alpha = 0.4f))
                        .clickable { selection = team.index }
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "%03d".format(team.index + 1),
                        style = NumberStyle.copy(fontSize = 9.sp),
                        color = Cyber.TextFaint,
                        modifier = Modifier.width(34.dp)
                    )
                    Text(
                        team.name,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (team.isDirty) Cyber.Lime else Cyber.Text,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        team.shortName,
                        style = NumberStyle.copy(fontSize = 8.sp),
                        color = Cyber.TextFaint
                    )
                }
            }
        }
        val team = session.teams.firstOrNull { it.index == selection }
        if (team != null) {
            Spacer(Modifier.height(6.dp))
            FieldRowView(
                FieldRow(
                    id = "team.${team.index}.name",
                    section = com.typhon.peseditor.save.SectionId.TEAM_DB,
                    label = "Team ${team.index + 1} name",
                    status = FieldStatus.EDITABLE,
                    value = team.name,
                    offset = team.offset + 0x04,
                    width = 46,
                    editable = true,
                    kind = FieldKind.TEXT
                ),
                accent
            ) { text -> onMessage(state.wsSetTeamName(team.index, text)) }
            FieldRowView(
                FieldRow(
                    id = "team.${team.index}.short",
                    section = com.typhon.peseditor.save.SectionId.TEAM_DB,
                    label = "Short name (max 4)",
                    status = FieldStatus.EDITABLE,
                    value = team.shortName,
                    offset = team.offset + 0x4A,
                    width = 6,
                    editable = true,
                    kind = FieldKind.TEXT,
                    maxLength = 4
                ),
                accent
            ) { text -> onMessage(state.wsSetTeamShort(team.index, text)) }
        }
    }
}

@Composable
private fun PlayerInfoSection(
    state: EditorState,
    session: WorkspaceSession?,
    accent: Color,
    onMessage: (String?) -> Unit
) {
    GlassPanel(Modifier.fillMaxWidth(), accent = accent) {
        SectionHeader("Player information", "Select a player above", accent)
        Spacer(Modifier.height(6.dp))
        val player = session?.players?.firstOrNull { it.index == state.selectedPlayerIndex }
        if (session == null) {
            StatusChip(FieldStatus.UNKNOWN, accent)
            Spacer(Modifier.height(4.dp))
            Text(
                "Record index, record offset, record-relative field offset and the editable name appear " +
                    "here once a save is loaded and a player is selected.",
                style = MaterialTheme.typography.bodySmall,
                color = Cyber.TextMuted
            )
            return@GlassPanel
        }
        if (player == null) {
            StatusChip(FieldStatus.UNKNOWN, accent)
            Spacer(Modifier.height(4.dp))
            Text(
                "No player selected. Pick a row in the player database.",
                style = MaterialTheme.typography.bodySmall,
                color = Cyber.TextMuted
            )
            return@GlassPanel
        }
        StatusChip(FieldStatus.VERIFIED, accent)
        Spacer(Modifier.height(6.dp))
        InfoRow("Record", "#${player.index + 1} of ${session.players.size}")
        InfoRow("Record offset", "0x%X".format(player.offset))
        InfoRow("Name field", "record+0x14 · 46 bytes · 0x%X".format(player.offset + 0x14))
        InfoRow("Record key", "0x%X".format(player.id))
        InfoRow("Original name", player.originalName.ifBlank { "(empty)" })
        Spacer(Modifier.height(6.dp))
        FieldRowView(
            FieldRow(
                id = "player.${player.index}.name",
                section = com.typhon.peseditor.save.SectionId.PLAYER_INFO,
                label = "Player name",
                status = FieldStatus.EDITABLE,
                value = player.name,
                offset = player.offset + 0x14,
                width = 46,
                editable = true,
                kind = FieldKind.TEXT
            ),
            accent
        ) { text -> onMessage(state.wsSetPlayerName(player.index, text)) }
    }
}

@Composable
private fun AttributeSection(session: WorkspaceSession?, accent: Color) {
    val status = when {
        session == null -> FieldStatus.UNKNOWN
        session.players.isEmpty() -> FieldStatus.NOT_FOUND
        else -> FieldStatus.NOT_VERIFIED
    }
    val labels = listOf("Shooting", "Passing", "Dribbling", "Defence", "Speed", "Physical", "Stamina")
    GlassPanel(Modifier.fillMaxWidth(), accent = accent) {
        SectionHeader("Player attribute editor", "Only independently verified fields are editable", accent)
        Spacer(Modifier.height(6.dp))
        labels.forEach { label ->
            FieldRowView(
                FieldRow(
                    id = "attr." + label.lowercase(),
                    section = com.typhon.peseditor.save.SectionId.ATTRIBUTES,
                    label = label,
                    status = status,
                    value = "—",
                    kind = FieldKind.NUMBER
                ),
                accent
            ) { }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "The 632-byte record holds a 46-byte name field, a 4-byte record header and three " +
                "repeating 30-byte growth blocks; no attribute column inside it could be tied to a " +
                "named game value from these saves, so these rows stay NOT VERIFIED. Editing a name is " +
                "the only player field proven to survive export and re-import.",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
            color = Cyber.TextFaint
        )
    }
}

// ------------------------------------------------------------------- compare

@Composable
private fun CompareSection(state: EditorState, session: WorkspaceSession?, accent: Color) {
    GlassPanel(Modifier.fillMaxWidth(), accent = accent) {
        SectionHeader("Original vs Modified", "Byte-level diff of the working copy", accent)
        Spacer(Modifier.height(6.dp))
        if (session == null) {
            StatusChip(FieldStatus.UNKNOWN, accent)
            Spacer(Modifier.height(4.dp))
            Text(
                "Nothing to compare yet. After an edit this panel lists every changed byte range with " +
                    "its offset, its original text and its modified text.",
                style = MaterialTheme.typography.bodySmall,
                color = Cyber.TextMuted
            )
            return@GlassPanel
        }
        val hunks = remember(session, state.wsRevision) { session.diff() }
        if (hunks.isEmpty()) {
            StatusChip(FieldStatus.VERIFIED, accent)
            Spacer(Modifier.height(4.dp))
            Text(
                "No differences: the working copy is byte-identical to the imported payload.",
                style = MaterialTheme.typography.bodySmall,
                color = Cyber.TextMuted
            )
            return@GlassPanel
        }
        InfoRow("Changed field(s)", "${session.changedCount}")
        InfoRow("Changed byte(s)", "${hunks.sumOf { it.length }}")
        Spacer(Modifier.height(4.dp))
        hunks.take(24).forEach { hunk ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Cyber.PanelHigh.copy(alpha = 0.5f))
                    .padding(6.dp)
            ) {
                Text(
                    hunk.label + " · 0x%X · %d B".format(hunk.offset, hunk.length),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                    color = accent
                )
                Text(
                    "original: ${hunk.original}",
                    style = NumberStyle.copy(fontSize = 9.sp),
                    color = Cyber.TextMuted
                )
                Text(
                    "modified: ${hunk.modified}",
                    style = NumberStyle.copy(fontSize = 9.sp),
                    color = Cyber.Lime
                )
            }
        }
    }
}

@Composable
private fun BackupSection(
    state: EditorState,
    session: WorkspaceSession?,
    accent: Color,
    onExport: () -> Unit
) {
    GlassPanel(Modifier.fillMaxWidth(), accent = accent) {
        SectionHeader("Backup and undo", "The imported original is never modified", accent)
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            NeonButton("Backup original", { state.makeBackup() }, accent = Cyber.Lime, enabled = session != null)
            NeonButton(
                "Undo",
                { state.wsUndo() },
                accent = Cyber.Magenta,
                enabled = session?.canUndo == true
            )
            NeonButton("Revert all", { state.wsRevertAll() }, accent = Cyber.Magenta, enabled = session != null)
        }
        Spacer(Modifier.height(6.dp))
        InfoRow("Edits in undo stack", "${session?.undoStack?.size ?: 0}")
        state.backups.take(3).forEach { backup ->
            InfoRow("Backup", "${backup.file.name} · ${backup.file.length()} B")
        }
        if (state.backups.isEmpty()) {
            Text(
                "No backup yet. A backup of the untouched import is written automatically before the " +
                    "first edit, and on demand from the button above.",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                color = Cyber.TextFaint
            )
        }
    }
}

@Composable
private fun ExportSection(state: EditorState, accent: Color, onExport: () -> Unit) {
    GlassPanel(Modifier.fillMaxWidth(), accent = accent) {
        SectionHeader("Export and re-import validation", "Rebuild → re-import → re-read → compare", accent)
        Spacer(Modifier.height(6.dp))
        NeonButton(
            "Export + verify",
            onExport,
            accent = accent,
            filled = true,
            enabled = state.canExport
        )
        Spacer(Modifier.height(6.dp))
        val check = state.nativeVerification
        if (check == null) {
            StatusChip(FieldStatus.UNKNOWN, accent)
            Spacer(Modifier.height(4.dp))
            Text(
                "An export is written only after the rebuilt package has been re-imported and every " +
                    "edited field re-read from it.",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                color = Cyber.TextFaint
            )
        } else {
            StatusChip(if (check.ok) FieldStatus.VERIFIED else FieldStatus.UNSUPPORTED, accent)
            Spacer(Modifier.height(4.dp))
            InfoRow("Fields rewritten", "${check.changedFields}")
            InfoRow("Bytes rewritten", "${check.changedBytes}")
            Text(check.detail, style = MaterialTheme.typography.bodySmall, color = Cyber.TextMuted)
            check.issues.forEach {
                Text(it, style = MaterialTheme.typography.bodySmall, color = Cyber.Magenta)
            }
        }
    }
}

// ------------------------------------------------------------------- helpers

@Composable
private fun SearchBox(value: String, hint: String, onChange: (String) -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Cyber.PanelHigh)
            .border(1.dp, Cyber.Border, RoundedCornerShape(8.dp))
            .padding(horizontal = 9.dp, vertical = 6.dp)
    ) {
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            textStyle = TextStyle(color = Cyber.Text, fontSize = 12.sp),
            cursorBrush = SolidColor(Cyber.Cyan),
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { inner ->
                if (value.isEmpty()) {
                    Text(hint, style = MaterialTheme.typography.bodySmall, color = Cyber.TextFaint)
                }
                inner()
            }
        )
    }
}

/**
 * One editing row. The status chip is always visible; the control is enabled only when the
 * row carries a verified byte range.
 */
@Composable
private fun FieldRowView(row: FieldRow, accent: Color, onApply: (String) -> Unit) {
    var draft by remember(row.id, row.value, row.status) { mutableStateOf(row.value) }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                row.label,
                style = MaterialTheme.typography.bodySmall,
                color = if (row.status.decodes) Cyber.Text else Cyber.TextMuted,
                modifier = Modifier.weight(1f)
            )
            if (row.offset >= 0) {
                Text(
                    "0x%X".format(row.offset),
                    style = NumberStyle.copy(fontSize = 8.sp),
                    color = Cyber.TextFaint
                )
                Spacer(Modifier.width(5.dp))
            }
            Text(
                row.value,
                style = NumberStyle.copy(fontSize = 10.sp),
                color = if (row.status.decodes) Cyber.Lime else Cyber.TextFaint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.width(6.dp))
            StatusChip(row.status, accent)
        }
        if (row.editable) {
            Row(
                Modifier.fillMaxWidth().padding(top = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(7.dp))
                        .background(Cyber.PanelHigh)
                        .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(7.dp))
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                    BasicTextField(
                        value = draft,
                        onValueChange = { if (it.length <= row.maxLength) draft = it },
                        singleLine = true,
                        textStyle = TextStyle(color = Cyber.Text, fontSize = 12.sp),
                        cursorBrush = SolidColor(accent),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                NeonButton(
                    "Apply",
                    { onApply(draft.trim()) },
                    accent = accent,
                    filled = true,
                    enabled = draft.trim().isNotEmpty()
                )
            }
        }
        if (row.note.isNotBlank()) {
            Text(
                row.note,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                color = Cyber.TextFaint
            )
        }
    }
}

private fun WorkspaceSession.saveTypeLabel(): String = when (pkg.saveType) {
    NativeSaveType.MASTER_LEAGUE -> "Master League"
    NativeSaveType.BECOME_A_LEGEND -> "Become a Legend"
    NativeSaveType.SYSTEM -> "System data"
    NativeSaveType.OTHER -> "Unknown package"
}
