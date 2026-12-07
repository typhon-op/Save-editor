package com.typhon.peseditor

import com.typhon.peseditor.save.CareerLists
import com.typhon.peseditor.save.CareerSlotId
import com.typhon.peseditor.save.CareerWorkspaces
import com.typhon.peseditor.save.ImportOutcome
import com.typhon.peseditor.save.NativeBackup
import com.typhon.peseditor.save.PlayerSort
import com.typhon.peseditor.save.SaveImporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * Proves the data separation the UI relies on.
 *
 * Master League and Become a Legend live in separate slots with separate packages, separate
 * decoded tables, separate edits and separate selections; a search only narrows the rows it
 * returns and never rewrites the database; and exporting one slot leaves the other slot's
 * package byte for byte identical.
 */
class CareerSeparationTest {

    private fun fixture(name: String): File {
        val candidates = listOf(
            File("fixtures/raw/$name"),
            File("../fixtures/raw/$name"),
            File("../../fixtures/raw/$name")
        )
        return candidates.firstOrNull { it.isFile } ?: candidates.first()
    }

    private fun require(name: String): File {
        val file = fixture(name)
        assumeTrue("fixture $name is not present", file.isFile && file.length() > 0)
        return file
    }

    private fun backup(name: String): NativeBackup {
        val outcome = SaveImporter.import(require(name).readBytes(), name)
        assertTrue("archive must import as a native backup", outcome is ImportOutcome.Native)
        return (outcome as ImportOutcome.Native).backup
    }

    @Test
    fun `a backup fills only the two slots of its own game`() {
        val registry = CareerWorkspaces()
        val loaded = registry.load(backup("pes2017.zip"))

        assertEquals("one package per career mode", 2, loaded.size)
        assertTrue(loaded.any { it.id == CareerSlotId.PES2017_MASTER_LEAGUE })
        assertTrue(loaded.any { it.id == CareerSlotId.PES2017_BECOME_A_LEGEND })
        assertFalse("no PES 2018 slot may appear", registry.has(CareerSlotId.PES2018_MASTER_LEAGUE))
        assertFalse(registry.has(CareerSlotId.PES2018_BECOME_A_LEGEND))

        val ml = registry.slot(CareerSlotId.PES2017_MASTER_LEAGUE)!!
        val bal = registry.slot(CareerSlotId.PES2017_BECOME_A_LEGEND)!!
        assertNotEquals("the two modes never share a package", ml.pkg.dataPath, bal.pkg.dataPath)
        assertTrue("Master League carries the manager pair", ml.workspace.managerRecords.isNotEmpty())
        assertTrue("Become a Legend must not inherit it", bal.workspace.managerRecords.isEmpty())
    }

    @Test
    fun `editing one career mode never changes the other`() {
        val registry = CareerWorkspaces()
        registry.load(backup("pes2017.zip"))
        val ml = registry.slot(CareerSlotId.PES2017_MASTER_LEAGUE)!!
        val bal = registry.slot(CareerSlotId.PES2017_BECOME_A_LEGEND)!!

        val balBefore = bal.workspace.players.map { it.name }
        val balBytesBefore = bal.pkg.bytes.copyOf()

        val player = ml.workspace.namedPlayers.first()
        assertEquals(null, ml.workspace.setPlayerName(player.index, "ML ONLY"))

        assertEquals("ML edit is tracked in its own slot", 1, ml.workspace.changedCount)
        assertEquals("BAL slot stays untouched", 0, bal.workspace.changedCount)
        assertEquals("BAL names are unchanged", balBefore, bal.workspace.players.map { it.name })
        assertTrue("BAL payload is unchanged", balBytesBefore.contentEquals(bal.workspace.buildPayload()))
    }

    @Test
    fun `both games keep four independent slots`() {
        val registry = CareerWorkspaces()
        registry.load(backup("pes2017.zip"))
        val ml2017 = registry.slot(CareerSlotId.PES2017_MASTER_LEAGUE)!!
        ml2017.workspace.setPlayerName(ml2017.workspace.namedPlayers.first().index, "SEVENTEEN")

        registry.load(backup("pes2018.zip"))
        assertEquals("four slots", 4, registry.contents.size)
        assertNotNull(registry.slot(CareerSlotId.PES2018_MASTER_LEAGUE))
        assertNotNull(registry.slot(CareerSlotId.PES2018_BECOME_A_LEGEND))
        assertEquals(
            "the 2017 edit survives loading 2018",
            1,
            registry.slot(CareerSlotId.PES2017_MASTER_LEAGUE)!!.workspace.changedCount
        )
        assertEquals(
            "the 2018 slot starts clean",
            0,
            registry.slot(CareerSlotId.PES2018_MASTER_LEAGUE)!!.workspace.changedCount
        )
    }

    @Test
    fun `search narrows rows and never rewrites the database`() {
        val registry = CareerWorkspaces()
        registry.load(backup("pes2017.zip"))
        val ml = registry.slot(CareerSlotId.PES2017_MASTER_LEAGUE)!!
        val total = ml.workspace.namedCount

        val hit = CareerLists.players(ml, "GIVELET", PlayerSort.RECORD)
        assertTrue("the search must find a real record", hit.any { it.name.contains("GIVELET") })

        val miss = CareerLists.players(ml, "ZZZZZZ", PlayerSort.RECORD)
        assertTrue("no match returns no rows", miss.isEmpty())
        assertEquals("the database total is untouched", total, ml.workspace.namedCount)
        assertEquals(
            "the result line reports the filter",
            "0 of $total",
            CareerLists.resultLine(total, miss.size)
        )

        val sorted = CareerLists.players(ml, "", PlayerSort.NAME)
        assertEquals("sorting keeps every record", total, sorted.size)
        assertEquals(sorted.map { it.name.lowercase() }, sorted.map { it.name.lowercase() }.sorted())
    }

    @Test
    fun `exporting one slot leaves the other slot untouched`() {
        val registry = CareerWorkspaces()
        registry.load(backup("pes2018.zip"))
        val ml = registry.slot(CareerSlotId.PES2018_MASTER_LEAGUE)!!
        val bal = registry.slot(CareerSlotId.PES2018_BECOME_A_LEGEND)!!
        val balBytes = bal.pkg.bytes.copyOf()

        assertEquals(null, ml.workspace.setManagerName("SEPARATION MGR"))
        val exported = ml.edits.buildExport()
        val check = ml.edits.verify(exported)
        assertTrue("export verification: ${check.issues.joinToString()}", check.ok)

        val reopened = SaveImporter.import(exported, "export.zip") as ImportOutcome.Native
        val balAgain = reopened.backup.packageFor(bal.pkg.dataPath)
        assertNotNull("the BAL package must still be in the archive", balAgain)
        assertTrue("the BAL payload must be byte identical", balBytes.contentEquals(balAgain!!.bytes))
    }
}
