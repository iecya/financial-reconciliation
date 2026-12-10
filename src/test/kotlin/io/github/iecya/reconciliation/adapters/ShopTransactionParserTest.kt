package io.github.iecya.reconciliation.adapters

import io.github.iecya.reconciliation.domain.RecordCurrency
import io.github.iecya.reconciliation.domain.RecordSource
import io.github.iecya.reconciliation.domain.RecordTransactionStatus
import io.github.iecya.reconciliation.domain.RecordType
import io.github.iecya.reconciliation.domain.SourceRecord
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import java.time.LocalDate
import java.util.UUID

class ShopTransactionParserTest {

    private val parser = ShopTransactionParser()

    private fun validShopRecord(): Map<String, String> {
        return mapOf(
            "transaction_id" to "SHOP-0001",
            "payment_reference" to "PAY-10001",
            "transaction_date" to "2026-11-01",
            "transaction_type" to "PAYMENT",
            "transaction_status" to "COMPLETED",
            "amount" to "129.99",
            "currency" to "AUD",
            "order_id" to "ORD-50001",
            "customer_email" to "customer1@example.com",
        )
    }

    private fun expectedValidTransactionRecord(reportId: UUID) = SourceRecord(
        internalRecordId = UUID.randomUUID(),
        sourceReportId = reportId,
        source = RecordSource.SHOP,
        externalTransactionId = "SHOP-0001",
        transactionReference = "PAY-10001",
        transactionStatus = RecordTransactionStatus.COMPLETED,
        transactionDate = LocalDate.of(2026, 11, 1),
        transactionType = RecordType.PAYMENT,
        transactionAmount = 12999L,
        transactionCurrency = RecordCurrency.AUD,
    )

    private fun assertInvalidRecord(
        expected: SourceRecord,
        actual: SourceRecord,
        expectedError: String,
    ) {
        assertEquals(
            expected.copy(validationErrors = listOf(expectedError)),
            actual.copy(internalRecordId = expected.internalRecordId),
        )
    }

    @ParameterizedTest
    @CsvSource(
        "PAY-10001, COMPLETED, 103.99, 10399",
        "'   PAY-10002  ', PENDING, 0.00, 0",
    )
    fun `GIVEN a valid SHOP record with different valid values, WHEN the parser parses it, THEN it returns the normalised TransactionRecord with no validation errors`(
        paymentReference: String,
        status: RecordTransactionStatus,
        amount: String,
        expectedAmount: Long,
    ) {
        val sourceRecord = validShopRecord().toMutableMap().apply {
            this["payment_reference"] = paymentReference
            this["transaction_status"] = status.name
            this["amount"] = amount
        }.mapValues { (_, value) -> " $value " }
        val reportId = UUID.randomUUID()
        val internalRecordId = UUID.randomUUID()

        val expectedTransactionRecord = expectedValidTransactionRecord(reportId).copy(
            internalRecordId = internalRecordId,
            transactionReference = paymentReference.trim(),
            transactionStatus = status,
            transactionAmount = expectedAmount,
        )
        val actualTransactionRecord = parser.parseCSVTransactionRecord(reportId, sourceRecord)

        assertEquals(expectedTransactionRecord, actualTransactionRecord.copy(internalRecordId = internalRecordId))
    }

    @ParameterizedTest
    @ValueSource(strings = ["transaction_id", "payment_reference"])
    fun `GIVEN a valid SHOP record with either transaction_id or payment_reference empty, WHEN the parser parses the record, THEN it returns a TransactionRecord with the corresponding field unset and a validation error identifying that field as required`(field: String) {
        val sourceRecord = validShopRecord().toMutableMap()
        sourceRecord[field] = ""

        val reportId = UUID.randomUUID()
        val expected = expectedValidTransactionRecord(reportId).let {
            when (field) {
                "transaction_id" -> it.copy(externalTransactionId = null)
                "payment_reference" -> it.copy(transactionReference = null)
                else -> error("Unexpected field: $field")
            }
        }
        val result = parser.parseCSVTransactionRecord(reportId, sourceRecord)

        assertInvalidRecord(expected, result, "$field is required")
    }

    @ParameterizedTest
    @ValueSource(strings = ["transaction_id", "payment_reference", "transaction_date", "transaction_type", "transaction_status", "amount", "currency"])
    fun `GIVEN a SHOP record missing a required key, WHEN parsed, THEN it retains other data and records a validation error`(field: String) {
        val sourceRecord = validShopRecord().toMutableMap().apply { remove(field) }
        val reportId = UUID.randomUUID()
        val (expected, error) = when (field) {
            "transaction_id" -> expectedValidTransactionRecord(reportId).copy(externalTransactionId = null) to "$field is required"
            "payment_reference" -> expectedValidTransactionRecord(reportId).copy(transactionReference = null) to "$field is required"
            "transaction_date" -> expectedValidTransactionRecord(reportId).copy(transactionDate = null) to
                "transaction_date must be a valid date in yyyy-MM-dd format, received: ''"
            "transaction_type" -> expectedValidTransactionRecord(reportId).copy(transactionType = null) to
                "transaction_type must be one of the following values: [PAYMENT], received: ''"
            "transaction_status" -> expectedValidTransactionRecord(reportId).copy(transactionStatus = null) to
                "transaction_status must be one of the following values: [PENDING, COMPLETED], received: ''"
            "amount" -> expectedValidTransactionRecord(reportId).copy(transactionAmount = null) to
                "amount must be a decimal number with two(2) decimal places, received: ''"
            "currency" -> expectedValidTransactionRecord(reportId).copy(transactionCurrency = null) to
                "currency must be one of the following values: [AUD], received: ''"
            else -> error("Unexpected field: $field")
        }
        val actual = parser.parseCSVTransactionRecord(reportId, sourceRecord)

        assertInvalidRecord(expected, actual, error)
    }

