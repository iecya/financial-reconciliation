package io.github.iecya.reconciliation.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.EnumSource
import org.junit.jupiter.params.provider.MethodSource
import java.time.LocalDate
import java.util.UUID

class RecordHandlerTest {
    private lateinit var transactionRepository: InMemoryRepository
    private lateinit var financialTransactionRepository: FinancialTransactionRepository
    private lateinit var recordHandler: RecordHandler

    companion object {
        @JvmStatic
        fun pendingStatusCases() = listOf(
            Arguments.of(RecordTransactionStatus.PENDING, RecordTransactionStatus.PENDING),
            Arguments.of(RecordTransactionStatus.COMPLETED, RecordTransactionStatus.PENDING),
            Arguments.of(RecordTransactionStatus.PENDING, RecordTransactionStatus.COMPLETED),
        )

        @JvmStatic
        fun mismatchedStatusCases() = listOf(
            Arguments.of(RecordTransactionStatus.PENDING, RecordTransactionStatus.PENDING),
            Arguments.of(RecordTransactionStatus.COMPLETED, RecordTransactionStatus.PENDING),
            Arguments.of(RecordTransactionStatus.PENDING, RecordTransactionStatus.COMPLETED),
            Arguments.of(RecordTransactionStatus.COMPLETED, RecordTransactionStatus.COMPLETED),
        )

        @JvmStatic
        fun identicalObservationCases() = listOf(
            Arguments.of(RecordSource.SHOP, RecordTransactionStatus.PENDING),
            Arguments.of(RecordSource.SHOP, RecordTransactionStatus.COMPLETED),
            Arguments.of(RecordSource.PP, RecordTransactionStatus.PENDING),
            Arguments.of(RecordSource.PP, RecordTransactionStatus.COMPLETED),
        )
    }

    private fun assertStoredTransactionEquals(expected: Transaction, idIsGenerated: Boolean = false) {
        val actual = transactionRepository.loadTransaction(expected.transactionReference)
        val expectedWithId = if (idIsGenerated) {
            expected.copy(financialTransactionId = actual.financialTransactionId)
        } else {
            expected
        }
        assertEquals(expectedWithId, actual)
    }

    @BeforeEach
    fun setup() {
        transactionRepository = InMemoryRepository()
        financialTransactionRepository = FinancialTransactionRepository(transactionRepository)
        recordHandler = RecordHandler(financialTransactionRepository)
    }

    @ParameterizedTest
    @EnumSource(RecordTransactionStatus::class)
    fun `GIVEN a non-existing Financial Transaction, WHEN new SHOP Transaction Record is processed, THEN create new Financial Transaction`(recordTransactionStatus: RecordTransactionStatus) {
        val transactionDate = LocalDate.of(2026, 11, 25)
        val transactionReference = "PAY-10001"
        val recordAmount = 10_000L
        val record = TransactionRecord(
            source = RecordSource.SHOP,
            transactionReference = transactionReference,
            transactionStatus = recordTransactionStatus,
            transactionAmount = recordAmount,
            transactionCurrency = RecordCurrency.AUD,
            transactionDate = transactionDate,
        )

        recordHandler.handleRecord(record)

        val expectedTransaction = Transaction(
            financialTransactionId = UUID.randomUUID(),
            transactionReference = transactionReference,
            transactionStatus = TransactionStatus.UNMATCHED,
            shopRecordStatus = recordTransactionStatus,
            shopRecordAmount = recordAmount,
            shopRecordTransactionDate = transactionDate,
            version = 1,
        )
        assertStoredTransactionEquals(expectedTransaction, idIsGenerated = true)
    }

    @ParameterizedTest
    @EnumSource(RecordTransactionStatus::class)
    fun `GIVEN a non-existing Financial Transaction, WHEN new PP Transaction Record is processed, THEN create new Financial Transaction`(recordTransactionStatus: RecordTransactionStatus) {
        val ppTransactionDate = LocalDate.of(2026, 11, 27)
        val transactionReference = "PAY-10001"
        val recordAmount = 10_000L
        val record = TransactionRecord(
            source = RecordSource.PP,
            transactionReference = transactionReference,
            transactionStatus = recordTransactionStatus,
            transactionAmount = recordAmount,
            transactionCurrency = RecordCurrency.AUD,
            transactionDate = ppTransactionDate,
        )

        recordHandler.handleRecord(record)

        val expectedTransaction = Transaction(
            financialTransactionId = UUID.randomUUID(),
            transactionReference = transactionReference,
            transactionStatus = TransactionStatus.MISSING,
            ppRecordStatus = recordTransactionStatus,
            ppRecordAmount = recordAmount,
            ppRecordTransactionDate = ppTransactionDate,
            version = 1,
        )
        assertStoredTransactionEquals(expectedTransaction, idIsGenerated = true)
    }

