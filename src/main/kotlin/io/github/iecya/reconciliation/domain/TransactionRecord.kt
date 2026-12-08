package io.github.iecya.reconciliation.domain

import java.time.LocalDate
import java.util.UUID

enum class TransactionType { PAYMENT }

enum class TransactionCurrency { AUD }

enum class TransactionStatus { PENDING, COMPLETED }

data class TransactionRecord(
    val internalRecordId: UUID = UUID.randomUUID(),
    val sourceReportId: UUID,
    val externalTransactionId: String?,
    val transactionReference: String?,
    val financialTransactionId: UUID? = null,
    val transactionStatus: TransactionStatus? = null,
    val transactionDate: LocalDate? = null,
    val transactionProcessingDate: LocalDate? = null,
    val transactionType: TransactionType? = null,
    val transactionAmount: Long? = null,
    val transactionCurrency: TransactionCurrency? = null,
    val validationErrors: List<String> = emptyList(),
)
