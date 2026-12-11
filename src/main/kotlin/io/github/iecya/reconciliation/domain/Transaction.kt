package io.github.iecya.reconciliation.domain

import java.time.LocalDate
import java.util.UUID

enum class TransactionStatus { MATCHED, MISMATCHED, UNMATCHED, PENDING, MISSING }

data class Transaction(
    val financialTransactionId: UUID,
    val transactionReference: String,
    val transactionStatus: TransactionStatus,
    val shopRecordStatus: RecordTransactionStatus? = null,
    val shopRecordAmount: Long? = null,
    val shopRecordTransactionDate: LocalDate? = null,
    val ppRecordStatus: RecordTransactionStatus? = null,
    val ppRecordAmount: Long? = null,
    val ppRecordTransactionDate: LocalDate? = null,
    val version: Int,
)
