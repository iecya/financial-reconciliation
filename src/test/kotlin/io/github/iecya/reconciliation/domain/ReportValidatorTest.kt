package io.github.iecya.reconciliation.domain

import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ReportValidatorTest {

    @Test
    fun `GIVEN a source report containing all mandatory column headers, WHEN its structure is validated, THEN validation succeeds`() {
        val reportValidator = ReportValidator()
        val requiredColumns = listOf("transaction_id", "amount", "currency")
        val actualColumns = listOf("transaction_id", "amount", "currency")
        val result = reportValidator.validate(actualColumns, requiredColumns)
        assertTrue(result.isValid) { "Expected validation to succeed when all mandatory columns are present" }
        assertTrue(result.missingColumns.isEmpty()) { "Expected no missing columns when all mandatory columns are present, but found: ${result.missingColumns}" }
    }

    @Test
    fun `GIVEN a source report missing a mandatory column header, WHEN its structure is validated, THEN validation fails`() {
        val reportValidator = ReportValidator()
        val requiredColumns = listOf("transaction_id", "amount", "currency")
        val actualColumns = listOf("transaction_id", "amount")
        val result = reportValidator.validate(actualColumns, requiredColumns)
        assertFalse(result.isValid) { "Expected validation to fail when a mandatory column is missing" }
        assertEquals(listOf("currency"), result.missingColumns) { "Expected validation to fail when a mandatory column is missing" }
    }

    @Test
    fun `GIVEN a source report containing all mandatory and additional column headers, WHEN its structure is validated, THEN validation succeeds`() {
        val reportValidator = ReportValidator()
        val requiredColumns = listOf("transaction_id", "amount", "currency")
        val actualColumns = listOf("transaction_id", "amount", "currency", "processing_date")
        val result = reportValidator.validate(actualColumns, requiredColumns)
        assertTrue(result.isValid) { "Expected validation to succeed when all mandatory columns are present" }
        assertTrue(result.missingColumns.isEmpty()) { "Expected no missing columns when all mandatory columns are present, but found: ${result.missingColumns}" }
    }

    @Test
    fun `GIVEN a source report missing multiple mandatory column headers, WHEN its structure is validated, THEN validation fails and identifies all missing columns`() {
        val reportValidator = ReportValidator()
        val requiredColumns = listOf("transaction_id", "amount", "currency")
        val actualColumns = listOf("transaction_id")
        val result = reportValidator.validate(actualColumns, requiredColumns)
        assertFalse(result.isValid) { "Expected validation to fail when a mandatory column is missing" }
        assertEquals(listOf("currency", "amount").sorted(), result.missingColumns.sorted()) {
            "Expected 'currency' and 'amount' to be reported as missing, but found: ${result.missingColumns}"
        }
    }
}