    @ParameterizedTest(name = "{displayName} [SHOP status: {0}, PP status: {1}]")
    @MethodSource("pendingStatusCases")
    fun `GIVEN an existing Financial Transaction has a SHOP record, WHEN a matching PP record arrives AND at least one record has transaction status PENDING, THEN reconcile the transaction as PENDING`(
        shopStatus: RecordTransactionStatus,
        ppStatus: RecordTransactionStatus,
    ) {
        val shopTransactionDate = LocalDate.of(2026, 11, 25)
        val ppTransactionDate = LocalDate.of(2026, 11, 27)
        val transactionReference = "PAY-10001"
        val transactionId = UUID.randomUUID()
        val transactionAmount = 10_000L
        val existingTransaction = Transaction(
            financialTransactionId = transactionId,
            transactionReference = transactionReference,
            transactionStatus = TransactionStatus.UNMATCHED,
            shopRecordStatus = shopStatus,
            shopRecordAmount = transactionAmount,
            shopRecordTransactionDate = shopTransactionDate,
            version = 1,
        )
        val ppRecord = TransactionRecord(
            source = RecordSource.PP,
            transactionReference = transactionReference,
            transactionStatus = ppStatus,
            transactionAmount = transactionAmount,
            transactionCurrency = RecordCurrency.AUD,
            transactionDate = ppTransactionDate,
        )
        val expectedTransaction = Transaction(
            financialTransactionId = transactionId,
            transactionReference = transactionReference,
            transactionStatus = TransactionStatus.PENDING,
            shopRecordStatus = shopStatus,
            shopRecordAmount = transactionAmount,
            ppRecordStatus = ppStatus,
            ppRecordAmount = transactionAmount,
            shopRecordTransactionDate = shopTransactionDate,
            ppRecordTransactionDate = ppTransactionDate,
            version = 2,
        )

        transactionRepository.injectTransaction(existingTransaction)
        recordHandler.handleRecord(ppRecord)

        assertStoredTransactionEquals(expectedTransaction)
    }

    @Test
    fun `GIVEN an existing Financial Transaction with a SHOP record, WHEN processing a matching PP record, THEN reconcile the existing transaction as MATCHED`() {
        val shopTransactionDate = LocalDate.of(2026, 11, 25)
        val ppTransactionDate = LocalDate.of(2026, 11, 27)
        val transactionReference = "PAY-10001"
        val transactionId = UUID.randomUUID()
        val transactionAmount = 10_000L
        val existingTransaction = Transaction(
            financialTransactionId = transactionId,
            transactionReference = transactionReference,
            transactionStatus = TransactionStatus.UNMATCHED,
            shopRecordStatus = RecordTransactionStatus.COMPLETED,
            shopRecordAmount = transactionAmount,
            shopRecordTransactionDate = shopTransactionDate,
            version = 1
        )
        val ppRecord = TransactionRecord(
            source = RecordSource.PP,
            transactionReference = transactionReference,
            transactionStatus = RecordTransactionStatus.COMPLETED,
            transactionAmount = transactionAmount,
            transactionCurrency = RecordCurrency.AUD,
            transactionDate = ppTransactionDate,
        )
        val expectedTransaction = Transaction(
            financialTransactionId = transactionId,
            transactionReference = transactionReference,
            transactionStatus = TransactionStatus.MATCHED,
            shopRecordStatus = RecordTransactionStatus.COMPLETED,
            shopRecordAmount = transactionAmount,
            ppRecordStatus = RecordTransactionStatus.COMPLETED,
            ppRecordAmount = transactionAmount,
            shopRecordTransactionDate = shopTransactionDate,
            ppRecordTransactionDate = ppTransactionDate,
            version = 2,
        )

        transactionRepository.injectTransaction(existingTransaction)
        recordHandler.handleRecord(ppRecord)

        assertStoredTransactionEquals(expectedTransaction)

    }

