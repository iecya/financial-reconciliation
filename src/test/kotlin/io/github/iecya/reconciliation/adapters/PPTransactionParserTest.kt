package io.github.iecya.reconciliation.adapters

import io.github.iecya.reconciliation.domain.RecordCurrency
import io.github.iecya.reconciliation.domain.RecordSource
import io.github.iecya.reconciliation.domain.SourceRecord
import io.github.iecya.reconciliation.domain.RecordTransactionStatus
import io.github.iecya.reconciliation.domain.RecordType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import java.time.LocalDate
import java.util.UUID

class PPTransactionParserTest {
    private val parser = PPTransactionParser()

    private fun validPPRecord(): Map<String, String> = mapOf(
        "Event ID" to "EVT-80001",
        "Merchant Reference" to "PAY-10001",
        "Event Date" to "01/11/2026",
        "Settlement Date" to "03/11/2026",
        "Event Type" to "SALE",
        "Event Status" to "SETTLED",
        "Gross Amount" to "12999",
        "Currency Code" to "AUD",
        "Processing Fee" to "350",
        "Net Amount" to "12649",
    )

    private fun expectedValidTransactionRecord(reportId: UUID) = SourceRecord(
        internalRecordId = UUID.randomUUID(),
        sourceReportId = reportId,
        source = RecordSource.PP,
        externalTransactionId = "EVT-80001",
        transactionReference = "PAY-10001",
        transactionStatus = RecordTransactionStatus.COMPLETED,
        transactionDate = LocalDate.of(2026, 11, 1),
        transactionProcessingDate = LocalDate.of(2026, 11, 3),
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
        "PAY-10001, SETTLED, 12999, 12999",
        "'   PAY-10002  ', PENDING, 0, 0",
    )
    fun `GIVEN a valid PP record with different valid values, WHEN the parser parses it, THEN it returns the normalised TransactionRecord with no validation errors`(
        merchantReference: String,
        eventStatus: PPEventStatus,
        grossAmount: String,
        expectedAmount: Long,
    ) {
        val sourceRecord = validPPRecord().toMutableMap().apply {
            this["Merchant Reference"] = merchantReference
            this["Event Status"] = eventStatus.name
            this["Gross Amount"] = grossAmount
        }.mapValues { (_, value) -> " $value " }
        val reportId = UUID.randomUUID()
        val expected = expectedValidTransactionRecord(reportId).copy(
            transactionReference = merchantReference.trim(),
            transactionStatus = when (eventStatus) {
                PPEventStatus.PENDING -> RecordTransactionStatus.PENDING
                PPEventStatus.SETTLED -> RecordTransactionStatus.COMPLETED
            },
            transactionAmount = expectedAmount,
        )
        val actual = parser.parseCSVTransactionRecord(reportId, sourceRecord)

        assertEquals(expected, actual.copy(internalRecordId = expected.internalRecordId))
    }

    @ParameterizedTest
    @ValueSource(strings = ["Event ID", "Merchant Reference"])
    fun `GIVEN a valid PP record with either required identifier empty, WHEN parsed, THEN it retains the other data and reports the required-field error`(column: String) {
        val sourceRecord = validPPRecord().toMutableMap().apply { this[column] = "" }
        val reportId = UUID.randomUUID()
        val expected = when (column) {
            "Event ID" -> expectedValidTransactionRecord(reportId).copy(externalTransactionId = null)
            "Merchant Reference" -> expectedValidTransactionRecord(reportId).copy(transactionReference = null)
            else -> error("Unexpected column: $column")
        }
        val actual = parser.parseCSVTransactionRecord(reportId, sourceRecord)

        assertInvalidRecord(expected, actual, "$column is required")
    }

    @ParameterizedTest
    @ValueSource(strings = ["Event ID", "Merchant Reference", "Event Date", "Event Type", "Event Status", "Gross Amount", "Currency Code"])
    fun `GIVEN a PP record missing a required key, WHEN parsed, THEN it retains other data and records a validation error`(column: String) {
        val sourceRecord = validPPRecord().toMutableMap().apply { remove(column) }
        val reportId = UUID.randomUUID()
        val (expected, error) = when (column) {
            "Event ID" -> expectedValidTransactionRecord(reportId).copy(externalTransactionId = null) to "$column is required"
            "Merchant Reference" -> expectedValidTransactionRecord(reportId).copy(transactionReference = null) to "$column is required"
            "Event Date" -> expectedValidTransactionRecord(reportId).copy(transactionDate = null) to
                "Event Date must be a valid date in dd/MM/yyyy format, received: ''"
            "Event Type" -> expectedValidTransactionRecord(reportId).copy(transactionType = null) to
                "Event Type must be one of the following values: [SALE], received: ''"
            "Event Status" -> expectedValidTransactionRecord(reportId).copy(transactionStatus = null) to
                "Event Status must be one of the following values: [PENDING, SETTLED], received: ''"
            "Gross Amount" -> expectedValidTransactionRecord(reportId).copy(transactionAmount = null) to
                "Gross Amount must be a non-decimal integer, received: ''"
            "Currency Code" -> expectedValidTransactionRecord(reportId).copy(transactionCurrency = null) to
                "Currency Code must be one of the following values: [AUD], received: ''"
            else -> error("Unexpected column: $column")
        }
        val actual = parser.parseCSVTransactionRecord(reportId, sourceRecord)

        assertInvalidRecord(expected, actual, error)
    }

