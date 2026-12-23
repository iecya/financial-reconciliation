package io.github.iecya.reconciliation.adapters

import io.github.iecya.reconciliation.domain.RecordCurrency
import io.github.iecya.reconciliation.domain.RecordSource
import io.github.iecya.reconciliation.domain.RecordTransactionStatus
import io.github.iecya.reconciliation.domain.RecordType
import io.github.iecya.reconciliation.domain.SourceRecord
import io.github.iecya.reconciliation.domain.SourceReportParser
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.ResolverStyle
import java.util.UUID

enum class PPEventType { SALE }
enum class PPEventStatus { PENDING, SETTLED }

class PPTransactionParser : SourceReportParser {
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

    private fun parseEventStatus(record: Map<String, String>, validationErrors: MutableList<String>): RecordTransactionStatus? {
        val column = "Event Status"
        return when(val value = record[column].orEmpty()) {
            "PENDING" -> RecordTransactionStatus.PENDING
            "SETTLED" -> RecordTransactionStatus.COMPLETED
            else -> {
                validationErrors.add("$column must be one of the following values: [PENDING, SETTLED], received: '$value'")
                null
            }
        }
    }

    private fun parseEventType(record: Map<String, String>, validationErrors: MutableList<String>): RecordType? {
        val column = "Event Type"
        return when(val value = record[column].orEmpty()) {
            "SALE" -> RecordType.PAYMENT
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

    private fun parseCurrencyCode(record: Map<String, String>, validationErrors: MutableList<String>): RecordCurrency? {
        val column = "Currency Code"
        return when (val value = record[column].orEmpty()) {
            "AUD" -> RecordCurrency.AUD
            else -> {
                validationErrors.add(
                    "$column must be one of the following values: [AUD], received: '$value'"
                )
                null
            }
        }
    }

    override fun parseCSVTransactionRecord(reportId: UUID, record: Map<String, String>): SourceRecord {
        val validationErrors = mutableListOf<String>()
        val trimmedRecord = record.mapValues { (_, value) -> value.trim() }

        return SourceRecord(
            internalRecordId = UUID.randomUUID(),
            sourceReportId = reportId,
            source = RecordSource.PP,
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
