package io.github.iecya.reconciliation.adapters

import io.github.iecya.reconciliation.domain.TransactionCurrency
import io.github.iecya.reconciliation.domain.TransactionRecord
import io.github.iecya.reconciliation.domain.TransactionRecordStatus
import io.github.iecya.reconciliation.domain.TransactionRecordType
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.ResolverStyle
import java.util.UUID

enum class PPEventType { SALE }
enum class PPEventStatus { PENDING, SETTLED }

class PPTransactionParser {
    private val ppDateFormatter = DateTimeFormatter.ofPattern("dd/MM/uuuu").withResolverStyle(ResolverStyle.STRICT)

    private fun parseRequiredString(
        column: String,
        record: Map<String, String>,
        validationErrors: MutableList<String>,
    ): String? {
        val value = record[column].orEmpty()
        return value.ifEmpty {
            validationErrors.add("$column is required")
            null
        }
    }

    private fun parseDate(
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

    private fun parseEventStatus(record: Map<String, String>, validationErrors: MutableList<String>): TransactionRecordStatus? {
        val column = "Event Status"
        return when(val value = record[column].orEmpty()) {
            "PENDING" -> TransactionRecordStatus.PENDING
            "SETTLED" -> TransactionRecordStatus.COMPLETED
            else -> {
                validationErrors.add("$column must be one of the following values: [PENDING, SETTLED], received: '$value'")
                null
            }
        }
    }

    private fun parseEventType(record: Map<String, String>, validationErrors: MutableList<String>): TransactionRecordType? {
        val column = "Event Type"
        return when(val value = record[column].orEmpty()) {
            "SALE" -> TransactionRecordType.PAYMENT
            else -> {
                validationErrors.add("$column must be one of the following values: [SALE], received: '$value'")
                null
            }
        }
    }

    private fun parseGrossAmountInCents(
        record: Map<String, String>,
        validationErrors: MutableList<String>,
    ): Long? {
        val value = record["Gross Amount"].orEmpty()
        val formatRegex = """^\d+$""".toRegex()
        return if (formatRegex.matches(value)) {
            value.toLongOrNull()
                ?: run {
                    validationErrors.add("Gross Amount exceeds the maximum supported amount, received: '$value'")
                    null
                }
        } else {
            validationErrors.add("Gross Amount must be a non-decimal integer, received: '$value'")
            null
        }
    }

    private fun parseCurrencyCode(record: Map<String, String>, validationErrors: MutableList<String>): TransactionCurrency? {
        val column = "Currency Code"
        return when (val value = record[column].orEmpty()) {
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
            externalTransactionId = parseRequiredString("Event ID", trimmedRecord, validationErrors),
            transactionReference = parseRequiredString("Merchant Reference", trimmedRecord, validationErrors),
            financialTransactionId = null,
            transactionStatus = parseEventStatus(trimmedRecord, validationErrors),
            transactionDate = parseDate("Event Date", trimmedRecord, validationErrors),
            transactionProcessingDate = parseDate("Settlement Date", trimmedRecord, validationErrors, true),
            transactionType = parseEventType(trimmedRecord, validationErrors),
            transactionAmount = parseGrossAmountInCents(trimmedRecord, validationErrors),
            transactionCurrency = parseCurrencyCode(trimmedRecord, validationErrors),
            validationErrors = validationErrors.toList(),
        )
    }
}
