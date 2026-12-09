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
import kotlin.enums.enumEntries

class ShopTransactionParser {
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

    fun parseCSVTransactionRecord(reportId: UUID, record: Map<String, String>): TransactionRecord {
        val validationErrors = mutableListOf<String>()
        val trimmedRecord = record.mapValues { (_, value) -> value.trim() }

        return TransactionRecord(
            internalRecordId = UUID.randomUUID(),
            sourceReportId = reportId,
            externalTransactionId = parseRequiredString("transaction_id", trimmedRecord, validationErrors),
            transactionReference = parseRequiredString("payment_reference", trimmedRecord, validationErrors),
            financialTransactionId = null,
            transactionStatus = parseEnumValue<TransactionRecordStatus>("transaction_status", trimmedRecord, validationErrors),
            transactionDate = parseDate(trimmedRecord, validationErrors),
            transactionProcessingDate = null,
            transactionType = parseEnumValue<TransactionRecordType>("transaction_type", trimmedRecord, validationErrors),
            transactionAmount = parseAmountInCents(trimmedRecord, validationErrors),
            transactionCurrency = parseEnumValue<TransactionCurrency>("currency", trimmedRecord, validationErrors),
            validationErrors = validationErrors.toList(),
        )
    }
}
