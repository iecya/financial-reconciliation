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
import kotlin.enums.enumEntries

class ShopTransactionParser : SourceReportParser {
    private val shopDateFormatter = DateTimeFormatter.ofPattern("uuuu-MM-dd").withResolverStyle(ResolverStyle.STRICT)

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
        record: Map<String, String>,
        validationErrors: MutableList<String>,
    ): LocalDate? {
        val value = record["transaction_date"].orEmpty()
        return try {
            LocalDate.parse(value, shopDateFormatter)
        } catch (_: DateTimeParseException) {
            validationErrors.add("transaction_date must be a valid date in yyyy-MM-dd format, received: '$value'")
            null
        }
    }

    private inline fun <reified T : Enum<T>> parseEnumValue(
        column: String,
        record: Map<String, String>,
        validationErrors: MutableList<String>,
    ): T? {
        val value = record[column].orEmpty()
        val enumName = enumEntries<T>().firstOrNull{ it.name == value }
        if (enumName == null) {
            validationErrors.add("$column must be one of the following values: ${enumEntries<T>()}, received: '$value'")
        }
        return enumName
    }

    private fun parseAmountInCents(
        record: Map<String, String>,
        validationErrors: MutableList<String>,
    ): Long? {
        val value = record["amount"].orEmpty()
        val formatRegex = """^\d+\.\d{2}$""".toRegex()
        return if (formatRegex.matches(value)) {
            value.replace(".", "").toLongOrNull()
                ?: run {
                    validationErrors.add("amount exceeds the maximum supported amount, received: '$value'")
                    null
                }
        } else {
            validationErrors.add("amount must be a decimal number with two(2) decimal places, received: '$value'")
            null
        }
    }

    override fun parseCSVTransactionRecord(reportId: UUID, record: Map<String, String>): SourceRecord {
        val validationErrors = mutableListOf<String>()
        val trimmedRecord = record.mapValues { (_, value) -> value.trim() }

        return SourceRecord(
            internalRecordId = UUID.randomUUID(),
            sourceReportId = reportId,
            source = RecordSource.SHOP,
            externalTransactionId = parseRequiredString("transaction_id", trimmedRecord, validationErrors),
            transactionReference = parseRequiredString("payment_reference", trimmedRecord, validationErrors),
            financialTransactionId = null,
            transactionStatus = parseEnumValue<RecordTransactionStatus>("transaction_status", trimmedRecord, validationErrors),
            transactionDate = parseDate(trimmedRecord, validationErrors),
            transactionProcessingDate = null,
            transactionType = parseEnumValue<RecordType>("transaction_type", trimmedRecord, validationErrors),
            transactionAmount = parseAmountInCents(trimmedRecord, validationErrors),
            transactionCurrency = parseEnumValue<RecordCurrency>("currency", trimmedRecord, validationErrors),
            validationErrors = validationErrors.toList(),
        )
    }
}