    @ParameterizedTest
    @ValueSource(strings = ["", "31/11/2026", "2026-11-01"])
    fun `GIVEN a valid PP record with an invalid Event Date, WHEN parsed, THEN it retains other data and reports the date error`(invalidDate: String) {
        val sourceRecord = validPPRecord().toMutableMap().apply { this["Event Date"] = invalidDate }
        val reportId = UUID.randomUUID()
        val actual = parser.parseCSVTransactionRecord(reportId, sourceRecord)

        assertInvalidRecord(
            expectedValidTransactionRecord(reportId).copy(transactionDate = null),
            actual,
            "Event Date must be a valid date in dd/MM/yyyy format, received: '$invalidDate'",
        )
    }

    @ParameterizedTest
    @ValueSource(strings = ["31/11/2026", "2026-11-03"])
    fun `GIVEN a valid PP record with an invalid optional Settlement Date, WHEN parsed, THEN it retains other data and reports the date error`(invalidDate: String) {
        val sourceRecord = validPPRecord().toMutableMap().apply { this["Settlement Date"] = invalidDate }
        val reportId = UUID.randomUUID()
        val actual = parser.parseCSVTransactionRecord(reportId, sourceRecord)

        assertInvalidRecord(
            expectedValidTransactionRecord(reportId).copy(transactionProcessingDate = null),
            actual,
            "Settlement Date must be a valid date in dd/MM/yyyy format, received: '$invalidDate'",
        )
    }

    @ParameterizedTest
    @ValueSource(strings = ["", "INVALID"])
    fun `GIVEN a valid PP record with an invalid Event Type, WHEN parsed, THEN it retains other data and reports the allowed values`(invalidType: String) {
        val sourceRecord = validPPRecord().toMutableMap().apply { this["Event Type"] = invalidType }
        val reportId = UUID.randomUUID()
        val actual = parser.parseCSVTransactionRecord(reportId, sourceRecord)

        assertInvalidRecord(
            expectedValidTransactionRecord(reportId).copy(transactionType = null),
            actual,
            "Event Type must be one of the following values: [SALE], received: '$invalidType'",
        )
    }

    @ParameterizedTest
    @ValueSource(strings = ["", "COMPLETED", "FAILED"])
    fun `GIVEN a valid PP record with an invalid Event Status, WHEN parsed, THEN it retains other data and reports the allowed values`(invalidStatus: String) {
        val sourceRecord = validPPRecord().toMutableMap().apply { this["Event Status"] = invalidStatus }
        val reportId = UUID.randomUUID()
        val actual = parser.parseCSVTransactionRecord(reportId, sourceRecord)

        assertInvalidRecord(
            expectedValidTransactionRecord(reportId).copy(transactionStatus = null),
            actual,
            "Event Status must be one of the following values: [PENDING, SETTLED], received: '$invalidStatus'",
        )
    }

    @ParameterizedTest
    @ValueSource(strings = ["", "-1", "1.00", "abc"])
    fun `GIVEN a valid PP record with an invalid Gross Amount, WHEN parsed, THEN it retains other data and reports the amount error`(invalidAmount: String) {
        val sourceRecord = validPPRecord().toMutableMap().apply { this["Gross Amount"] = invalidAmount }
        val reportId = UUID.randomUUID()
        val actual = parser.parseCSVTransactionRecord(reportId, sourceRecord)

        assertInvalidRecord(
            expectedValidTransactionRecord(reportId).copy(transactionAmount = null),
            actual,
            "Gross Amount must be a non-decimal integer, received: '$invalidAmount'",
        )
    }

    @Test
    fun `GIVEN a PP record with a Gross Amount that exceeds the supported Long range, WHEN parsed, THEN it retains other data and reports the amount error`() {
        val sourceRecord = validPPRecord().toMutableMap().apply {
            this["Gross Amount"] = "9223372036854775808"
        }
        val reportId = UUID.randomUUID()
        val actual = parser.parseCSVTransactionRecord(reportId, sourceRecord)

        assertInvalidRecord(
            expectedValidTransactionRecord(reportId).copy(transactionAmount = null),
            actual,
            "Gross Amount exceeds the maximum supported amount, received: '9223372036854775808'",
        )
    }

    @ParameterizedTest
    @ValueSource(strings = ["", "USD"])
    fun `GIVEN a valid PP record with an invalid Currency Code, WHEN parsed, THEN it retains other data and reports the allowed value`(invalidCurrency: String) {
        val sourceRecord = validPPRecord().toMutableMap().apply { this["Currency Code"] = invalidCurrency }
        val reportId = UUID.randomUUID()
        val actual = parser.parseCSVTransactionRecord(reportId, sourceRecord)

        assertInvalidRecord(
            expectedValidTransactionRecord(reportId).copy(transactionCurrency = null),
            actual,
            "Currency Code must be one of the following values: [AUD], received: '$invalidCurrency'",
        )
    }

    @ParameterizedTest
    @ValueSource(strings = ["", " "])
    fun `GIVEN a valid PP record with an empty optional Settlement Date, WHEN parsed, THEN it is accepted without a validation error`(settlementDate: String) {
        val sourceRecord = validPPRecord().toMutableMap().apply { this["Settlement Date"] = settlementDate }
        val reportId = UUID.randomUUID()
        val expected = expectedValidTransactionRecord(reportId).copy(transactionProcessingDate = null)
        val actual = parser.parseCSVTransactionRecord(reportId, sourceRecord)

        assertEquals(expected, actual.copy(internalRecordId = expected.internalRecordId))
    }
}
