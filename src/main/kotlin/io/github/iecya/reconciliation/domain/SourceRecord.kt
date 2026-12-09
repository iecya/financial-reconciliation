package io.github.iecya.reconciliation.domain

import java.time.LocalDate
import java.util.UUID

data class SourceRecord(
    val source: RecordSource,
    val transactionReference: String?,
    val transactionStatus: RecordTransactionStatus?,
    val transactionAmount: Long?,
    val transactionCurrency: RecordCurrency?,
    val internalRecordId: UUID,
    val sourceReportId: UUID,
    val externalTransactionId: String?,
    val financialTransactionId: UUID? = null,
    val transactionDate: LocalDate?,
    val transactionProcessingDate: LocalDate? = null,
    val transactionType: RecordType?,

    val validationErrors: List<String> = emptyList(),
)
