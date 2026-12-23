package io.github.iecya.reconciliation.adapters.outbound

import io.github.iecya.reconciliation.domain.RecordTransactionStatus
import io.github.iecya.reconciliation.domain.FinancialTransactionIdentityConflictException
import io.github.iecya.reconciliation.domain.Transaction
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

}
