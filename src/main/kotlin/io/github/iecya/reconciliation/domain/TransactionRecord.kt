package io.github.iecya.reconciliation.domain

import java.time.LocalDate
import java.util.UUID

enum class TransactionRecordType { PAYMENT }

enum class TransactionCurrency { AUD }

enum class TransactionRecordStatus { PENDING, COMPLETED }

data class TransactionRecord(
    val internalRecordId: UUID,
    val sourceReportId: UUID,
    val externalTransactionId: String?,
    val transactionReference: String?,
    val financialTransactionId: UUID? = null,
    val transactionStatus: TransactionRecordStatus? = null,
    val transactionDate: LocalDate? = null,
    val transactionProcessingDate: LocalDate? = null,
    val transactionType: TransactionRecordType? = null,
    val transactionAmount: Long? = null,
    val transactionCurrency: TransactionCurrency? = null,
    val validationErrors: List<String> = emptyList(),
)
