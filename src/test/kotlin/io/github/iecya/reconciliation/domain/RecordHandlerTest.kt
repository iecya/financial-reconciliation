package io.github.iecya.reconciliation.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.util.UUID

class RecordHandlerTest {
    private lateinit var transactionRepository: TransactionRepository
    private lateinit var financialTransactionRepository: FinancialTransactionRepository
    private lateinit var recordHandler: RecordHandler

    @BeforeEach
    fun setup() {
        transactionRepository = InMemoryRepository()
        financialTransactionRepository = FinancialTransactionRepository(transactionRepository)
        recordHandler = RecordHandler(financialTransactionRepository)
    }

    @Test
    fun `GIVEN a non-existing Financial Transaction, WHEN new SHOP Transaction Record is processed, THEN create new Financial Transaction`() {
        val transactionReference = "PAY-10001"
        val transactionRecordDate = LocalDate.now()
        val record = TransactionRecord(
            internalRecordId = UUID.randomUUID(),
            sourceReportId = UUID.randomUUID(),
            externalTransactionId = "SHOP-0001",
            transactionReference = transactionReference,
            transactionStatus = TransactionRecordStatus.PENDING,
            transactionDate = transactionRecordDate,
            transactionType = TransactionRecordType.PAYMENT,
            transactionAmount = 10_000L,
            transactionCurrency = TransactionCurrency.AUD,
        )

        recordHandler.handleRecord(record)

        val expectedTransaction = Transaction(
            financialTransactionId = UUID.randomUUID(),
            transactionReference = transactionReference,
            transactionStatus = TransactionStatus.PENDING,
            version = 1,
        )
        val actualTransaction = transactionRepository.loadTransaction(transactionReference)

        assertEquals(
            expectedTransaction.copy(financialTransactionId = actualTransaction.financialTransactionId),
            actualTransaction
        )
    }

    @Test
    fun `GIVEN a non-existing Financial Transaction, WHEN new PP Transaction Record is processed, THEN create new Financial Transaction`() {
        val transactionReference = "PAY-10001"
        val transactionRecordDate = LocalDate.now()
        val record = TransactionRecord(
            internalRecordId = UUID.randomUUID(),
            sourceReportId = UUID.randomUUID(),
            externalTransactionId = "EVT-80001",
            transactionReference = transactionReference,
            transactionStatus = TransactionRecordStatus.PENDING,
            transactionDate = transactionRecordDate,
            transactionType = TransactionRecordType.PAYMENT,
            transactionAmount = 10_000L,
            transactionCurrency = TransactionCurrency.AUD,
        )

        recordHandler.handleRecord(record)

        val expectedTransaction = Transaction(
            financialTransactionId = UUID.randomUUID(),
            transactionReference = transactionReference,
            transactionStatus = TransactionStatus.PENDING,
            version = 1,
        )
        val actualTransaction = transactionRepository.loadTransaction(transactionReference)

        assertEquals(
            expectedTransaction.copy(financialTransactionId = actualTransaction.financialTransactionId),
            actualTransaction
        )
    }
}