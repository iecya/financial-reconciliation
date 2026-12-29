package io.github.iecya.reconciliation.domain

import java.util.UUID

class SourceRecordReconciliationHandler(
    private val repository: SourceReportRepository,
    private val recordHandler: RecordHandler
) {
    fun handle(reportId: UUID) {
        val validRecords = repository.loadValidReportRecords(reportId)
        for (record in validRecords) {
            recordHandler.handleRecord(
                TransactionRecord(
                    source = record.source,
                    transactionReference = record.transactionReference!!,
                    transactionStatus = record.transactionStatus!!,
                    transactionAmount = record.transactionAmount!!,
                    transactionCurrency = record.transactionCurrency!!,
                    transactionDate = record.transactionDate!!
                )
            )
        }
    }

}