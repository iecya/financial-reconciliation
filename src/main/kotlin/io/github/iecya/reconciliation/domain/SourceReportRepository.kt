package io.github.iecya.reconciliation.domain

import java.util.UUID

interface SourceReportRepository {
    fun saveReport(report: SourceReport)
    fun saveSourceRecords(records: List<SourceRecord>)
    fun updateReportStatus(reportId: UUID, status: SourceReportStatus, errorMessage: String? = null)
    fun loadReportRecords(reportId: UUID): List<SourceRecord>
}