    @ParameterizedTest
    @ValueSource(strings = ["", "2026-11-31", "01/11/2026"])
    fun `GIVEN a valid SHOP record with either an empty or invalid transaction_date, WHEN the parser parses the record, THEN it returns a TransactionRecord with the corresponding field unset and a validation error identifying the error`(invalidDate: String) {
        val sourceRecord = validShopRecord().toMutableMap()
        sourceRecord["transaction_date"] = invalidDate

        val reportId = UUID.randomUUID()
        val result = parser.parseCSVTransactionRecord(reportId, sourceRecord)

        assertInvalidRecord(
            expectedValidTransactionRecord(reportId).copy(transactionDate = null),
            result,
            "transaction_date must be a valid date in yyyy-MM-dd format, received: '$invalidDate'",
        )
    }

    @ParameterizedTest
    @ValueSource(strings = ["", "CREDIT"])
    fun `GIVEN a valid SHOP record with either an empty or invalid transaction_type, WHEN the parser parses the record, THEN it returns a TransactionRecord with the corresponding field unset and a validation error identifying the error`(invalidTransactionType: String) {
        val sourceRecord = validShopRecord().toMutableMap()
        sourceRecord["transaction_type"] = invalidTransactionType

        val reportId = UUID.randomUUID()
        val result = parser.parseCSVTransactionRecord(reportId, sourceRecord)

        assertInvalidRecord(
            expectedValidTransactionRecord(reportId).copy(transactionType = null),
            result,
            "transaction_type must be one of the following values: [PAYMENT], received: '$invalidTransactionType'",
        )
    }

    @ParameterizedTest
    @ValueSource(strings = ["", "PROCESSED"])
    fun `GIVEN a valid SHOP record with either an empty or invalid transaction_status, WHEN the parser parses the record, THEN it returns a TransactionRecord with the corresponding field unset and a validation error identifying the error`(invalidTransactionStatus: String) {
        val sourceRecord = validShopRecord().toMutableMap()
        sourceRecord["transaction_status"] = invalidTransactionStatus

        val reportId = UUID.randomUUID()
        val result = parser.parseCSVTransactionRecord(reportId, sourceRecord)

        assertInvalidRecord(
            expectedValidTransactionRecord(reportId).copy(transactionStatus = null),
            result,
            "transaction_status must be one of the following values: [PENDING, COMPLETED], received: '$invalidTransactionStatus'",
        )
    }

    @ParameterizedTest
    @ValueSource(strings = ["", "-4.00", "100", "100.2", "0.399", "abc"])
    fun `GIVEN a valid SHOP record with either an empty or invalid amount, WHEN the parser parses the record, THEN it returns a TransactionRecord with the corresponding field unset and a validation error identifying the error`(invalidAmount: String) {
        val sourceRecord = validShopRecord().toMutableMap()
        sourceRecord["amount"] = invalidAmount

        val reportId = UUID.randomUUID()
        val result = parser.parseCSVTransactionRecord(reportId, sourceRecord)

        assertInvalidRecord(
            expectedValidTransactionRecord(reportId).copy(transactionAmount = null),
            result,
            "amount must be a decimal number with two(2) decimal places, received: '$invalidAmount'",
        )
    }

    @Test
    fun `GIVEN a SHOP record with an amount that exceeds the supported Long range, WHEN parsed, THEN it retains other data and reports the amount error`() {
        val sourceRecord = validShopRecord().toMutableMap().apply {
            this["amount"] = "92233720368547758.08"
        }
        val reportId = UUID.randomUUID()
        val actual = parser.parseCSVTransactionRecord(reportId, sourceRecord)

        assertInvalidRecord(
            expectedValidTransactionRecord(reportId).copy(transactionAmount = null),
            actual,
            "amount exceeds the maximum supported amount, received: '92233720368547758.08'",
        )
    }

    @ParameterizedTest
    @ValueSource(strings = ["", "USD"])
    fun `GIVEN a valid SHOP record with either an empty or invalid currency, WHEN the parser parses the record, THEN it returns a TransactionRecord with the corresponding field unset and a validation error identifying the error`(invalidCurrency: String) {
        val sourceRecord = validShopRecord().toMutableMap()
        sourceRecord["currency"] = invalidCurrency

        val reportId = UUID.randomUUID()
        val result = parser.parseCSVTransactionRecord(reportId, sourceRecord)

        assertInvalidRecord(
            expectedValidTransactionRecord(reportId).copy(transactionCurrency = null),
            result,
            "currency must be one of the following values: [AUD], received: '$invalidCurrency'",
        )
    }
}
