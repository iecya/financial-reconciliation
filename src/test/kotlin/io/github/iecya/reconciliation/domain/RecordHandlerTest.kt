package io.github.iecya.reconciliation.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import org.junit.jupiter.params.provider.ValueSource
import java.util.UUID

class RecordHandlerTest {
    private lateinit var transactionRepository: InMemoryRepository
    private lateinit var financialTransactionRepository: FinancialTransactionRepository
    private lateinit var recordHandler: RecordHandler

    @BeforeEach
    fun setup() {
        transactionRepository = InMemoryRepository()
        financialTransactionRepository = FinancialTransactionRepository(transactionRepository)
        recordHandler = RecordHandler(financialTransactionRepository)
    }

    @ParameterizedTest
    @EnumSource(RecordTransactionStatus::class)
    fun `GIVEN a non-existing Financial Transaction, WHEN new SHOP Transaction Record is processed, THEN create new Financial Transaction`(recordTransactionStatus: RecordTransactionStatus) {
        val transactionReference = "PAY-10001"
        val recordAmount = 10_000L
        val record = TransactionRecord(
            source = RecordSource.SHOP,
            transactionReference = transactionReference,
            transactionStatus = recordTransactionStatus,
            transactionAmount = recordAmount,
            transactionCurrency = RecordCurrency.AUD,
        )

        recordHandler.handleRecord(record)

        val expectedTransaction = Transaction(
            financialTransactionId = UUID.randomUUID(),
            transactionReference = transactionReference,
            transactionStatus = TransactionStatus.UNMATCHED,
            shopRecordStatus = recordTransactionStatus,
            shopRecordAmount = recordAmount,
            version = 1,
        )
        val actualTransaction = transactionRepository.loadTransaction(transactionReference)

        assertEquals(
            expectedTransaction.copy(financialTransactionId = actualTransaction.financialTransactionId),
            actualTransaction
        )
    }

    @ParameterizedTest
    @EnumSource(RecordTransactionStatus::class)
    fun `GIVEN a non-existing Financial Transaction, WHEN new PP Transaction Record is processed, THEN create new Financial Transaction`(recordTransactionStatus: RecordTransactionStatus) {
        val transactionReference = "PAY-10001"
        val recordAmount = 10_000L
        val record = TransactionRecord(
            source = RecordSource.PP,
            transactionReference = transactionReference,
            transactionStatus = recordTransactionStatus,
            transactionAmount = recordAmount,
            transactionCurrency = RecordCurrency.AUD,
        )

        recordHandler.handleRecord(record)

        val expectedTransaction = Transaction(
            financialTransactionId = UUID.randomUUID(),
            transactionReference = transactionReference,
            transactionStatus = TransactionStatus.MISSING,
            ppRecordStatus = recordTransactionStatus,
            ppRecordAmount = recordAmount,
            version = 1,
        )
        val actualTransaction = transactionRepository.loadTransaction(transactionReference)

        assertEquals(
            expectedTransaction.copy(financialTransactionId = actualTransaction.financialTransactionId),
            actualTransaction
        )
    }

    @Test
    fun `GIVEN an existing Financial Transaction with a SHOP record of status PENDING, WHEN processing a matching PP record of status PENDING, THEN reconcile the existing transaction from UNMATCHED to PENDING`() {
        val transactionReference = "PAY-10001"
        val transactionId = UUID.randomUUID()
        val transactionAmount = 10_000L
        val existingTransaction = Transaction(
            financialTransactionId = transactionId,
            transactionReference = transactionReference,
            transactionStatus = TransactionStatus.UNMATCHED,
            shopRecordStatus = RecordTransactionStatus.PENDING,
            shopRecordAmount = transactionAmount,
            version = 1,
        )
        val ppPendingRecord = TransactionRecord(
            source = RecordSource.PP,
            transactionReference = transactionReference,
            transactionStatus = RecordTransactionStatus.PENDING,
            transactionAmount = transactionAmount,
            transactionCurrency = RecordCurrency.AUD,
        )
        val expectedTransaction = Transaction(
            financialTransactionId = transactionId,
            transactionReference = transactionReference,
            transactionStatus = TransactionStatus.PENDING,
            shopRecordStatus = RecordTransactionStatus.PENDING,
            shopRecordAmount = transactionAmount,
            ppRecordStatus = RecordTransactionStatus.PENDING,
            ppRecordAmount = transactionAmount,
            version = 2,
        )

        transactionRepository.injectTransaction(existingTransaction)
        recordHandler.handleRecord(ppPendingRecord)

        val actualTransaction = transactionRepository.loadTransaction(transactionReference)

        assertEquals(expectedTransaction, actualTransaction)
    }

    @Test
    fun `GIVEN an existing Financial Transaction with a SHOP record of status COMPLETED, WHEN processing a matching PP record of status PENDING, THEN reconcile the existing transaction from UNMATCHED to PENDING`() {
        val transactionReference = "PAY-10001"
        val transactionId = UUID.randomUUID()
        val transactionAmount = 10_000L
        val existingTransaction = Transaction(
            financialTransactionId = transactionId,
            transactionReference = transactionReference,
            transactionStatus = TransactionStatus.UNMATCHED,
            shopRecordStatus = RecordTransactionStatus.COMPLETED,
            shopRecordAmount = transactionAmount,
            version = 1,
        )
        val ppPendingRecord = TransactionRecord(
            source = RecordSource.PP,
            transactionReference = transactionReference,
            transactionStatus = RecordTransactionStatus.PENDING,
            transactionAmount = transactionAmount,
            transactionCurrency = RecordCurrency.AUD,
        )
        val expectedTransaction = Transaction(
            financialTransactionId = transactionId,
            transactionReference = transactionReference,
            transactionStatus = TransactionStatus.PENDING,
            shopRecordStatus = RecordTransactionStatus.COMPLETED,
            shopRecordAmount = transactionAmount,
            ppRecordStatus = RecordTransactionStatus.PENDING,
            ppRecordAmount = transactionAmount,
            version = 2,
        )

        transactionRepository.injectTransaction(existingTransaction)
        recordHandler.handleRecord(ppPendingRecord)

        val actualTransaction = transactionRepository.loadTransaction(transactionReference)

        assertEquals(expectedTransaction, actualTransaction)
    }

