package com.typhon.peseditor.ui

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.typhon.peseditor.pes.F
import com.typhon.peseditor.pes.GameProfile
import com.typhon.peseditor.pes.PlayerRecord
import com.typhon.peseditor.pes.TeamRecord
import com.typhon.peseditor.save.BackupEntry
import com.typhon.peseditor.save.EditSession
import com.typhon.peseditor.save.ExportVerification
import com.typhon.peseditor.save.ImportDiagnostic
import com.typhon.peseditor.save.ImportFailure
import com.typhon.peseditor.save.ImportOutcome
import com.typhon.peseditor.save.NativeBackup
import com.typhon.peseditor.save.NativeEditSession
import com.typhon.peseditor.save.NativePackage
import com.typhon.peseditor.save.NativeVerification
import com.typhon.peseditor.save.PesDatabase
import com.typhon.peseditor.save.SaveComparator
import com.typhon.peseditor.save.SaveEntry
import com.typhon.peseditor.save.SaveException
import com.typhon.peseditor.save.SaveImporter
import com.typhon.peseditor.save.SaveStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class Screen(val label: String, val glyph: String) {
    HOME("Home", "H"),
    CAREER("Career data", "CR"),
    MASTER_LEAGUE("Master League", "ML"),
    LEGEND("Become a Legend", "BAL"),
    PLAYER_DB("Player Database", "DB"),
    SAVE_MANAGER("Save Manager", "SV"),
    COMPARE("Comparison", "CMP"),
    SETTINGS("Settings", "SET"),
    ABOUT("About", "i")
}

enum class SortOrder(val label: String) {
    OVERALL("OVR"), NAME("Name"), POSITION("Pos"), AGE("Age"), SPEED("Speed"), POTENTIAL("ATK")
}

