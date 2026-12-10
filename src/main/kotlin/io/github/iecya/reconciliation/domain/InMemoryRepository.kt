package io.github.iecya.reconciliation.domain

class InMemoryRepository(): TransactionRepository {
    private val financialTransactionsLedger = mutableMapOf<String, MutableList<Transaction>>()

    override fun loadTransaction(transactionReference: String): Transaction {
        return financialTransactionsLedger[transactionReference]?.last() ?: throw TransactionNotFoundException(transactionReference)
    }

    override fun loadTransactionVersion(transactionReference: String, version: Int): Transaction {
        val transactions = financialTransactionsLedger[transactionReference] ?: throw TransactionNotFoundException(transactionReference)
        return transactions.firstOrNull { it.version == version } ?: throw TransactionNotFoundException(transactionReference)
    }

    override fun saveTransactions(transactions: List<Transaction>) {
        if (transactions.isEmpty()) return
        val transactionRef = transactions.first().transactionReference
        val financialTransactions = financialTransactionsLedger[transactionRef] ?: mutableListOf()
        transactions.forEach {
            financialTransactions.add(it)
        }
        financialTransactionsLedger[transactionRef] = financialTransactions
    }

    internal fun injectTransaction(transaction: Transaction) = financialTransactionsLedger.put(transaction.transactionReference, mutableListOf(transaction))
}