    @Test
    fun `GIVEN an existing Financial Transaction with a PP record, WHEN processing a matching SHOP record, THEN reconcile the existing transaction as MATCHED`() {
        val shopTransactionDate = LocalDate.of(2026, 11, 25)
        val ppTransactionDate = LocalDate.of(2026, 11, 27)
        val transactionReference = "PAY-10001"
        val transactionId = UUID.randomUUID()
        val transactionAmount = 10_000L
        val existingTransaction = Transaction(
            financialTransactionId = transactionId,
            transactionReference = transactionReference,
            transactionStatus = TransactionStatus.MISSING,
            ppRecordStatus = RecordTransactionStatus.COMPLETED,
            ppRecordAmount = transactionAmount,
            ppRecordTransactionDate = ppTransactionDate,
            version = 1
        )
        val shopRecord = TransactionRecord(
            source = RecordSource.SHOP,
            transactionReference = transactionReference,
            transactionStatus = RecordTransactionStatus.COMPLETED,
            transactionAmount = transactionAmount,
            transactionCurrency = RecordCurrency.AUD,
            transactionDate = shopTransactionDate,
        )
        val expectedTransaction = Transaction(
            financialTransactionId = transactionId,
            transactionReference = transactionReference,
            transactionStatus = TransactionStatus.MATCHED,
            shopRecordStatus = RecordTransactionStatus.COMPLETED,
            shopRecordAmount = transactionAmount,
            ppRecordStatus = RecordTransactionStatus.COMPLETED,
            ppRecordAmount = transactionAmount,
            shopRecordTransactionDate = shopTransactionDate,
            ppRecordTransactionDate = ppTransactionDate,
            version = 2,
        )

        transactionRepository.injectTransaction(existingTransaction)
        recordHandler.handleRecord(shopRecord)

        assertStoredTransactionEquals(expectedTransaction)

    }

    @ParameterizedTest(name = "{displayName} [SHOP status: {0}, PP status: {1}]")
    @MethodSource("mismatchedStatusCases")
    fun `GIVEN an existing Financial Transaction has a SHOP record, WHEN a PP record with a different amount arrives, THEN reconcile the transaction as MISMATCHED`(
        shopStatus: RecordTransactionStatus,
        ppStatus: RecordTransactionStatus,
    ) {
        val shopTransactionDate = LocalDate.of(2026, 11, 25)
        val ppTransactionDate = LocalDate.of(2026, 11, 27)
        val transactionReference = "PAY-10001"
        val transactionId = UUID.randomUUID()
        val shopRecordAmount = 10_000L
        val ppRecordAmount = 11_000L
        val existingTransaction = Transaction(
            financialTransactionId = transactionId,
            transactionReference = transactionReference,
            transactionStatus = TransactionStatus.UNMATCHED,
            shopRecordStatus = shopStatus,
            shopRecordAmount = shopRecordAmount,
            shopRecordTransactionDate = shopTransactionDate,
            version = 1,
        )
        val ppRecord = TransactionRecord(
            source = RecordSource.PP,
            transactionReference = transactionReference,
            transactionStatus = ppStatus,
            transactionAmount = ppRecordAmount,
            transactionCurrency = RecordCurrency.AUD,
            transactionDate = ppTransactionDate,
        )
        val expectedTransaction = Transaction(
            financialTransactionId = transactionId,
            transactionReference = transactionReference,
            transactionStatus = TransactionStatus.MISMATCHED,
            shopRecordStatus = shopStatus,
            shopRecordAmount = shopRecordAmount,
            ppRecordStatus = ppStatus,
            ppRecordAmount = ppRecordAmount,
            shopRecordTransactionDate = shopTransactionDate,
            ppRecordTransactionDate = ppTransactionDate,
            version = 2,
        )

        transactionRepository.injectTransaction(existingTransaction)
        recordHandler.handleRecord(ppRecord)

        assertStoredTransactionEquals(expectedTransaction)

    }

