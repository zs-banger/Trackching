package app.trackching

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.trackching.db.TrackchingDatabase
import kotlinx.datetime.LocalDate
import java.io.File
import java.util.Properties
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MigrationTest {

    /** The committed snapshot of schema version 1. Tests run from the `shared/` folder. */
    private val version1 = File("src/commonMain/sqldelight/databases/1.db")

    private val drivers = mutableListOf<SqlDriver>()

    @AfterTest
    fun closeDrivers() = drivers.forEach { it.close() }

    /** A throwaway copy of 1.db, so a test can never change the committed file. */
    private fun openCopyOfVersion1(): SqlDriver {
        val copy = File.createTempFile("trackching-v1-", ".db").apply { deleteOnExit() }
        version1.copyTo(copy, overwrite = true)
        return JdbcSqliteDriver("jdbc:sqlite:${copy.path}", Properties().apply { put("foreign_keys", "true") })
            .also { drivers += it }
    }

    /**
     * One account and one ₱120 expense, written in plain SQL for version 1's tables.
     * Plain SQL on purpose: the app's generated queries always match the *newest* tables,
     * and this has to keep working against version 1 forever.
     */
    private fun addOneExpense(driver: SqlDriver) {
        driver.execute(null, "INSERT INTO account(name) VALUES ('Cash')", 0)
        driver.execute(null, "INSERT INTO txn(kind, centavos, account_id, occurred_at) VALUES ('EXPENSE', 12000, 1, 0)", 0)
    }

    @Test
    fun version1GetsAnEmptyRepeatTable() {
        val driver = openCopyOfVersion1()
        addOneExpense(driver)

        TrackchingDatabase.Schema.migrate(driver, 1, TrackchingDatabase.Schema.version)

        val db = TrackchingDatabase(driver)
        assertEquals(emptyList(), db.repeatRuleQueries.allRules().executeAsList())
        Ledger(db).addRepeat(RepeatRule(1, RepeatUnit.MONTH, LocalDate(2026, 1, 31)), "EXPENSE", 50_000, 1, null, null)
        assertEquals(1, db.repeatRuleQueries.allRules().executeAsList().size)
    }

    @Test
    fun upgradingFromVersion1KeepsMyTransactions() {
        val driver = openCopyOfVersion1()
        addOneExpense(driver)

        // Exactly what Android does when an older app's database meets this version.
        TrackchingDatabase.Schema.migrate(driver, 1, TrackchingDatabase.Schema.version)

        // The app's own queries, on the newest tables, still see the transaction.
        val db = TrackchingDatabase(driver)
        assertEquals(1L, db.txnQueries.countAll().executeAsOne())
        assertEquals(12_000L, db.txnQueries.byId(1).executeAsOne().centavos)
    }

    @Test
    fun oldTransactionsAreNotFromARepeat() {
        val driver = openCopyOfVersion1()
        addOneExpense(driver)

        TrackchingDatabase.Schema.migrate(driver, 1, TrackchingDatabase.Schema.version)

        assertNull(TrackchingDatabase(driver).txnQueries.byId(1).executeAsOne().repeat_id)
    }

    @Test
    fun rebuildingTxnKeepsEveryColumn() {
        val driver = openCopyOfVersion1()
        addOneExpense(driver)

        TrackchingDatabase.Schema.migrate(driver, 1, TrackchingDatabase.Schema.version)

        val txn = TrackchingDatabase(driver).txnQueries.byId(1).executeAsOne()
        assertEquals("EXPENSE", txn.kind)
        assertEquals(1L, txn.account_id)
    }

    @Test
    fun afterUpgradingAnIouCanBeSaved() {
        val driver = openCopyOfVersion1()
        addOneExpense(driver)

        TrackchingDatabase.Schema.migrate(driver, 1, TrackchingDatabase.Schema.version)

        val ledger = Ledger(TrackchingDatabase(driver))
        val id = ledger.addIou(NewIou(IouKind.OWE, "Juan", 50_000, "", LocalDate(2026, 1, 15)), 1, 0)
        assertEquals(50_000, ledger.iouLeft(id))
        assertEquals(50_000 - 12_000, ledger.balance(1))
    }

    @Test
    fun oldEventsDontRepeat() {
        val driver = openCopyOfVersion1()
        driver.execute(null, "INSERT INTO event(name, start_date) VALUES ('Baguio', '2026-12-20')", 0)

        TrackchingDatabase.Schema.migrate(driver, 1, TrackchingDatabase.Schema.version)

        assertNull(eventRowOf(TrackchingDatabase(driver).eventQueries.byId(1).executeAsOne()).repeat)
    }

    @Test
    fun oldEventsAreNotOccasional() {
        val driver = openCopyOfVersion1()
        driver.execute(null, "INSERT INTO event(name, start_date) VALUES ('Baguio', '2026-12-20')", 0)

        TrackchingDatabase.Schema.migrate(driver, 1, TrackchingDatabase.Schema.version)

        val db = TrackchingDatabase(driver)
        assertEquals(false, eventRowOf(db.eventQueries.byId(1).executeAsOne()).occasional)
        assertEquals(emptyList(), db.eventQueries.runsOf(1).executeAsList())
    }

    @Test
    fun oldIousDidntPayForAnything() {
        val driver = openCopyOfVersion1()
        addOneExpense(driver)
        // An IOU saved by the app before P3-8 (schema 6), with its money as an 'IOU' transaction.
        TrackchingDatabase.Schema.migrate(driver, 1, 6)
        driver.execute(null, "INSERT INTO txn(kind, centavos, account_id, occurred_at) VALUES ('IOU', 50000, 1, 0)", 0)
        driver.execute(null, "INSERT INTO person(name) VALUES ('Juan')", 0)
        driver.execute(
            null,
            "INSERT INTO iou(kind, person_id, centavos, opened_on, txn_id) VALUES ('OWE', 1, 50000, '2026-01-15', 2)",
            0,
        )

        TrackchingDatabase.Schema.migrate(driver, 6, TrackchingDatabase.Schema.version)

        val edit = Ledger(TrackchingDatabase(driver)).iouToEdit(1)
        assertNull(edit?.spend)
        assertEquals(1L, edit?.money?.account_id)
    }

    @Test
    fun oldIousAreNotInParts() {
        val driver = openCopyOfVersion1()
        addOneExpense(driver)
        // An IOU from before P3-17 (schema 7): one due date, no installments.
        TrackchingDatabase.Schema.migrate(driver, 1, 7)
        driver.execute(null, "INSERT INTO txn(kind, centavos, account_id, occurred_at) VALUES ('IOU', 50000, 1, 0)", 0)
        driver.execute(null, "INSERT INTO person(name) VALUES ('Juan')", 0)
        driver.execute(
            null,
            "INSERT INTO iou(kind, person_id, centavos, opened_on, due_on, txn_id) VALUES ('OWE', 1, 50000, '2026-01-15', '2026-02-15', 2)",
            0,
        )

        TrackchingDatabase.Schema.migrate(driver, 7, TrackchingDatabase.Schema.version)

        val ledger = Ledger(TrackchingDatabase(driver))
        assertEquals(emptyList(), ledger.iouToEdit(1)?.installments)
        assertEquals(emptyList(), ledger.dueInstallments(LocalDate(2026, 3, 1)))
    }

    @Test
    fun oldAccountsHaveNoCreditTerms() {
        val driver = openCopyOfVersion1()
        addOneExpense(driver)

        TrackchingDatabase.Schema.migrate(driver, 1, TrackchingDatabase.Schema.version)

        val account = TrackchingDatabase(driver).accountQueries.backupAll().executeAsList().single()
        assertNull(account.due_day)
        assertNull(account.minimum_centavos)
    }

    @Test
    fun oldDatabasesHaveNoCardPlans() {
        val driver = openCopyOfVersion1()
        addOneExpense(driver)
        TrackchingDatabase.Schema.migrate(driver, 1, TrackchingDatabase.Schema.version)
        assertEquals(emptyList(), TrackchingDatabase(driver).creditQueries.allCardPayments().executeAsList())
    }

    @Test
    fun oldTransactionsAndRepeatsHaveNoNote() {
        val driver = openCopyOfVersion1()
        addOneExpense(driver)
        TrackchingDatabase.Schema.migrate(driver, 1, TrackchingDatabase.Schema.version)

        val db = TrackchingDatabase(driver)
        assertEquals("", db.txnQueries.byId(1).executeAsOne().note)
        Ledger(db).addRepeat(RepeatRule(1, RepeatUnit.MONTH, LocalDate(2026, 1, 31)), "EXPENSE", 50_000, 1, null, null)
        assertEquals("", db.repeatRuleQueries.allRules().executeAsList().single().note)
    }

    @Test
    fun upgradingAddsTheLookupIndexes() {
        val driver = openCopyOfVersion1()
        addOneExpense(driver)
        TrackchingDatabase.Schema.migrate(driver, 1, TrackchingDatabase.Schema.version)

        val indexes = driver.executeQuery(null, "SELECT name FROM sqlite_master WHERE type = 'index'", { cursor ->
            val names = mutableListOf<String>()
            while (cursor.next().value) names += cursor.getString(0)!!
            QueryResult.Value(names)
        }, 0).value
        val wanted = listOf("txn_by_account", "txn_by_to_account", "txn_by_event", "txn_by_category")
        assertTrue(indexes.containsAll(wanted), "Indexes: $indexes")
        // The transaction is still there after the indexes are built.
        assertEquals(1L, TrackchingDatabase(driver).txnQueries.countAll().executeAsOne())
    }

    @Test
    fun oldCategoriesStartAsVariable() { // P6-14
        val driver = openCopyOfVersion1()
        driver.execute(null, "INSERT INTO category(name, kind, color) VALUES ('Rent', 'EXPENSE', 0)", 0)
        TrackchingDatabase.Schema.migrate(driver, 1, TrackchingDatabase.Schema.version)
        val ledger = Ledger(TrackchingDatabase(driver))
        assertEquals(SpendGroup.Variable, ledger.categoryGroup(1))
        ledger.setCategoryGroup(1, SpendGroup.Fixed)
        assertEquals(SpendGroup.Fixed, ledger.categoryGroup(1))
    }
}
