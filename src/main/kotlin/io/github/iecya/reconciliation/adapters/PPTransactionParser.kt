package io.github.iecya.reconciliation.adapters

import io.github.iecya.reconciliation.domain.TransactionCurrency
import io.github.iecya.reconciliation.domain.TransactionRecord
import io.github.iecya.reconciliation.domain.TransactionStatus
import io.github.iecya.reconciliation.domain.TransactionType
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.ResolverStyle
import java.util.UUID

enum class PPEventType { SALE }
enum class PPEventStatus { PENDING, SETTLED }

class PPTransactionParser {
    private val ppDateFormatter = DateTimeFormatter.ofPattern("dd/MM/uuuu").withResolverStyle(ResolverStyle.STRICT)

    private fun validateNonEmptyString(
        column: String,
        record: Map<String, String>,
        validationErrors: MutableList<String>,
    ): String? {
        val value = record[column]!!
        return value.ifEmpty {
            validationErrors.add("$column is required")
            null
        }
    }

    private fun validateDateFormat(
        column: String,
        record: Map<String, String>,
        validationErrors: MutableList<String>,
        optional: Boolean = false
    ): LocalDate? {
        val value = record[column]

        if (value.isNullOrEmpty() && optional) return null

        val dateValue = value.orEmpty()
        return try {
            LocalDate.parse(dateValue, ppDateFormatter)
        } catch (_: DateTimeParseException) {
            validationErrors.add("$column must be a valid date in dd/MM/yyyy format, received: '$dateValue'")
            null
        }
    }

    private fun validateEventStatus(record: Map<String, String>, validationErrors: MutableList<String>): TransactionStatus? {
        val column = "Event Status"
        return when(val value = record[column]!!) {
            "PENDING" -> TransactionStatus.PENDING
            "SETTLED" -> TransactionStatus.COMPLETED
            else -> {
                validationErrors.add("$column must be one of the following values: [PENDING, SETTLED], received: '$value'")
                null
            }
        }
    }

    private fun validateEventType(record: Map<String, String>, validationErrors: MutableList<String>): TransactionType? {
        val column = "Event Type"
        return when(val value = record[column]!!) {
            "SALE" -> TransactionType.PAYMENT
            else -> {
                validationErrors.add("$column must be one of the following values: [SALE], received: '$value'")
                null
            }
        }
    }

    private fun validateGrossAmount(
        record: Map<String, String>,
        validationErrors: MutableList<String>,
    ): Long? {
        val value = record["Gross Amount"]!!
        val formatRegex = """^\d+$""".toRegex()
        return if (formatRegex.matches(value)) {
            value.toLong()
        } else {
            validationErrors.add("Gross Amount must be a non-decimal integer, received: '$value'")
            null
        }
    }

    private fun validateCurrencyCode(record: Map<String, String>, validationErrors: MutableList<String>): TransactionCurrency? {
        val column = "Currency Code"
        return when (val value = record[column]!!) {
            "AUD" -> TransactionCurrency.AUD
            else -> {
                validationErrors.add(
                    "$column must be one of the following values: [AUD], received: '$value'"
                )
                null
            }
        }
    }

    fun parseCSVTransactionRecord(reportId: UUID, record: Map<String, String>): TransactionRecord {
        val validationErrors = mutableListOf<String>()
        val trimmedRecord = record.mapValues { (_, value) -> value.trim() }

        return TransactionRecord(
            internalRecordId = UUID.randomUUID(),
            sourceReportId = reportId,
            externalTransactionId = validateNonEmptyString("Event ID", trimmedRecord, validationErrors),
            transactionReference = validateNonEmptyString("Merchant Reference", trimmedRecord, validationErrors),
            financialTransactionId = null,
            transactionStatus = validateEventStatus(trimmedRecord, validationErrors),
            transactionDate = validateDateFormat("Event Date", trimmedRecord, validationErrors),
            transactionProcessingDate = validateDateFormat("Settlement Date", trimmedRecord, validationErrors, true),
            transactionType = validateEventType(trimmedRecord, validationErrors),
            transactionAmount = validateGrossAmount(trimmedRecord, validationErrors),
            transactionCurrency = validateCurrencyCode(trimmedRecord, validationErrors),
            validationErrors = validationErrors.toList(),
        )
    }
}
