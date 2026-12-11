package io.github.iecya.reconciliation.domain

import java.time.Instant
import java.time.LocalDate

data class ReportTransaction(
    val transactionReference: String,
    val transactionDate: LocalDate,
    val lastReconciledAt: Instant,
    val transactionStatus: TransactionStatus,
    val shopRecordStatus: RecordTransactionStatus?,
    val shopRecordAmount: Long?,
    val ppRecordStatus: RecordTransactionStatus?,
    val ppRecordAmount: Long?,
)
