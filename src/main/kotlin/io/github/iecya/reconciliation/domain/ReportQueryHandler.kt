package io.github.iecya.reconciliation.domain

class ReportQueryHandler(private val repository: ReportTransactionRepository) {
    fun handle(reportQuery: ReportQuery): ReconciliationReport? {
        val transactions = repository.loadReportTransactions(reportQuery.startDate, reportQuery.endDate)
        if (transactions.isEmpty()) return null

        val report = ReconciliationReportGenerator(reportQuery.reportName, reportQuery.startDate, reportQuery.endDate)
        return report.generate(transactions)
    }
}
