package io.github.iecya.reconciliation.domain

interface SourceReportRepository {
    fun saveReport(report: SourceReport)
}