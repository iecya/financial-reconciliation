package io.github.iecya.reconciliation.domain

class FinancialTransactionRepository(private val repository: TransactionRepository) {
    internal fun loadFinancialTransaction(transactionRef: String): FinancialTransaction {
        val financialTransaction = FinancialTransaction(transactionRef)
        return try {
            val latestTransaction = repository.loadTransaction(transactionRef)
            financialTransaction.load(latestTransaction)
        } catch (_: TransactionNotFoundException) { financialTransaction }
    }

    internal fun saveFinancialTransaction(financialTransaction: FinancialTransaction) {
        val pendingTransaction = financialTransaction.getPendingTransactions()
        repository.saveTransactions(pendingTransaction)

    }
}