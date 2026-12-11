package io.github.iecya.reconciliation.domain

class ReportQueryHandler(private val repository: ReportTransactionRepository) {
    fun handle(reportQuery: ReportQuery): ReconciliationReport {
        val report = ReconciliationReportGenerator(reportQuery.reportName, reportQuery.startDate, reportQuery.endDate)
        val transactions = repository.loadReportTransactions(reportQuery.startDate, reportQuery.endDate)
        return report.generate(transactions)
    }
}