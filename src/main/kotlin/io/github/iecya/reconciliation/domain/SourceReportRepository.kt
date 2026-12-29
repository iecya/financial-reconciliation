package io.github.iecya.reconciliation.domain

import java.util.UUID

interface SourceReportRepository {
    fun saveReport(report: SourceReport)
    fun loadProcessedReportBySourceSha(source: SourceId, sha: String): SourceReport?
    fun saveSourceRecords(records: List<SourceRecord>)
    fun updateReportStatus(reportId: UUID, status: SourceReportStatus, errorMessage: String? = null)
    fun loadValidReportRecords(reportId: UUID): List<SourceRecord>
}