    @Test
    fun `GIVEN an existing Financial Transaction with a COMPLETED SHOP record AND a PENDING PP record, WHEN processing a matching COMPLETED PP record of the same amount, THEN reconcile the existing transaction as MATCHED`() {
        val shopTransactionDate = LocalDate.of(2026, 11, 25)
        val ppTransactionDate = LocalDate.of(2026, 11, 27)
        val transactionReference = "PAY-10001"
        val transactionId = UUID.randomUUID()
        val transactionAmount = 10_000L
        val existingTransaction = Transaction(
            financialTransactionId = transactionId,
            transactionReference = transactionReference,
            transactionStatus = TransactionStatus.PENDING,
            shopRecordStatus = RecordTransactionStatus.COMPLETED,
            shopRecordAmount = transactionAmount,
            ppRecordStatus = RecordTransactionStatus.PENDING,
            ppRecordAmount = transactionAmount,
            shopRecordTransactionDate = shopTransactionDate,
            ppRecordTransactionDate = ppTransactionDate,
            version = 2
        )
        val ppRecord = TransactionRecord(
            source = RecordSource.PP,
            transactionReference = transactionReference,
            transactionStatus = RecordTransactionStatus.COMPLETED,
            transactionAmount = transactionAmount,
            transactionCurrency = RecordCurrency.AUD,
            transactionDate = ppTransactionDate,
        )
        val expectedTransaction = Transaction(
            financialTransactionId = transactionId,
            transactionReference = transactionReference,
            transactionStatus = TransactionStatus.MATCHED,
            shopRecordStatus = RecordTransactionStatus.COMPLETED,
            shopRecordAmount = transactionAmount,
            ppRecordStatus = RecordTransactionStatus.COMPLETED,
            ppRecordAmount = transactionAmount,
            shopRecordTransactionDate = shopTransactionDate,
            ppRecordTransactionDate = ppTransactionDate,
            version = 3,
        )

        transactionRepository.injectTransaction(existingTransaction)
        recordHandler.handleRecord(ppRecord)

        val previousTransactionVersion = transactionRepository.loadTransactionVersion(transactionReference, 2)
        assertStoredTransactionEquals(expectedTransaction)
        assertEquals(existingTransaction, previousTransactionVersion)
    }

    @Test
    fun `GIVEN an existing Financial Transaction with a COMPLETED SHOP record of amount 10000c AND a PENDING PP record of amount 10000c, WHEN processing a COMPLETED PP record with the same reference and amount 11000c, THEN reconcile the existing transaction as MISMATCHED`() {
        val shopTransactionDate = LocalDate.of(2026, 11, 25)
        val ppTransactionDate = LocalDate.of(2026, 11, 27)
        val transactionReference = "PAY-10001"
        val transactionId = UUID.randomUUID()
        val transactionAmount = 10_000L
        val mismatchAmount = 11_000L
        val existingTransaction = Transaction(
            financialTransactionId = transactionId,
            transactionReference = transactionReference,
            transactionStatus = TransactionStatus.PENDING,
            shopRecordStatus = RecordTransactionStatus.COMPLETED,
            shopRecordAmount = transactionAmount,
            ppRecordStatus = RecordTransactionStatus.PENDING,
            ppRecordAmount = transactionAmount,
            shopRecordTransactionDate = shopTransactionDate,
            ppRecordTransactionDate = ppTransactionDate,
            version = 2
        )
        val ppRecord = TransactionRecord(
            source = RecordSource.PP,
            transactionReference = transactionReference,
            transactionStatus = RecordTransactionStatus.COMPLETED,
            transactionAmount = mismatchAmount,
            transactionCurrency = RecordCurrency.AUD,
            transactionDate = ppTransactionDate,
        )
        val expectedTransaction = Transaction(
            financialTransactionId = transactionId,
            transactionReference = transactionReference,
            transactionStatus = TransactionStatus.MISMATCHED,
            shopRecordStatus = RecordTransactionStatus.COMPLETED,
            shopRecordAmount = transactionAmount,
            ppRecordStatus = RecordTransactionStatus.COMPLETED,
            ppRecordAmount = mismatchAmount,
            shopRecordTransactionDate = shopTransactionDate,
            ppRecordTransactionDate = ppTransactionDate,
            version = 3,
        )

        transactionRepository.injectTransaction(existingTransaction)
        recordHandler.handleRecord(ppRecord)

        val previousTransactionVersion = transactionRepository.loadTransactionVersion(transactionReference, 2)
        assertStoredTransactionEquals(expectedTransaction)
        assertEquals(existingTransaction, previousTransactionVersion)
    }

