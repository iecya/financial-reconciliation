package io.github.iecya.reconciliation.adapters.outbound

import io.github.iecya.reconciliation.domain.ConcurrencyViolationException
import io.github.iecya.reconciliation.domain.RecordTransactionStatus
import io.github.iecya.reconciliation.domain.FinancialTransactionIdentityConflictException
import io.github.iecya.reconciliation.domain.InvalidSourceRecordException
import io.github.iecya.reconciliation.domain.InvalidTransactionReferenceException
import io.github.iecya.reconciliation.domain.InvalidTransactionVersionException
import io.github.iecya.reconciliation.domain.MissingSourceRecordException
import io.github.iecya.reconciliation.domain.ReportTransaction
import io.github.iecya.reconciliation.domain.Transaction
import io.github.iecya.reconciliation.domain.TransactionNotFoundException
import io.github.iecya.reconciliation.domain.TransactionStatus
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertInstanceOf
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.jdbc.core.JdbcTemplate
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.postgresql.PostgreSQLContainer
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import javax.sql.DataSource

@Testcontainers
@SpringBootTest
class PostgresqlRepositoryTest {
    @Autowired
    lateinit var jdbcTemplate: JdbcTemplate

    @Autowired
    lateinit var dataSource: DataSource

    lateinit var repository: PostgresqlRepository
    companion object {
        @Container
        @ServiceConnection
        @JvmStatic
        val db = PostgreSQLContainer("postgres:18")
    }

    @BeforeEach
    fun setup() {
        repository = PostgresqlRepository(dataSource = dataSource)
        jdbcTemplate.execute("TRUNCATE TABLE financial_transaction_versions, financial_transactions")
    }

    @Test
    fun `GIVEN no Financial Transaction exists for a reference, WHEN the first eligible record is reconciled and its resulting Transaction snapshot is saved, THEN the identity and version 1 are durably stored in PostgreSQL and can be retrieved by reference`() {
        val transactionReference = "PAY-10001"
        val recordTransactionStatus = RecordTransactionStatus.PENDING
        val recordAmount = 10_000L
        val shopTransactionDate = LocalDate.of(2026, 11, 10)
        val transaction = Transaction(
            financialTransactionId = UUID.randomUUID(),
            transactionReference = transactionReference,
            transactionStatus = TransactionStatus.UNMATCHED,
            shopRecordStatus = recordTransactionStatus,
            shopRecordAmount = recordAmount,
            shopRecordTransactionDate = shopTransactionDate,
            version = 1,
        )
        val transactions = listOf(transaction)
        repository.saveTransactions(transactions)

        val result = repository.loadTransaction(transactionReference)
        assertEquals(transaction, result)
    }

    @Test
    fun `GIVEN a persisted first version of a Financial Transaction, WHEN a subsequent eligible record is reconciled and its next snapshot is saved, THEN retrieval by reference returns the highest version`() {
        val firstVersion = Transaction(
            financialTransactionId = UUID.randomUUID(),
            transactionReference = "PAY-10002",
            transactionStatus = TransactionStatus.UNMATCHED,
            shopRecordStatus = RecordTransactionStatus.COMPLETED,
            shopRecordAmount = 10_000L,
            shopRecordTransactionDate = LocalDate.of(2026, 11, 10),
            version = 1,
        )
        val secondVersion = firstVersion.copy(
            transactionStatus = TransactionStatus.MATCHED,
            ppRecordStatus = RecordTransactionStatus.COMPLETED,
            ppRecordAmount = 10_000L,
            ppRecordTransactionDate = LocalDate.of(2026, 11, 10),
            version = 2,
        )

        repository.saveTransactions(listOf(firstVersion))
        repository.saveTransactions(listOf(secondVersion))

        val result = repository.loadTransaction(firstVersion.transactionReference)
        val savedVersionCount = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM financial_transaction_versions WHERE financial_transaction_id = ?",
            Int::class.java,
            firstVersion.financialTransactionId,
        )

