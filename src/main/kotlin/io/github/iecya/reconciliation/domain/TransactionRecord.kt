package io.github.iecya.reconciliation.domain

import java.time.LocalDate

enum class RecordType { PAYMENT }

enum class RecordCurrency { AUD }

enum class RecordTransactionStatus { PENDING, COMPLETED }

enum class RecordSource { SHOP, PP }

data class TransactionRecord(
    val source: RecordSource,
    val transactionReference: String,
    val transactionStatus: RecordTransactionStatus,
    val transactionAmount: Long,
    val transactionCurrency: RecordCurrency,
    val transactionDate: LocalDate,
)