    @Test
    fun `GIVEN an existing Financial Transaction with a MATCHED status, WHEN processing a COMPLETED PP record with the same reference and a different amount, THEN reconcile the existing transaction as MISMATCHED`() {
        val shopTransactionDate = LocalDate.of(2026, 11, 25)
        val ppTransactionDate = LocalDate.of(2026, 11, 27)
        val transactionReference = "PAY-10001"
        val transactionId = UUID.randomUUID()
        val transactionAmount = 10_000L
        val mismatchAmount = 11_000L
        val existingTransaction = Transaction(
            financialTransactionId = transactionId,
            transactionReference = transactionReference,
            transactionStatus = TransactionStatus.MATCHED,
            shopRecordStatus = RecordTransactionStatus.COMPLETED,
            shopRecordAmount = transactionAmount,
            ppRecordStatus = RecordTransactionStatus.COMPLETED,
            ppRecordAmount = transactionAmount,
            shopRecordTransactionDate = shopTransactionDate,
            ppRecordTransactionDate = ppTransactionDate,
            version = 2
        )
        val ppRecord = TransactionRecord(
            source = RecordSource.PP,
            transactionReference = transactionReference,
            transactionStatus = RecordTransactionStatus.COMPLETED,
            transactionAmount = mismatchAmount,
            transactionCurrency = RecordCurrency.AUD,
            transactionDate = ppTransactionDate,
        )
        val expectedTransaction = Transaction(
            financialTransactionId = transactionId,
            transactionReference = transactionReference,
            transactionStatus = TransactionStatus.MISMATCHED,
            shopRecordStatus = RecordTransactionStatus.COMPLETED,
            shopRecordAmount = transactionAmount,
            ppRecordStatus = RecordTransactionStatus.COMPLETED,
            ppRecordAmount = mismatchAmount,
            shopRecordTransactionDate = shopTransactionDate,
            ppRecordTransactionDate = ppTransactionDate,
            version = 3,
        )

        transactionRepository.injectTransaction(existingTransaction)
        recordHandler.handleRecord(ppRecord)

        val previousTransactionVersion = transactionRepository.loadTransactionVersion(transactionReference, 2)
        assertStoredTransactionEquals(expectedTransaction)
        assertEquals(existingTransaction, previousTransactionVersion)
    }

    @Test
    fun `GIVEN an existing Financial Transaction with a MISMATCHED status, WHEN processing a matching COMPLETED PP record of the same SHOP record amount, THEN reconcile the existing transaction as MATCHED`() {
        val shopTransactionDate = LocalDate.of(2026, 11, 25)
        val ppTransactionDate = LocalDate.of(2026, 11, 27)
        val transactionReference = "PAY-10001"
        val transactionId = UUID.randomUUID()
        val transactionAmount = 10_000L
        val mismatchAmount = 11_000L
        val existingTransaction = Transaction(
            financialTransactionId = transactionId,
            transactionReference = transactionReference,
            transactionStatus = TransactionStatus.MISMATCHED,
            shopRecordStatus = RecordTransactionStatus.COMPLETED,
            shopRecordAmount = transactionAmount,
            ppRecordStatus = RecordTransactionStatus.COMPLETED,
            ppRecordAmount = mismatchAmount,
            shopRecordTransactionDate = shopTransactionDate,
            ppRecordTransactionDate = ppTransactionDate,
            version = 2
        )
        val ppRecord = TransactionRecord(
            source = RecordSource.PP,
            transactionReference = transactionReference,
            transactionStatus = RecordTransactionStatus.COMPLETED,
            transactionAmount = transactionAmount,
            transactionCurrency = RecordCurrency.AUD,
            transactionDate = ppTransactionDate,
        )
        val expectedTransaction = Transaction(
            financialTransactionId = transactionId,
            transactionReference = transactionReference,
            transactionStatus = TransactionStatus.MATCHED,
            shopRecordStatus = RecordTransactionStatus.COMPLETED,
            shopRecordAmount = transactionAmount,
            ppRecordStatus = RecordTransactionStatus.COMPLETED,
            ppRecordAmount = transactionAmount,
            shopRecordTransactionDate = shopTransactionDate,
            ppRecordTransactionDate = ppTransactionDate,
            version = 3,
        )

        transactionRepository.injectTransaction(existingTransaction)
        recordHandler.handleRecord(ppRecord)

        val previousTransactionVersion = transactionRepository.loadTransactionVersion(transactionReference, 2)
        assertStoredTransactionEquals(expectedTransaction)
        assertEquals(existingTransaction, previousTransactionVersion)
    }

