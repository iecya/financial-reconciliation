package io.github.iecya.reconciliation.domain

import java.time.Instant
import java.time.LocalDate
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.util.UUID
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull

class ReportQueryHandlerTest {
    private lateinit var reportTransactionRepository: InMemoryRepository
    private lateinit var reportQueryHandler: ReportQueryHandler

    private fun reportTransactions() = listOf(
        reportTransaction(reference = "PAY-10001", date = "2026-11-02", lastReconciledAt = "2026-11-03T04:00:00Z", status = TransactionStatus.MATCHED, shopStatus = RecordTransactionStatus.COMPLETED, shopAmount = 8499, ppStatus = RecordTransactionStatus.COMPLETED, ppAmount = 8499),
        reportTransaction(reference = "PAY-10002", date = "2026-11-04", lastReconciledAt = "2026-11-05T02:00:00Z", status = TransactionStatus.MATCHED, shopStatus = RecordTransactionStatus.COMPLETED, shopAmount = 12900, ppStatus = RecordTransactionStatus.COMPLETED, ppAmount = 12900),
        reportTransaction(reference = "PAY-10003", date = "2026-11-06", lastReconciledAt = "2026-11-08T02:00:00Z", status = TransactionStatus.MATCHED, shopStatus = RecordTransactionStatus.COMPLETED, shopAmount = 4595, ppStatus = RecordTransactionStatus.COMPLETED, ppAmount = 4595),
        reportTransaction(reference = "PAY-10004", date = "2026-11-10", lastReconciledAt = "2026-11-12T03:00:00Z", status = TransactionStatus.MATCHED, shopStatus = RecordTransactionStatus.COMPLETED, shopAmount = 24999, ppStatus = RecordTransactionStatus.COMPLETED, ppAmount = 24999),
        reportTransaction(reference = "PAY-10005", date = "2026-11-12", lastReconciledAt = "2026-11-12T05:00:00Z", status = TransactionStatus.UNMATCHED, shopStatus = RecordTransactionStatus.COMPLETED, shopAmount = 6750),
        reportTransaction(reference = "PAY-10006", date = "2026-11-29", lastReconciledAt = "2026-11-29T06:00:00Z", status = TransactionStatus.UNMATCHED, shopStatus = RecordTransactionStatus.PENDING, shopAmount = 18900),
        reportTransaction(reference = "PAY-10007", date = "2026-11-15", lastReconciledAt = "2026-11-16T01:00:00Z", status = TransactionStatus.MISSING, ppStatus = RecordTransactionStatus.COMPLETED, ppAmount = 11250),
        reportTransaction(reference = "PAY-10008", date = "2026-11-27", lastReconciledAt = "2026-11-28T03:00:00Z", status = TransactionStatus.PENDING, shopStatus = RecordTransactionStatus.COMPLETED, shopAmount = 3999, ppStatus = RecordTransactionStatus.PENDING, ppAmount = 3999),
        reportTransaction(reference = "PAY-10009", date = "2026-11-30", lastReconciledAt = "2026-12-01T01:00:00Z", status = TransactionStatus.PENDING, shopStatus = RecordTransactionStatus.PENDING, shopAmount = 15995, ppStatus = RecordTransactionStatus.PENDING, ppAmount = 15995),
        reportTransaction(reference = "PAY-10010", date = "2026-11-20", lastReconciledAt = "2026-11-21T01:00:00Z", status = TransactionStatus.MISMATCHED, shopStatus = RecordTransactionStatus.COMPLETED, shopAmount = 19900, ppStatus = RecordTransactionStatus.COMPLETED, ppAmount = 18900),
        reportTransaction(reference = "PAY-10011", date = "2026-11-22", lastReconciledAt = "2026-11-24T02:00:00Z", status = TransactionStatus.MISMATCHED, shopStatus = RecordTransactionStatus.COMPLETED, shopAmount = 7495, ppStatus = RecordTransactionStatus.COMPLETED, ppAmount = 7995),
        reportTransaction(reference = "PAY-10012", date = "2026-11-01", lastReconciledAt = "2026-11-02T02:00:00Z", status = TransactionStatus.MATCHED, shopStatus = RecordTransactionStatus.COMPLETED, shopAmount = 3500, ppStatus = RecordTransactionStatus.COMPLETED, ppAmount = 3500),
        reportTransaction(reference = "PAY-10013", date = "2026-10-31", lastReconciledAt = "2026-11-01T04:00:00Z", status = TransactionStatus.MATCHED, shopStatus = RecordTransactionStatus.COMPLETED, shopAmount = 9900, ppStatus = RecordTransactionStatus.COMPLETED, ppAmount = 9900),
        reportTransaction(reference = "PAY-10014", date = "2026-12-01", lastReconciledAt = "2026-12-02T02:00:00Z", status = TransactionStatus.MATCHED, shopStatus = RecordTransactionStatus.COMPLETED, shopAmount = 5400, ppStatus = RecordTransactionStatus.COMPLETED, ppAmount = 5400),
    )