    @Test
    fun `GIVEN an existing Financial Transaction with a SHOP record of status PENDING, WHEN processing a matching PP record of status COMPLETED, THEN reconcile the existing transaction from UNMATCHED to PENDING`() {
        val transactionReference = "PAY-10001"
        val transactionId = UUID.randomUUID()
        val transactionAmount = 10_000L
        val existingTransaction = Transaction(
            financialTransactionId = transactionId,
            transactionReference = transactionReference,
            transactionStatus = TransactionStatus.UNMATCHED,
            shopRecordStatus = RecordTransactionStatus.PENDING,
            shopRecordAmount = transactionAmount,
            version = 1,
        )
        val ppPendingRecord = TransactionRecord(
            source = RecordSource.PP,
            transactionReference = transactionReference,
            transactionStatus = RecordTransactionStatus.COMPLETED,
            transactionAmount = transactionAmount,
            transactionCurrency = RecordCurrency.AUD,
        )
        val expectedTransaction = Transaction(
            financialTransactionId = transactionId,
            transactionReference = transactionReference,
            transactionStatus = TransactionStatus.PENDING,
            shopRecordStatus = RecordTransactionStatus.PENDING,
            shopRecordAmount = transactionAmount,
            ppRecordStatus = RecordTransactionStatus.COMPLETED,
            ppRecordAmount = transactionAmount,
            version = 2,
        )

        transactionRepository.injectTransaction(existingTransaction)
        recordHandler.handleRecord(ppPendingRecord)

        val actualTransaction = transactionRepository.loadTransaction(transactionReference)

        assertEquals(expectedTransaction, actualTransaction)
    }

    @Test
    fun `GIVEN an existing Financial Transaction with a SHOP record, WHEN processing a matching PP record, THEN reconcile the existing transaction as MATCHED`() {
        val transactionReference = "PAY-10001"
        val transactionId = UUID.randomUUID()
        val transactionAmount = 10_000L
        val existingTransaction = Transaction(
            financialTransactionId = transactionId,
            transactionReference = transactionReference,
            transactionStatus = TransactionStatus.UNMATCHED,
            shopRecordStatus = RecordTransactionStatus.COMPLETED,
            shopRecordAmount = transactionAmount,
            version = 1
        )
        val ppRecord = TransactionRecord(
            source = RecordSource.PP,
            transactionReference = transactionReference,
            transactionStatus = RecordTransactionStatus.COMPLETED,
            transactionAmount = transactionAmount,
            transactionCurrency = RecordCurrency.AUD,
        )
        val expectedTransaction = Transaction(
            financialTransactionId = transactionId,
            transactionReference = transactionReference,
            transactionStatus = TransactionStatus.MATCHED,
            shopRecordStatus = RecordTransactionStatus.COMPLETED,
            shopRecordAmount = transactionAmount,
            ppRecordStatus = RecordTransactionStatus.COMPLETED,
            ppRecordAmount = transactionAmount,
            version = 2,
        )

        transactionRepository.injectTransaction(existingTransaction)
        recordHandler.handleRecord(ppRecord)

        val actualTransaction = transactionRepository.loadTransaction(transactionReference)
        assertEquals(
            expectedTransaction,
            actualTransaction
        )

    }

    @Test
    fun `GIVEN an existing Financial Transaction with a PP record, WHEN processing a matching SHOP record, THEN reconcile the existing transaction as MATCHED`() {
        val transactionReference = "PAY-10001"
        val transactionId = UUID.randomUUID()
        val transactionAmount = 10_000L
        val existingTransaction = Transaction(
            financialTransactionId = transactionId,
            transactionReference = transactionReference,
            transactionStatus = TransactionStatus.MISSING,
            ppRecordStatus = RecordTransactionStatus.COMPLETED,
            ppRecordAmount = transactionAmount,
            version = 1
        )
        val shopRecord = TransactionRecord(
            source = RecordSource.SHOP,
            transactionReference = transactionReference,
            transactionStatus = RecordTransactionStatus.COMPLETED,
            transactionAmount = transactionAmount,
            transactionCurrency = RecordCurrency.AUD,
        )
        val expectedTransaction = Transaction(
            financialTransactionId = transactionId,
            transactionReference = transactionReference,
            transactionStatus = TransactionStatus.MATCHED,
            shopRecordStatus = RecordTransactionStatus.COMPLETED,
            shopRecordAmount = transactionAmount,
            ppRecordStatus = RecordTransactionStatus.COMPLETED,
            ppRecordAmount = transactionAmount,
            version = 2,
        )

        transactionRepository.injectTransaction(existingTransaction)
        recordHandler.handleRecord(shopRecord)

        val actualTransaction = transactionRepository.loadTransaction(transactionReference)
        assertEquals(
            expectedTransaction,
            actualTransaction
        )

    }
}