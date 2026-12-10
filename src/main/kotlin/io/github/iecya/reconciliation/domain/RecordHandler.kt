package io.github.iecya.reconciliation.domain

class RecordHandler(private val repository: FinancialTransactionRepository) {
    // RecordHandler processes validated TransactionRecords only.
    // TODO: Implement upstream SourceRecord validation,
    // persistence and conversion as part of report processing.
    fun handleRecord(record: TransactionRecord) {
        val transactionRef = record.transactionReference
        if (transactionRef.isBlank()) return
        val financialTransaction = repository.loadFinancialTransaction(record.transactionReference)
        financialTransaction.update(record)
        repository.saveFinancialTransaction(financialTransaction)
        financialTransaction.clearPendingTransactions()
    }
}