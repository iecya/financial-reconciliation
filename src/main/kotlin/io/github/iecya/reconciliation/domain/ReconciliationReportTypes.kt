package io.github.iecya.reconciliation.domain

import java.time.Instant
import java.time.LocalDate
import java.util.UUID

data class FinancialSummary(
    val shopTotalAmount: Long,
    val ppTotalAmount: Long,
    val totalDifference: Long,
    val totalReconciledAmount: Long,
    val totalUnmatchedAmount: Long,
    val totalMissingAmount: Long,
    val totalPendingAmount: Long,
    val totalShopMismatchedAmount: Long,
    val totalPPMismatchedAmount: Long,
    val totalMismatchedDifference: Long,
)

data class CountTotals(
    val transactionCount: Long,
    val matchedTransactionCount: Long,
    val unmatchedTransactionCount: Long,
    val missingTransactionCount: Long,
    val pendingTransactionCount: Long,
    val mismatchedTransactionCount: Long,
)

data class ReportMetadata(
    val reportId: UUID,
    val reportName: String,
    val startDate: LocalDate,
    val endDate: LocalDate,
    val generatedAt: Instant
)

data class ReconciliationReport(
    val metadata: ReportMetadata,
    val financialSummary: FinancialSummary,
    val countTotals: CountTotals,
    val transactions: List<ReportTransaction>
)