        assertEquals(2, savedVersionCount)
        assertEquals(secondVersion, result)
    }

    @Test
    fun `GIVEN persisted transactions with SHOP dates before on within and after the requested period and PP dates in different periods, WHEN loadReportTransactions is called, THEN only transactions with an inclusive in-period SHOP date are returned`() {
        val startDate = LocalDate.of(2026, 11, 10)
        val endDate = LocalDate.of(2026, 11, 12)
        val beforeShopDate = startDate.minusDays(1)
        val afterShopDate = endDate.plusDays(1)
        val transactions = listOf(
            transactionWithShopAndPPDates("PAY-REPORT-BEFORE", beforeShopDate, startDate),
            transactionWithShopAndPPDates("PAY-REPORT-START", startDate, afterShopDate),
            transactionWithShopAndPPDates("PAY-REPORT-WITHIN", startDate.plusDays(1), beforeShopDate),
            transactionWithShopAndPPDates("PAY-REPORT-END", endDate, afterShopDate),
            transactionWithShopAndPPDates("PAY-REPORT-AFTER", afterShopDate, startDate),
        )
        repository.saveTransactions(transactions)

        val result = repository.loadReportTransactions(startDate, endDate)
        val expected = transactions
            .filter { it.shopRecordTransactionDate in startDate..endDate }
            .map { transaction ->
                val createdAt = jdbcTemplate.queryForObject(
                    "SELECT created_at FROM financial_transaction_versions WHERE financial_transaction_id = ? AND version = ?",
                    { rs, _ -> rs.getTimestamp("created_at").toInstant() },
                    transaction.financialTransactionId,
                    transaction.version,
                )
                ReportTransaction(
                    transactionReference = transaction.transactionReference,
                    transactionDate = transaction.shopRecordTransactionDate!!,
                    lastReconciledAt = createdAt!!,
                    transactionStatus = transaction.transactionStatus,
                    shopRecordStatus = transaction.shopRecordStatus,
                    shopRecordAmount = transaction.shopRecordAmount,
                    ppRecordStatus = transaction.ppRecordStatus,
                    ppRecordAmount = transaction.ppRecordAmount,
                )
            }

        assertEquals(expected.size, result.size)
        assertEquals(expected.toSet(), result.toSet())
    }

    @Test
    fun `GIVEN persisted transactions without a SHOP record and PP dates inside and outside the selected period, WHEN loadReportTransactions is called, THEN inclusion and the effective date are determined by the PP date`() {
        val startDate = LocalDate.of(2026, 11, 10)
        val endDate = LocalDate.of(2026, 11, 12)
        val insideDate = startDate.plusDays(1)
        val outsideDate = endDate.plusDays(1)
        val insideTransaction = ppOnlyTransaction("PAY-REPORT-PP-INSIDE", insideDate)
        val outsideTransaction = ppOnlyTransaction("PAY-REPORT-PP-OUTSIDE", outsideDate)
        repository.saveTransactions(listOf(insideTransaction, outsideTransaction))

        val result = repository.loadReportTransactions(startDate, endDate)
        val createdAt = jdbcTemplate.queryForObject(
            "SELECT created_at FROM financial_transaction_versions WHERE financial_transaction_id = ? AND version = ?",
            { rs, _ -> rs.getTimestamp("created_at").toInstant() },
            insideTransaction.financialTransactionId,
            insideTransaction.version,
        )
        val expected = ReportTransaction(
            transactionReference = insideTransaction.transactionReference,
            transactionDate = insideDate,
            lastReconciledAt = createdAt!!,
            transactionStatus = insideTransaction.transactionStatus,
            shopRecordStatus = null,
            shopRecordAmount = null,
            ppRecordStatus = insideTransaction.ppRecordStatus,
            ppRecordAmount = insideTransaction.ppRecordAmount,
        )

        assertEquals(1, result.size)
        assertEquals(setOf(expected), result.toSet())
    }

    @Test
    fun `GIVEN transactions with an in-period historical PP date and multiple in-period snapshots, WHEN loadReportTransactions is called, THEN only the latest version is returned when its effective date is in range`() {
        val startDate = LocalDate.of(2026, 11, 10)
        val endDate = LocalDate.of(2026, 11, 12)
        val historicalPpInRange = ppOnlyTransaction(
            "PAY-REPORT-LATEST-OUTSIDE",
            startDate.plusDays(1),
        )
        val latestOutsideRange = historicalPpInRange.copy(
            transactionStatus = TransactionStatus.PENDING,
            shopRecordStatus = RecordTransactionStatus.PENDING,
            shopRecordAmount = historicalPpInRange.ppRecordAmount,
            shopRecordTransactionDate = endDate.plusDays(1),
            version = 2,
        )
        val firstInRangeVersion = validTransaction().copy(
            transactionReference = "PAY-REPORT-MULTIPLE-IN-RANGE",
            transactionStatus = TransactionStatus.UNMATCHED,
            shopRecordStatus = RecordTransactionStatus.COMPLETED,
            shopRecordTransactionDate = startDate,
        )
        val latestInRangeVersion = firstInRangeVersion.copy(
            transactionStatus = TransactionStatus.MATCHED,
            ppRecordStatus = RecordTransactionStatus.COMPLETED,
            ppRecordAmount = firstInRangeVersion.shopRecordAmount,
            ppRecordTransactionDate = endDate.plusDays(1),
            version = 2,
        )
        repository.saveTransactions(listOf(
            historicalPpInRange,
            latestOutsideRange,
            firstInRangeVersion,
            latestInRangeVersion,
        ))

        val result = repository.loadReportTransactions(startDate, endDate)
        val latestCreatedAt = jdbcTemplate.queryForObject(
            "SELECT created_at FROM financial_transaction_versions WHERE financial_transaction_id = ? AND version = ?",
            { rs, _ -> rs.getTimestamp("created_at").toInstant() },
            latestInRangeVersion.financialTransactionId,
            latestInRangeVersion.version,
        )
        val expected = ReportTransaction(
            transactionReference = latestInRangeVersion.transactionReference,
            transactionDate = startDate,
            lastReconciledAt = latestCreatedAt!!,
            transactionStatus = latestInRangeVersion.transactionStatus,
            shopRecordStatus = latestInRangeVersion.shopRecordStatus,
            shopRecordAmount = latestInRangeVersion.shopRecordAmount,
            ppRecordStatus = latestInRangeVersion.ppRecordStatus,
            ppRecordAmount = latestInRangeVersion.ppRecordAmount,
        )

        assertEquals(1, result.size)
        assertEquals(setOf(expected), result.toSet())
    }

    @Test
    fun `GIVEN persisted transactions whose effective dates are outside the selected period, WHEN loadReportTransactions is called, THEN an empty collection is returned`() {
        val startDate = LocalDate.of(2026, 11, 10)
        val endDate = LocalDate.of(2026, 11, 12)
        val transactions = listOf(
            transactionWithShopAndPPDates("PAY-REPORT-NONE-BEFORE", startDate.minusDays(1), startDate.minusDays(1)),
            transactionWithShopAndPPDates("PAY-REPORT-NONE-AFTER", endDate.plusDays(1), endDate.plusDays(1)),
        )
        repository.saveTransactions(transactions)

        val result = repository.loadReportTransactions(startDate, endDate)

        assertEquals(0, result.size)
        assertEquals(emptySet<ReportTransaction>(), result.toSet())
    }

    @Test
    fun `GIVEN a Financial Transaction with multiple persisted versions, WHEN a specific earlier version is requested, THEN its original source information status and version are returned unchanged and its original created_at is retained in storage`() {
        val firstVersion = validTransaction().copy(transactionReference = "PAY-HISTORY-10001")
        val secondVersion = firstVersion.copy(
            transactionStatus = TransactionStatus.PENDING,
            ppRecordStatus = RecordTransactionStatus.COMPLETED,
            ppRecordAmount = 10_000L,
            ppRecordTransactionDate = LocalDate.of(2026, 11, 11),
            version = 2,
        )
        repository.saveTransactions(listOf(firstVersion))
        val originalCreatedAt = jdbcTemplate.queryForObject(
            "SELECT created_at FROM financial_transaction_versions WHERE financial_transaction_id = ? AND version = ?",
            { rs, _ -> rs.getTimestamp("created_at").toInstant() },
            firstVersion.financialTransactionId,
            firstVersion.version,
        )

        repository.saveTransactions(listOf(secondVersion))

        val result = repository.loadTransactionVersion(firstVersion.transactionReference, firstVersion.version)
        val retainedCreatedAt = jdbcTemplate.queryForObject(
            "SELECT created_at FROM financial_transaction_versions WHERE financial_transaction_id = ? AND version = ?",
            { rs, _ -> rs.getTimestamp("created_at").toInstant() },
            firstVersion.financialTransactionId,
            firstVersion.version,
        )

        assertEquals(firstVersion, result)
        assertEquals(originalCreatedAt, retainedCreatedAt)
    }

    @Test
    fun `GIVEN a reference that has never been stored, WHEN loadTransaction is called, THEN TransactionNotFoundException is thrown`() {
        val transactionReference = "PAY-NEVER-STORED"

        assertThrows<TransactionNotFoundException> {
            repository.loadTransaction(transactionReference)
        }
    }

    @Test
    fun `GIVEN a valid transaction followed by an invalid transaction, WHEN the collection is saved, THEN an exception is thrown and neither transaction is persisted`() {
        val validTransaction = validTransaction()
        val invalidTransaction = validTransaction().copy(version = 0)
        val transactionIds = listOf(validTransaction.financialTransactionId, invalidTransaction.financialTransactionId)

        assertThrows<InvalidTransactionVersionException> {
            repository.saveTransactions(listOf(validTransaction, invalidTransaction))
        }

        transactionIds.forEach { transactionId ->
            val transactionCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM financial_transactions WHERE financial_transaction_id = ?",
                Int::class.java,
                transactionId,
            )
            val versionCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM financial_transaction_versions WHERE financial_transaction_id = ?",
                Int::class.java,
                transactionId,
            )
            assertEquals(0, transactionCount)
            assertEquals(0, versionCount)
        }
    }

    @Test
    fun `GIVEN a newly persisted transaction version, WHEN its stored row is inspected, THEN created_at is is non-null`() {
        val financialTransactionId = UUID.randomUUID()
        val transaction = Transaction(
            financialTransactionId = financialTransactionId,
            transactionReference = "PAY-10001",
            transactionStatus = TransactionStatus.UNMATCHED,
            shopRecordStatus = RecordTransactionStatus.PENDING,
            shopRecordAmount = 10_000L,
            shopRecordTransactionDate = LocalDate.of(2026, 11, 10),
            version = 1,
        )
        val transactions = listOf(transaction)
        repository.saveTransactions(transactions)

        val transactionCreatedAt = jdbcTemplate.queryForObject(
            "SELECT created_at FROM financial_transaction_versions WHERE financial_transaction_id = ? LIMIT 1",
            { rs, _ -> rs.getTimestamp("created_at").toInstant() },
            financialTransactionId
        )

        assertNotNull(transactionCreatedAt)
        assertInstanceOf<Instant>(transactionCreatedAt)
    }

    @Test
    fun `GIVEN a transaction reference already belongs to a different id, WHEN a transaction with that reference and a new id is saved, THEN an identity conflict is thrown`() {
        val transactionReference = "PAY-10003"
        val existingTransaction = Transaction(
            financialTransactionId = UUID.randomUUID(),
            transactionReference = transactionReference,
            transactionStatus = TransactionStatus.UNMATCHED,
            shopRecordStatus = RecordTransactionStatus.PENDING,
            shopRecordAmount = 10_000L,
            shopRecordTransactionDate = LocalDate.of(2026, 11, 10),
            version = 1,
        )
        val conflictingTransaction = existingTransaction.copy(
            financialTransactionId = UUID.randomUUID(),
        )

        repository.saveTransactions(listOf(existingTransaction))

        assertThrows<FinancialTransactionIdentityConflictException> {
            repository.saveTransactions(listOf(conflictingTransaction))
        }
    }

    @Test
    fun `GIVEN a transaction id already belongs to a different reference, WHEN a transaction with that id and a new reference is saved, THEN an identity conflict is thrown`() {
        val existingTransaction = validTransaction()
        val conflictingTransaction = existingTransaction.copy(
            transactionReference = "PAY-10004",
        )

        repository.saveTransactions(listOf(existingTransaction))

        assertThrows<FinancialTransactionIdentityConflictException> {
            repository.saveTransactions(listOf(conflictingTransaction))
        }
    }

    @Test
    fun `GIVEN a transaction version already exists, WHEN the same version is saved again, THEN a concurrency violation is thrown`() {
        val transaction = validTransaction()

        repository.saveTransactions(listOf(transaction))

        assertThrows<ConcurrencyViolationException> {
            repository.saveTransactions(listOf(transaction))
        }
    }

    @Test
    fun `GIVEN a transaction with a version below one, WHEN it is saved, THEN an invalid transaction version exception is thrown`() {
        val transaction = validTransaction().copy(version = 0)

        assertThrows<InvalidTransactionVersionException> {
            repository.saveTransactions(listOf(transaction))
        }
    }

    @Test
    fun `GIVEN a transaction with a partially populated SHOP record, WHEN it is saved, THEN an invalid source record exception is thrown`() {
        val transaction = validTransaction().copy(shopRecordTransactionDate = null)

        assertThrows<InvalidSourceRecordException> {
            repository.saveTransactions(listOf(transaction))
        }
    }

    @Test
    fun `GIVEN a transaction with a partially populated PP record, WHEN it is saved, THEN an invalid source record exception is thrown`() {
        val transaction = validTransaction().copy(
            ppRecordStatus = RecordTransactionStatus.COMPLETED,
            ppRecordAmount = 12_000L,
            ppRecordTransactionDate = null,
        )

        assertThrows<InvalidSourceRecordException> {
            repository.saveTransactions(listOf(transaction))
        }
    }

    @Test
    fun `GIVEN a transaction with a blank reference, WHEN it is saved, THEN an invalid transaction reference exception is thrown`() {
        val transaction = validTransaction().copy(transactionReference = "   ")

        assertThrows<InvalidTransactionReferenceException> {
            repository.saveTransactions(listOf(transaction))
        }
    }

    @Test
    fun `GIVEN a transaction with no source record, WHEN it is saved, THEN a missing source record exception is thrown`() {
        val transaction = validTransaction().copy(
            shopRecordStatus = null,
            shopRecordAmount = null,
            shopRecordTransactionDate = null,
        )

        assertThrows<MissingSourceRecordException> {
            repository.saveTransactions(listOf(transaction))
        }
    }

    private fun validTransaction() = Transaction(
        financialTransactionId = UUID.randomUUID(),
        transactionReference = "PAY-${UUID.randomUUID()}",
        transactionStatus = TransactionStatus.UNMATCHED,
        shopRecordStatus = RecordTransactionStatus.PENDING,
        shopRecordAmount = 10_000L,
        shopRecordTransactionDate = LocalDate.of(2026, 11, 10),
        version = 1,
    )

    private fun transactionWithShopAndPPDates(
        reference: String,
        shopDate: LocalDate,
        ppDate: LocalDate,
    ) = Transaction(
        financialTransactionId = UUID.randomUUID(),
        transactionReference = reference,
        transactionStatus = TransactionStatus.MATCHED,
        shopRecordStatus = RecordTransactionStatus.COMPLETED,
        shopRecordAmount = 10_000L,
        shopRecordTransactionDate = shopDate,
        ppRecordStatus = RecordTransactionStatus.COMPLETED,
        ppRecordAmount = 10_000L,
        ppRecordTransactionDate = ppDate,
        version = 1,
    )

    private fun ppOnlyTransaction(reference: String, ppDate: LocalDate) = Transaction(
        financialTransactionId = UUID.randomUUID(),
        transactionReference = reference,
        transactionStatus = TransactionStatus.MISSING,
        ppRecordStatus = RecordTransactionStatus.PENDING,
        ppRecordAmount = 10_000L,
        ppRecordTransactionDate = ppDate,
        version = 1,
    )

}