    @ParameterizedTest
    @EnumSource(RecordSource::class)
    fun `GIVEN an existing Financial Transaction with a MATCHED status, WHEN processing a matching PENDING record of the amount, THEN the existing transaction remains unchanged and no new version is created`(source: RecordSource) {
        val shopTransactionDate = LocalDate.of(2026, 11, 25)
        val ppTransactionDate = LocalDate.of(2026, 11, 27)
        val transactionReference = "PAY-10001"
        val transactionId = UUID.randomUUID()
        val transactionAmount = 10_000L
        val existingTransaction = Transaction(
            financialTransactionId = transactionId,
            transactionReference = transactionReference,
            transactionStatus = TransactionStatus.MATCHED,
            shopRecordStatus = RecordTransactionStatus.COMPLETED,
            shopRecordAmount = transactionAmount,
            ppRecordStatus = RecordTransactionStatus.COMPLETED,
            ppRecordAmount = transactionAmount,
            shopRecordTransactionDate = shopTransactionDate,
            ppRecordTransactionDate = ppTransactionDate,
            version = 2
        )
        val newPendingRecord = TransactionRecord(
            source = source,
            transactionReference = transactionReference,
            transactionStatus = RecordTransactionStatus.PENDING,
            transactionAmount = transactionAmount,
            transactionCurrency = RecordCurrency.AUD,
            transactionDate = if (source == RecordSource.SHOP) shopTransactionDate else ppTransactionDate,
        )

        transactionRepository.injectTransaction(existingTransaction)
        recordHandler.handleRecord(newPendingRecord)

        val previousTransactionVersion = transactionRepository.loadTransactionVersion(transactionReference, 2)
        assertStoredTransactionEquals(existingTransaction)
        assertEquals(existingTransaction, previousTransactionVersion)
    }

    @ParameterizedTest
    @MethodSource("identicalObservationCases")
    fun `GIVEN an existing Financial Transaction containing a SHOP or PP observation, WHEN another valid observation from the same source has identical status, amount and transaction date, THEN the financial transaction remains unchanged and no new version is created`(
        source: RecordSource,
        recordStatus: RecordTransactionStatus,
    ) {
        val transactionDate = LocalDate.of(2026, 11, 25)
        val transactionReference = "PAY-10001"
        val transactionId = UUID.randomUUID()
        val transactionAmount = 10_000L
        val existingTransaction = Transaction(
            financialTransactionId = transactionId,
            transactionReference = transactionReference,
            transactionStatus = if (source == RecordSource.SHOP) TransactionStatus.UNMATCHED else TransactionStatus.MISSING,
            shopRecordStatus = if (source == RecordSource.SHOP) recordStatus else null,
            shopRecordAmount = if (source == RecordSource.SHOP) transactionAmount else null,
            shopRecordTransactionDate = if (source == RecordSource.SHOP) transactionDate else null,
            ppRecordStatus = if (source == RecordSource.PP) recordStatus else null,
            ppRecordAmount = if (source == RecordSource.PP) transactionAmount else null,
            ppRecordTransactionDate = if (source == RecordSource.PP) transactionDate else null,
            version = 1,
        )
        val repeatedObservation = TransactionRecord(
            source = source,
            transactionReference = transactionReference,
            transactionStatus = recordStatus,
            transactionAmount = transactionAmount,
            transactionCurrency = RecordCurrency.AUD,
            transactionDate = transactionDate,
        )

        transactionRepository.injectTransaction(existingTransaction)
        recordHandler.handleRecord(repeatedObservation)

        assertStoredTransactionEquals(existingTransaction)
    }

    @ParameterizedTest
    @EnumSource(RecordSource::class)
    fun `GIVEN a financial transaction whose source observation changed from one completed amount to a different completed amount, WHEN a new completed observation restores the original amount, THEN it is processed as a financial correction and a new version is created even though the observation matches a historical version`(source: RecordSource) {
        val transactionDate = LocalDate.of(2026, 11, 25)
        val transactionReference = "PAY-10001"
        val transactionId = UUID.randomUUID()
        val originalAmount = 10_000L
        val changedAmount = 11_000L
        val originalTransaction = Transaction(
            financialTransactionId = transactionId,
            transactionReference = transactionReference,
            transactionStatus = if (source == RecordSource.SHOP) TransactionStatus.UNMATCHED else TransactionStatus.MISSING,
            shopRecordStatus = if (source == RecordSource.SHOP) RecordTransactionStatus.COMPLETED else null,
            shopRecordAmount = if (source == RecordSource.SHOP) originalAmount else null,
            shopRecordTransactionDate = if (source == RecordSource.SHOP) transactionDate else null,
            ppRecordStatus = if (source == RecordSource.PP) RecordTransactionStatus.COMPLETED else null,
            ppRecordAmount = if (source == RecordSource.PP) originalAmount else null,
            ppRecordTransactionDate = if (source == RecordSource.PP) transactionDate else null,
            version = 1,
        )
        val changedAmountObservation = TransactionRecord(
            source = source,
            transactionReference = transactionReference,
            transactionStatus = RecordTransactionStatus.COMPLETED,
            transactionAmount = changedAmount,
            transactionCurrency = RecordCurrency.AUD,
            transactionDate = transactionDate,
        )
        val restoredAmountObservation = changedAmountObservation.copy(transactionAmount = originalAmount)
        val changedTransaction = originalTransaction.copy(
            shopRecordAmount = if (source == RecordSource.SHOP) changedAmount else null,
            ppRecordAmount = if (source == RecordSource.PP) changedAmount else null,
            version = 2,
        )
        val restoredTransaction = originalTransaction.copy(version = 3)

        transactionRepository.injectTransaction(originalTransaction)
        recordHandler.handleRecord(changedAmountObservation)
        recordHandler.handleRecord(restoredAmountObservation)

        assertStoredTransactionEquals(restoredTransaction)
        assertEquals(originalTransaction, transactionRepository.loadTransactionVersion(transactionReference, 1))
        assertEquals(changedTransaction, transactionRepository.loadTransactionVersion(transactionReference, 2))
    }

