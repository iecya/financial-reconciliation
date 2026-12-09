package io.github.iecya.reconciliation.domain

class RecordHandler(private val repository: FinancialTransactionRepository) {
    fun handleRecord(record: TransactionRecord) {
        val transactionRef = record.transactionReference
        if (transactionRef.isNullOrBlank()) return
        val financialTransaction = repository.loadFinancialTransaction(record.transactionReference)
        financialTransaction.update(record)
        repository.saveFinancialTransaction(financialTransaction)
        financialTransaction.clearPendingTransactions()
    }
}