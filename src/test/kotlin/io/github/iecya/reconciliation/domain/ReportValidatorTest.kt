package io.github.iecya.reconciliation.domain

import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ReportValidatorTest {

    @Test
    fun `GIVEN a source report containing all mandatory column headers, WHEN its structure is validated, THEN validation succeeds`() {
        val reportValidator = ReportValidator()
        val requiredColumns = listOf("transaction_id", "amount", "currency")
        val actualColumns = listOf("transaction_id", "amount", "currency")
        assertTrue(reportValidator.validate(actualColumns, requiredColumns)) { "Error validating report" }
    }
}