    @ParameterizedTest
    @EnumSource(RecordSource::class)
    fun `GIVEN an existing financial transaction, WHEN an accepted observation changes its source transaction date without changing the aggregate reconciliation status, THEN a new version is created with the updated source data`(source: RecordSource) {
        val shopTransactionDate = LocalDate.of(2026, 11, 25)
        val ppTransactionDate = LocalDate.of(2026, 11, 27)
        val updatedTransactionDate = LocalDate.of(2026, 11, 28)
        val transactionReference = "PAY-10001"
        val transactionId = UUID.randomUUID()
        val transactionAmount = 10_000L
        val existingTransaction = Transaction(
            financialTransactionId = transactionId,
            transactionReference = transactionReference,
            transactionStatus = TransactionStatus.MATCHED,
            shopRecordStatus = RecordTransactionStatus.COMPLETED,
            shopRecordAmount = transactionAmount,
            shopRecordTransactionDate = shopTransactionDate,
            ppRecordStatus = RecordTransactionStatus.COMPLETED,
            ppRecordAmount = transactionAmount,
            ppRecordTransactionDate = ppTransactionDate,
            version = 1,
        )
        val observationWithUpdatedDate = TransactionRecord(
            source = source,
            transactionReference = transactionReference,
            transactionStatus = RecordTransactionStatus.COMPLETED,
            transactionAmount = transactionAmount,
            transactionCurrency = RecordCurrency.AUD,
            transactionDate = updatedTransactionDate,
        )
        val expectedTransaction = existingTransaction.copy(
            shopRecordTransactionDate = if (source == RecordSource.SHOP) updatedTransactionDate else shopTransactionDate,
            ppRecordTransactionDate = if (source == RecordSource.PP) updatedTransactionDate else ppTransactionDate,
            version = 2,
        )

        transactionRepository.injectTransaction(existingTransaction)
        recordHandler.handleRecord(observationWithUpdatedDate)

        assertStoredTransactionEquals(expectedTransaction)
        assertEquals(existingTransaction, transactionRepository.loadTransactionVersion(transactionReference, 1))
    }

    @ParameterizedTest
    @EnumSource(RecordSource::class)
    fun `GIVEN an existing PENDING Financial Transaction with a PENDING record AND a COMPLETED record, WHEN processing a PENDING record for the same source of the COMPLETED record with the same amount, THEN the existing transaction remains unchanged and no new version is created`(source: RecordSource) {
        val shopTransactionDate = LocalDate.of(2026, 11, 25)
        val ppTransactionDate = LocalDate.of(2026, 11, 27)
        val transactionReference = "PAY-10001"
        val transactionId = UUID.randomUUID()
        val transactionAmount = 10_000L
        val existingTransaction = Transaction(
            financialTransactionId = transactionId,
            transactionReference = transactionReference,
            transactionStatus = TransactionStatus.PENDING,
            shopRecordStatus = if (source == RecordSource.SHOP) RecordTransactionStatus.COMPLETED else RecordTransactionStatus.PENDING,
            shopRecordAmount = transactionAmount,
            ppRecordStatus = if (source == RecordSource.PP) RecordTransactionStatus.COMPLETED else RecordTransactionStatus.PENDING,
            ppRecordAmount = transactionAmount,
            shopRecordTransactionDate = shopTransactionDate,
            ppRecordTransactionDate = ppTransactionDate,
            version = 2
        )
        val newPendingRecord = TransactionRecord(
            source = source,
            transactionReference = transactionReference,
            transactionStatus = RecordTransactionStatus.PENDING,
            transactionAmount = transactionAmount,
            transactionCurrency = RecordCurrency.AUD,
            transactionDate = if (source == RecordSource.SHOP) shopTransactionDate else ppTransactionDate,
        )

        transactionRepository.injectTransaction(existingTransaction)
        recordHandler.handleRecord(newPendingRecord)

        val previousTransactionVersion = transactionRepository.loadTransactionVersion(transactionReference, 2)
        assertStoredTransactionEquals(existingTransaction)
        assertEquals(existingTransaction, previousTransactionVersion)
    }

