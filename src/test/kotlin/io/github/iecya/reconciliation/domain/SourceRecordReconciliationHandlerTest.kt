package io.github.iecya.reconciliation.domain

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import java.time.LocalDate
import java.util.UUID

class SourceRecordReconciliationHandlerTest {
    @Test
    fun `GIVEN stored valid and invalid source records belonging to a source report, and records belonging to another report, WHEN the bridge is invoked with the first report's internal UUID, THEN only the valid source records belonging to the requested report are converted into TransactionRecord objects and passed to RecordHandler, with their reconciliation-relevant values preserved, invalid records and records belonging to other reports are not passed to RecordHandler`() {
        val repository = InMemorySourceReportRepository()
        val transactionRepository = InMemoryRepository()
        val firstReportId = UUID.randomUUID()
        val otherReportId = UUID.randomUUID()
        fun sourceRecord(
            reportId: UUID,
            source: RecordSource,
            transactionReference: String,
            validationErrors: List<String> = emptyList(),
            transactionStatus: RecordTransactionStatus? = RecordTransactionStatus.COMPLETED,
            transactionAmount: Long? = 1_234L,
            transactionDate: LocalDate? = LocalDate.of(2026, 11, 25),
        ) = SourceRecord(
            source = source,
            transactionReference = transactionReference,
            transactionStatus = transactionStatus,
            transactionAmount = transactionAmount,
            transactionCurrency = RecordCurrency.AUD,
            internalRecordId = UUID.randomUUID(),
            sourceReportId = reportId,
            externalTransactionId = "EXT-$transactionReference",
            transactionDate = transactionDate,
            transactionType = RecordType.PAYMENT,
            validationErrors = validationErrors,
        )
        val validRecord = sourceRecord(firstReportId, RecordSource.SHOP, "PAY-VALID-10001")
        val secondValidRecord = sourceRecord(
            firstReportId,
            RecordSource.SHOP,
            "PAY-VALID-10002",
            transactionStatus = RecordTransactionStatus.PENDING,
            transactionAmount = 9_876L,
            transactionDate = LocalDate.of(2026, 11, 26),
        )
        val invalidRecord = sourceRecord(
            firstReportId,
            RecordSource.SHOP,
            "PAY-INVALID-10001",
            validationErrors = listOf("transaction_date is invalid"),
            transactionDate = null,
        )
        val otherReportRecord = sourceRecord(otherReportId, RecordSource.PP, "PAY-OTHER-10001")

        repository.injectRecords(listOf(validRecord, invalidRecord, secondValidRecord, otherReportRecord))

        val handler = SourceRecordReconciliationHandler(
            repository,
            RecordHandler(FinancialTransactionRepository(transactionRepository)),
        )
        handler.handle(firstReportId)

        val reconciledTransaction = transactionRepository.loadTransaction(validRecord.transactionReference!!)
        assertEquals(TransactionStatus.UNMATCHED, reconciledTransaction.transactionStatus)
        assertEquals(validRecord.transactionStatus, reconciledTransaction.shopRecordStatus)
        assertEquals(validRecord.transactionAmount, reconciledTransaction.shopRecordAmount)
        assertEquals(validRecord.transactionDate, reconciledTransaction.shopRecordTransactionDate)
        assertEquals(1, reconciledTransaction.version)
        val secondReconciledTransaction = transactionRepository.loadTransaction(secondValidRecord.transactionReference!!)
        assertEquals(TransactionStatus.UNMATCHED, secondReconciledTransaction.transactionStatus)
        assertEquals(secondValidRecord.transactionStatus, secondReconciledTransaction.shopRecordStatus)
        assertEquals(secondValidRecord.transactionAmount, secondReconciledTransaction.shopRecordAmount)
        assertEquals(secondValidRecord.transactionDate, secondReconciledTransaction.shopRecordTransactionDate)
        assertEquals(1, secondReconciledTransaction.version)
        assertFailsWith<TransactionNotFoundException> {
            transactionRepository.loadTransaction(invalidRecord.transactionReference!!)
        }
        assertFailsWith<TransactionNotFoundException> {
            transactionRepository.loadTransaction(otherReportRecord.transactionReference!!)
        }
    }
}