class EditorState(
    val store: SaveStore,
    private val scope: CoroutineScope
) {
    var screen by mutableStateOf(Screen.HOME)
    var accent by mutableStateOf(Accent.CYAN)
    var session by mutableStateOf<EditSession?>(null)
    var native by mutableStateOf<NativeBackup?>(null)
    var nativePackage by mutableStateOf<NativePackage?>(null)
    var nativeSession by mutableStateOf<NativeEditSession?>(null)
    var nativeVerification by mutableStateOf<NativeVerification?>(null)
    var nativeSourceName by mutableStateOf<String?>(null)
    var nativeOriginal by mutableStateOf<ByteArray?>(null)
    var diagnostics by mutableStateOf<List<ImportDiagnostic>>(emptyList())
    var diagnosticsOpen by mutableStateOf(false)
    var reportTitle by mutableStateOf("Import report")
    var busy by mutableStateOf<String?>(null)
    var banner by mutableStateOf<String?>(null)
    var lastError by mutableStateOf<String?>(null)
    var saves by mutableStateOf(store.listSaves())
    var backups by mutableStateOf(store.listBackups())
    var history by mutableStateOf(store.history())
    var selectedPlayer by mutableStateOf<PlayerRecord?>(null)
    var comparison by mutableStateOf<SaveComparator.Report?>(null)
    var verification by mutableStateOf<ExportVerification?>(null)
    var lastExported by mutableStateOf<String?>(null)
    var search by mutableStateOf("")
    var sort by mutableStateOf(SortOrder.OVERALL)
    var positionFilter by mutableStateOf<String?>(null)
    var teamFilter by mutableStateOf<TeamRecord?>(null)
    var profileFilter by mutableStateOf<GameProfile?>(null)
    var quickEdit by mutableStateOf(true)

    val database: PesDatabase? get() = session?.database
    val players: List<PlayerRecord> get() = database?.players ?: emptyList()
    val teams: List<TeamRecord> get() = database?.teams ?: emptyList()
    val isOpen: Boolean get() = session != null
    val canExport: Boolean get() = session != null || nativeSession != null
    val editedCount: Int get() = session?.database?.changesCount() ?: nativeSession?.changedCount ?: 0

    fun notify(message: String) {
        banner = message
    }

    fun refreshLists() {
        saves = store.listSaves()
        backups = store.listBackups()
        history = store.history()
    }

    fun importFromUri(uri: Uri, name: String?) {
        scope.launch {
            busy = "Reading document"
            try {
                val data = withContext(Dispatchers.IO) { store.readUri(uri) }
                val stored = withContext(Dispatchers.IO) {
                    store.importBytes(data, name ?: "backup-${System.currentTimeMillis()}.zip")
                }
                openBytes(stored, data)
            } catch (e: Exception) {
                lastError = e.message ?: "Import failed"
                busy = null
            }
        }
    }

    fun openFile(file: File) {
        scope.launch {
            val bytes = try {
                withContext(Dispatchers.IO) { file.readBytes() }
            } catch (e: Exception) {
                lastError = "Could not read ${file.name}: ${e.message}"
                return@launch
            }
            openBytes(file, bytes)
        }
    }

    /**
     * Routes the document through the multi-format importer: native-port backup,
     * Xbox 360 package, extracted tree or a lone payload.
     */
    private suspend fun openBytes(file: File, bytes: ByteArray) {
        busy = "Inspecting save data"
        try {
            val outcome = withContext(Dispatchers.Default) { SaveImporter.import(bytes, file.name) }
            when (outcome) {
                is ImportOutcome.Native -> {
                    session = null
                    selectedPlayer = null
                    comparison = null
                    verification = null
                    native = outcome.backup
                    nativeSourceName = file.name
                    nativeOriginal = bytes
                    diagnostics = outcome.backup.diagnostics
                    val pkg = outcome.backup.primary()
                    nativePackage = pkg
                    nativeSession = NativeEditSession(outcome.backup, pkg)
                    nativeVerification = null
                    refreshLists()
                    store.log(
                        "Imported ${file.name}: ${pkg.save.header.gameLabel} ${pkg.saveType.label} " +
                            "(${pkg.save.teams.size} teams, ${pkg.save.players.size} players)"
                    )
                    banner = "${pkg.save.header.gameLabel} backup · ${pkg.saveType.label} · " +
                        "${pkg.save.teams.size} teams · ${pkg.save.players.size} players"
                    screen = Screen.CAREER
                }
                is ImportOutcome.Xbox -> {
                    busy = "Indexing 21,000 player records"
                    val created = withContext(Dispatchers.Default) { EditSession(outcome.loaded) }
                    native = null
                    nativePackage = null
                    nativeSession = null
                    nativeOriginal = null
                    session = created
                    selectedPlayer = null
                    comparison = null
                    verification = null
                    diagnostics = outcome.diagnostics
                    store.log("Opened ${file.name} as ${created.profile.displayName} (${created.database.playerCount} players)")
                    refreshLists()
                    banner = "${created.profile.displayName} loaded - ${created.loaded.decoded.confidence}% format confidence"
                    screen = Screen.PLAYER_DB
                }
            }
        } catch (e: ImportFailure) {
            diagnostics = e.report
            reportTitle = "Import rejected: ${file.name}"
            lastError = e.headline
        } catch (e: SaveException) {
            lastError = e.message
        } catch (e: Exception) {
            lastError = "Could not open save: ${e.message}"
        } finally {
            busy = null
        }
    }

    /** Switches the editor to another package inside the imported backup. */
    fun selectNativePackage(pkg: NativePackage) {
        val backup = native ?: return
        nativePackage = pkg
        nativeSession = NativeEditSession(backup, pkg)
        nativeVerification = null
        screen = Screen.CAREER
        banner = "Opened ${pkg.label()}"
    }

    fun showDiagnostics() {
        if (diagnostics.isEmpty()) return
        diagnosticsOpen = true
    }

    /** Rebuilds and verifies; returns the bytes ready to write. */
    suspend fun buildVerified(): ByteArray? {
        val current = session ?: return null
        return withContext(Dispatchers.Default) {
            val bytes = current.buildExport()
            val check = current.verify(bytes)
            verification = check
            if (!check.ok) {
                lastError = "Export verification failed: " + check.issues.joinToString("; ")
                null
            } else {
                bytes
            }
        }
    }

    fun exportToUri(uri: Uri) {
        scope.launch {
            if (nativeSession != null) {
                exportNative(uri)
                return@launch
            }
            busy = "Rebuilding save"
            try {
                val bytes = buildVerified()
                if (bytes == null) {
                    busy = null
                    return@launch
                }
                withContext(Dispatchers.IO) { store.exportToUri(uri, bytes) }
                val name = session?.loaded?.displayName ?: "save"
                lastExported = name
                store.log(
                    "Exported $name (${bytes.size} bytes, ${session?.database?.changesCount() ?: 0} edited players) - verification passed"
                )
                refreshLists()
                banner = "Exported and verified - ${bytes.size} bytes"
            } catch (e: Exception) {
                lastError = "Export failed: ${e.message}"
            } finally {
                busy = null
            }
        }
    }

    /** Rebuilds the backup, re-imports it, writes it and reports the verification result. */
    private suspend fun exportNative(uri: Uri) {
        val current = nativeSession ?: return
        busy = "Rebuilding backup"
        try {
            val bytes = withContext(Dispatchers.Default) { current.buildExport() }
            val check = withContext(Dispatchers.Default) { current.verify(bytes) }
            nativeVerification = check
            if (!check.ok) {
                lastError = "Export verification failed: " + check.issues.joinToString("; ")
                return
            }
            withContext(Dispatchers.IO) { store.exportToUri(uri, bytes) }
            val name = nativeSourceName ?: "backup.zip"
            lastExported = name
            store.log("Exported $name - ${check.detail}")
            refreshLists()
            banner = "Exported and verified · ${check.changedFields} field(s) · ${check.changedBytes} byte(s) rewritten"
        } catch (e: Exception) {
            lastError = "Export failed: ${e.message}"
        } finally {
            busy = null
        }
    }

    fun revertAll() {
        database?.players?.forEach { it.revertAll() }
        nativeSession?.save?.revertAll()
        nativeVerification = null
        banner = "All unsaved edits reverted"
    }

    fun makeBackup() {
        val nativeBytes = nativeOriginal
        val nativeName = nativeSourceName
        if (nativeBytes != null && nativeName != null) {
            scope.launch {
                busy = "Creating backup"
                try {
                    val file = withContext(Dispatchers.IO) {
                        store.backup(File(nativeName), nativeBytes)
                    }
                    store.log("Backup created: ${file.name}")
                    refreshLists()
                    banner = "Backup created: ${file.name}"
                } catch (e: Exception) {
                    lastError = "Backup failed: ${e.message}"
                } finally {
                    busy = null
                }
            }
            return
        }
        val current = session ?: return
        scope.launch {
            busy = "Creating backup"
            try {
                val file = withContext(Dispatchers.IO) {
                    store.backup(File(current.loaded.displayName), current.loaded.originalBytes)
                }
                store.log("Backup created: ${file.name}")
                refreshLists()
                banner = "Backup created: ${file.name}"
            } catch (e: Exception) {
                lastError = "Backup failed: ${e.message}"
            } finally {
                busy = null
            }
        }
    }

    fun restore(entry: BackupEntry) {
        scope.launch {
            busy = "Restoring backup"
            try {
                val file = withContext(Dispatchers.IO) {
                    store.restoreBackup(entry.file, entry.originalName + ".pes")
                }
                refreshLists()
                openFile(file)
                banner = "Original restored into a new save slot"
            } catch (e: Exception) {
                lastError = "Restore failed: ${e.message}"
                busy = null
            }
        }
    }

    fun delete(entry: SaveEntry) {
        store.deleteSave(entry)
        if (session?.loaded?.displayName?.endsWith(entry.file.name) == true) {
            session = null
        }
        refreshLists()
        banner = "${entry.name} removed"
    }

    fun runComparison() {
        val current = session ?: return
        scope.launch {
            busy = "Comparing bytes"
            try {
                val working = withContext(Dispatchers.Default) {
                    current.buildExport()
                }
                comparison = withContext(Dispatchers.Default) {
                    SaveComparator.compare(current.loaded.originalBytes, working, current.database)
                }
                screen = Screen.COMPARE
            } catch (e: Exception) {
                lastError = "Comparison failed: ${e.message}"
            } finally {
                busy = null
            }
        }
    }

    fun filteredPlayers(): List<PlayerRecord> {
        val query = search.trim().lowercase()
        var list = players.asSequence()
        if (query.isNotEmpty()) {
            list = list.filter {
                it.name.lowercase().contains(query) || it.shirtName.lowercase().contains(query)
            }
        }
        positionFilter?.let { pos ->
            list = list.filter { PosFilter.label(it).contains(pos) }
        }
        teamFilter?.let { team ->
            val ids = team.playerIds.filter { it != 0L }.toSet()
            list = list.filter { it.get(F.ID).toLong() in ids }
        }
        val sorted = when (sort) {
            SortOrder.OVERALL -> list.sortedByDescending { it.overall() }
            SortOrder.NAME -> list.sortedBy { it.name.lowercase() }
            SortOrder.POSITION -> list.sortedBy { it.get(F.REG_POS) }
            SortOrder.AGE -> list.sortedBy { it.get(F.AGE) }
            SortOrder.SPEED -> list.sortedByDescending { it.get(F.SPEED) }
            SortOrder.POTENTIAL -> list.sortedByDescending { it.get(F.ATK) }
        }
        return sorted.take(4000).toList()
    }

    fun squadOf(team: TeamRecord): List<PlayerRecord> {
        val ids = team.playerIds.filter { it != 0L }.toSet()
        return players.filter { it.get(F.ID).toLong() in ids }.sortedByDescending { it.overall() }
    }

    fun clearError() {
        lastError = null
    }
}

object PosFilter {
    fun label(player: PlayerRecord): String =
        com.typhon.peseditor.pes.Positions.registeredLabel(player.get(F.REG_POS))
}