    @ParameterizedTest
    @EnumSource(RecordSource::class)
    fun `GIVEN an existing MATCHED Financial Transaction, WHEN processing a PENDING record with a different amount, THEN the existing transaction remains unchanged and no new version is created`(source: RecordSource) {
        val shopTransactionDate = LocalDate.of(2026, 11, 25)
        val ppTransactionDate = LocalDate.of(2026, 11, 27)
        val transactionReference = "PAY-10001"
        val transactionId = UUID.randomUUID()
        val transactionAmount = 10_000L
        val existingTransaction = Transaction(
            financialTransactionId = transactionId,
            transactionReference = transactionReference,
            transactionStatus = TransactionStatus.MATCHED,
            shopRecordStatus = RecordTransactionStatus.COMPLETED,
            shopRecordAmount = transactionAmount,
            ppRecordStatus = RecordTransactionStatus.COMPLETED,
            ppRecordAmount = transactionAmount,
            shopRecordTransactionDate = shopTransactionDate,
            ppRecordTransactionDate = ppTransactionDate,
            version = 2
        )
        val newPendingRecord = TransactionRecord(
            source = source,
            transactionReference = transactionReference,
            transactionStatus = RecordTransactionStatus.PENDING,
            transactionAmount = 11_000L,
            transactionCurrency = RecordCurrency.AUD,
            transactionDate = if (source == RecordSource.SHOP) shopTransactionDate else ppTransactionDate,
        )

        transactionRepository.injectTransaction(existingTransaction)
        recordHandler.handleRecord(newPendingRecord)

        val previousTransactionVersion = transactionRepository.loadTransactionVersion(transactionReference, 2)
        assertStoredTransactionEquals(existingTransaction)
        assertEquals(existingTransaction, previousTransactionVersion)
    }

    @ParameterizedTest
    @EnumSource(RecordSource::class)
    fun `GIVEN an existing MISMATCHED Financial Transaction with all COMPLETED records, WHEN processing a PENDING record with a matching amount, THEN the existing transaction remains unchanged and no new version is created`(source: RecordSource) {
        val shopTransactionDate = LocalDate.of(2026, 11, 25)
        val ppTransactionDate = LocalDate.of(2026, 11, 27)
        val transactionReference = "PAY-10001"
        val transactionId = UUID.randomUUID()
        val transactionAmount = 10_000L
        val mismatchAmount = 11_000L
        val existingTransaction = Transaction(
            financialTransactionId = transactionId,
            transactionReference = transactionReference,
            transactionStatus = TransactionStatus.MISMATCHED,
            shopRecordStatus = RecordTransactionStatus.COMPLETED,
            shopRecordAmount = if(source == RecordSource.SHOP) mismatchAmount else transactionAmount,
            ppRecordStatus = RecordTransactionStatus.COMPLETED,
            ppRecordAmount = if(source == RecordSource.PP) mismatchAmount else transactionAmount,
            shopRecordTransactionDate = shopTransactionDate,
            ppRecordTransactionDate = ppTransactionDate,
            version = 2
        )
        val newPendingRecord = TransactionRecord(
            source = source,
            transactionReference = transactionReference,
            transactionStatus = RecordTransactionStatus.PENDING,
            transactionAmount = transactionAmount,
            transactionCurrency = RecordCurrency.AUD,
            transactionDate = if (source == RecordSource.SHOP) shopTransactionDate else ppTransactionDate,
        )

        transactionRepository.injectTransaction(existingTransaction)
        recordHandler.handleRecord(newPendingRecord)

        val previousTransactionVersion = transactionRepository.loadTransactionVersion(transactionReference, 2)
        assertStoredTransactionEquals(existingTransaction)
        assertEquals(existingTransaction, previousTransactionVersion)
    }
}
