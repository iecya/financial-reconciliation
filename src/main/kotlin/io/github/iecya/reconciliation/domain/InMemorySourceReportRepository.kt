package io.github.iecya.reconciliation.domain

class InMemorySourceReportRepository : SourceReportRepository {
    private val reports = mutableListOf<SourceReport>()

    override fun saveReport(report: SourceReport) {
        reports.add(report)
    }

    internal fun getReports(): List<SourceReport> = reports.toList()
}