    private fun reportTransaction(
        reference: String,
        date: String,
        lastReconciledAt: String,
        status: TransactionStatus,
        shopStatus: RecordTransactionStatus? = null,
        shopAmount: Long? = null,
        ppStatus: RecordTransactionStatus? = null,
        ppAmount: Long? = null,
    ) = ReportTransaction(
        transactionReference = reference,
        transactionDate = LocalDate.parse(date),
        lastReconciledAt = Instant.parse(lastReconciledAt),
        transactionStatus = status,
        shopRecordStatus = shopStatus,
        shopRecordAmount = shopAmount,
        ppRecordStatus = ppStatus,
        ppRecordAmount = ppAmount,
    )

    @BeforeEach
    fun setup() {
        reportTransactionRepository = InMemoryRepository()
        reportTransactionRepository.injectReportTransactions(reportTransactions())
        reportQueryHandler = ReportQueryHandler(reportTransactionRepository)
    }

    @Test
    fun `GIVEN existing transactions, WHEN a Reconciliation Report is requested, THEN a report is generated with its metadata, financial summary, count totals and the list of report transactions`() {
        val startDate = LocalDate.parse("2026-11-01")
        val endDate = LocalDate.parse("2026-11-30")
        val reportName = "test-reconciliation-report-${UUID.randomUUID()}"
        val reportQuery = ReportQuery(startDate, endDate, reportName)
        val reportTransactionsList = listOf(
            reportTransaction(reference = "PAY-10001", date = "2026-11-02", lastReconciledAt = "2026-11-03T04:00:00Z", status = TransactionStatus.MATCHED, shopStatus = RecordTransactionStatus.COMPLETED, shopAmount = 8499, ppStatus = RecordTransactionStatus.COMPLETED, ppAmount = 8499),
            reportTransaction(reference = "PAY-10002", date = "2026-11-04", lastReconciledAt = "2026-11-05T02:00:00Z", status = TransactionStatus.MATCHED, shopStatus = RecordTransactionStatus.COMPLETED, shopAmount = 12900, ppStatus = RecordTransactionStatus.COMPLETED, ppAmount = 12900),
            reportTransaction(reference = "PAY-10003", date = "2026-11-06", lastReconciledAt = "2026-11-08T02:00:00Z", status = TransactionStatus.MATCHED, shopStatus = RecordTransactionStatus.COMPLETED, shopAmount = 4595, ppStatus = RecordTransactionStatus.COMPLETED, ppAmount = 4595),
            reportTransaction(reference = "PAY-10004", date = "2026-11-10", lastReconciledAt = "2026-11-12T03:00:00Z", status = TransactionStatus.MATCHED, shopStatus = RecordTransactionStatus.COMPLETED, shopAmount = 24999, ppStatus = RecordTransactionStatus.COMPLETED, ppAmount = 24999),
            reportTransaction(reference = "PAY-10005", date = "2026-11-12", lastReconciledAt = "2026-11-12T05:00:00Z", status = TransactionStatus.UNMATCHED, shopStatus = RecordTransactionStatus.COMPLETED, shopAmount = 6750),
            reportTransaction(reference = "PAY-10006", date = "2026-11-29", lastReconciledAt = "2026-11-29T06:00:00Z", status = TransactionStatus.UNMATCHED, shopStatus = RecordTransactionStatus.PENDING, shopAmount = 18900),
            reportTransaction(reference = "PAY-10007", date = "2026-11-15", lastReconciledAt = "2026-11-16T01:00:00Z", status = TransactionStatus.MISSING, ppStatus = RecordTransactionStatus.COMPLETED, ppAmount = 11250),
            reportTransaction(reference = "PAY-10008", date = "2026-11-27", lastReconciledAt = "2026-11-28T03:00:00Z", status = TransactionStatus.PENDING, shopStatus = RecordTransactionStatus.COMPLETED, shopAmount = 3999, ppStatus = RecordTransactionStatus.PENDING, ppAmount = 3999),
            reportTransaction(reference = "PAY-10009", date = "2026-11-30", lastReconciledAt = "2026-12-01T01:00:00Z", status = TransactionStatus.PENDING, shopStatus = RecordTransactionStatus.PENDING, shopAmount = 15995, ppStatus = RecordTransactionStatus.PENDING, ppAmount = 15995),
            reportTransaction(reference = "PAY-10010", date = "2026-11-20", lastReconciledAt = "2026-11-21T01:00:00Z", status = TransactionStatus.MISMATCHED, shopStatus = RecordTransactionStatus.COMPLETED, shopAmount = 19900, ppStatus = RecordTransactionStatus.COMPLETED, ppAmount = 18900),
            reportTransaction(reference = "PAY-10011", date = "2026-11-22", lastReconciledAt = "2026-11-24T02:00:00Z", status = TransactionStatus.MISMATCHED, shopStatus = RecordTransactionStatus.COMPLETED, shopAmount = 7495, ppStatus = RecordTransactionStatus.COMPLETED, ppAmount = 7995),
            reportTransaction(reference = "PAY-10012", date = "2026-11-01", lastReconciledAt = "2026-11-02T02:00:00Z", status = TransactionStatus.MATCHED, shopStatus = RecordTransactionStatus.COMPLETED, shopAmount = 3500, ppStatus = RecordTransactionStatus.COMPLETED, ppAmount = 3500),
        )
        val expectedResult = ReconciliationReport(
            metadata = ReportMetadata(
                reportId = UUID.randomUUID(),
                reportName = reportName,
                startDate = startDate,
                endDate = endDate,
                generatedAt = Instant.now()
            ),
            financialSummary = FinancialSummary(
                shopTotalAmount = 127_532L,
                ppTotalAmount = 112_632L,
                totalDifference = 14_900L,
                totalReconciledAmount = 54_493L,
                totalUnmatchedAmount = 25_650L,
                totalPendingAmount = 19_994L,
                totalMissingAmount = 11_250L,
                totalShopMismatchedAmount = 27_395L,
                totalPPMismatchedAmount = 26_895L,
                totalMismatchedDifference = 500L,
            ),
            countTotals = CountTotals(
                transactionCount = 12,
                matchedTransactionCount = 5,
                unmatchedTransactionCount = 2,
                pendingTransactionCount = 2,
                missingTransactionCount = 1,
                mismatchedTransactionCount = 2
            ),
            transactions = reportTransactionsList
        )

        val actualReport = requireNotNull(reportQueryHandler.handle(reportQuery))

        assertEquals(
            expectedResult.copy(
                metadata = expectedResult.metadata.copy(reportId = actualReport.metadata.reportId, generatedAt = actualReport.metadata.generatedAt),
            ),
            actualReport
        )

    }

    @Test
    fun `GIVEN the repository returns no transactions for the selected period, WHEN the report request is handled, THEN no reconciliation report is generated and null is returned`() {
        val emptyRepository = InMemoryRepository()
        val emptyReportQueryHandler = ReportQueryHandler(emptyRepository)
        val reportQuery = ReportQuery(
            startDate = LocalDate.parse("2026-11-01"),
            endDate = LocalDate.parse("2026-11-30"),
            reportName = "empty-period-report",
        )

        val result = emptyReportQueryHandler.handle(reportQuery)

        assertNull(result)
    }


}
