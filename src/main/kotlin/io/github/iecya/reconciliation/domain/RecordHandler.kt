package io.github.iecya.reconciliation.domain

class RecordHandler(private val repository: FinancialTransactionRepository) {
    // TODO: this should receive a SourceRecord, validate it, store it, and, if valid, process the record
    // However, due to nullable values in the SourceRecord, this could cause issues in generating the relevant TransactionRecord
    // Consider to run validation and persistence of invalid record upstream and call the handler only for valid records
    fun handleRecord(record: TransactionRecord) {
        val transactionRef = record.transactionReference
        if (transactionRef.isBlank()) return
        val financialTransaction = repository.loadFinancialTransaction(record.transactionReference)
        financialTransaction.update(record)
        repository.saveFinancialTransaction(financialTransaction)
        financialTransaction.clearPendingTransactions()
    }
}