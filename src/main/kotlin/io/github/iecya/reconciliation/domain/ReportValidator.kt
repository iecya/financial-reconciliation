package io.github.iecya.reconciliation.domain

data class ReportValidationResult(
    val missingColumns: List<String>
) {
    val isValid: Boolean
        get() = missingColumns.isEmpty()
}

class ReportValidator {
    fun validate(reportColumns: List<String>, requiredColumns: List<String>): ReportValidationResult {
        val missingColumns = requiredColumns.filterNot { reportColumns.contains(it) }
        return ReportValidationResult(missingColumns = missingColumns.toList())
    }
}