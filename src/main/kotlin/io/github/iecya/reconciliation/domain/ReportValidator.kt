package io.github.iecya.reconciliation.domain

class ReportValidator {
    fun validate(reportColumns: List<String>, requiredColumns: List<String>): Boolean {
        return reportColumns.containsAll(requiredColumns)
    }
}