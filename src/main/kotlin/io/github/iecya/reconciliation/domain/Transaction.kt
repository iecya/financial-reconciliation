package io.github.iecya.reconciliation.domain

import java.util.UUID

enum class TransactionStatus { MATCHED, MISMATCHED, UNMATCHED, PENDING, MISSING }

data class Transaction(
    val financialTransactionId: UUID,
    val transactionReference: String,
    val transactionStatus: TransactionStatus,
    val version: Int,
)
