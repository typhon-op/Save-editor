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
import com.typhon.peseditor.save.PesDatabase
import com.typhon.peseditor.save.SaveComparator
import com.typhon.peseditor.save.SaveEntry
import com.typhon.peseditor.save.SaveException
import com.typhon.peseditor.save.SaveStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class Screen(val label: String, val glyph: String) {
    HOME("Home", "H"),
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
                val file = withContext(Dispatchers.IO) { store.importFromUri(uri, name) }
                openFile(file)
            } catch (e: Exception) {
                lastError = e.message ?: "Import failed"
                busy = null
            }
        }
    }

    fun openFile(file: File) {
        scope.launch {
            busy = "Decrypting save"
            try {
                val loaded = withContext(Dispatchers.Default) { store.load(file) }
                busy = "Indexing 21,000 player records"
                val created = withContext(Dispatchers.Default) { EditSession(loaded) }
                session = created
                selectedPlayer = null
                comparison = null
                verification = null
                store.log("Opened ${file.name} as ${created.profile.displayName} (${created.database.playerCount} players)")
                refreshLists()
                banner = "${created.profile.displayName} loaded - ${created.loaded.decoded.confidence}% format confidence"
                screen = Screen.PLAYER_DB
            } catch (e: SaveException) {
                lastError = e.message
            } catch (e: Exception) {
                lastError = "Could not open save: ${e.message}"
            } finally {
                busy = null
            }
        }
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

    fun makeBackup() {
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

    fun revertAll() {
        database?.players?.forEach { it.revertAll() }
        banner = "All unsaved edits reverted"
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
