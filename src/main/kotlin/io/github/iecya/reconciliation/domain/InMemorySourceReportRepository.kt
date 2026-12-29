package io.github.iecya.reconciliation.domain

import java.time.Instant
import java.util.UUID

class InMemorySourceReportRepository : SourceReportRepository {
    private val reports = mutableListOf<SourceReport>()
    private val sourceRecords = mutableListOf<SourceRecord>()

    override fun saveReport(report: SourceReport) {
        reports.add(report)
    }

    override fun saveSourceRecords(records: List<SourceRecord>) {
        sourceRecords.addAll(records)
    }

    override fun updateReportStatus(reportId: UUID, status: SourceReportStatus, errorMessage: String?) {
        val reportIndex = reports.indexOfFirst { it.internalId == reportId }
        require(reportIndex >= 0) { "Source report with id '$reportId' does not exist" }
        val report = reports[reportIndex]
        reports[reportIndex] = report.copy(
            status = status,
            processingStartTime = if (status == SourceReportStatus.PROCESSING) Instant.now() else report.processingStartTime,
            processingEndTime = if (status in listOf(SourceReportStatus.PROCESSED, SourceReportStatus.FAILED)) Instant.now() else report.processingEndTime,
            errorMessage = errorMessage ?: report.errorMessage
        )
    }

    override fun loadValidReportRecords(reportId: UUID): List<SourceRecord> = sourceRecords.filter { it.sourceReportId == reportId && it.validationErrors.isEmpty() }.toList()

    override fun loadProcessedReportBySourceSha(source: SourceId, sha: String): SourceReport? = reports.firstOrNull { it.source == source && it.contentHash == sha && it.status == SourceReportStatus.PROCESSED }

    internal fun getReports(): List<SourceReport> = reports.toList()

    internal fun injectReport(report: SourceReport) {
        reports.add(report)
    }

    internal fun injectRecords(records: List<SourceRecord>) {
        sourceRecords.addAll(records)
    }

    internal fun getSourceRecords(): List<SourceRecord> = sourceRecords.toList()
}
