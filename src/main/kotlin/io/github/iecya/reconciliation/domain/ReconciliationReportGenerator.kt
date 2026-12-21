package io.github.iecya.reconciliation.domain

import java.time.Instant
import java.time.LocalDate
import java.util.UUID

class ReconciliationReportGenerator(
    private val reportName: String,
    private val startDate: LocalDate,
    private val endDate: LocalDate,
) {
    private val reportId: UUID = UUID.randomUUID()
    private var financialSummary: FinancialSummary = FinancialSummary(
        shopTotalAmount = 0L,
        ppTotalAmount = 0L,
        totalDifference = 0L,
        totalReconciledAmount = 0L,
        totalUnmatchedAmount = 0L,
        totalMissingAmount = 0L,
        totalPendingAmount = 0L,
        totalShopMismatchedAmount = 0L,
        totalPPMismatchedAmount = 0L,
        totalMismatchedDifference = 0L,
    )

    private var countTotals: CountTotals = CountTotals(
        transactionCount = 0,
        matchedTransactionCount = 0,
        unmatchedTransactionCount = 0,
        pendingTransactionCount = 0,
        missingTransactionCount = 0,
        mismatchedTransactionCount = 0
    )

    private fun processTransactions(transactions: List<ReportTransaction>) {
        transactions.forEach { transaction ->
            financialSummary = financialSummary.copy(
                shopTotalAmount = financialSummary.shopTotalAmount + (transaction.shopRecordAmount ?: 0L),
                ppTotalAmount = financialSummary.ppTotalAmount + (transaction.ppRecordAmount ?: 0L),
            )
            countTotals = countTotals.copy(transactionCount = countTotals.transactionCount + 1)

            when (transaction.transactionStatus) {
                TransactionStatus.MATCHED -> {
                    financialSummary = financialSummary.copy(
                        totalReconciledAmount = financialSummary.totalReconciledAmount + (transaction.shopRecordAmount
                            ?: 0L),
                    )
                    countTotals = countTotals.copy(matchedTransactionCount = countTotals.matchedTransactionCount + 1)
                }
                TransactionStatus.UNMATCHED -> {
                    financialSummary = financialSummary.copy(
                        totalUnmatchedAmount = financialSummary.totalUnmatchedAmount + (transaction.shopRecordAmount
                            ?: 0L),
                    )
                    countTotals = countTotals.copy(unmatchedTransactionCount = countTotals.unmatchedTransactionCount + 1)
                }
                TransactionStatus.MISSING -> {
                    financialSummary = financialSummary.copy(
                        totalMissingAmount = financialSummary.totalMissingAmount + (transaction.ppRecordAmount ?: 0L),
                    )
                    countTotals = countTotals.copy(missingTransactionCount = countTotals.missingTransactionCount + 1)
                }
                TransactionStatus.MISMATCHED -> {
                    val shopAmount = transaction.shopRecordAmount ?: 0L
                    val ppAmount = transaction.ppRecordAmount ?: 0L
                    financialSummary = financialSummary.copy(
                        totalShopMismatchedAmount = financialSummary.totalShopMismatchedAmount + shopAmount,
                        totalPPMismatchedAmount = financialSummary.totalPPMismatchedAmount + ppAmount,
                    )
                    countTotals = countTotals.copy(mismatchedTransactionCount = countTotals.mismatchedTransactionCount + 1)
                }
                TransactionStatus.PENDING -> {
                    financialSummary = financialSummary.copy(
                        totalPendingAmount = financialSummary.totalPendingAmount + (transaction.shopRecordAmount ?: 0L),
                    )
                    countTotals = countTotals.copy(pendingTransactionCount = countTotals.pendingTransactionCount + 1)
                }
            }
        }
        financialSummary = financialSummary.copy(
            totalDifference = financialSummary.shopTotalAmount - financialSummary.ppTotalAmount,
            totalMismatchedDifference = financialSummary.totalShopMismatchedAmount - financialSummary.totalPPMismatchedAmount,
        )
    }

    internal fun generate(transactions: List<ReportTransaction>): ReconciliationReport {
        processTransactions(transactions)
        return ReconciliationReport(
            metadata = ReportMetadata(
                reportId = reportId,
                reportName = reportName,
                startDate = startDate,
                endDate = endDate,
                generatedAt = Instant.now()
            ),
            financialSummary = financialSummary,
            countTotals = countTotals,
        )
    }
}
