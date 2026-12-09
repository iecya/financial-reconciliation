package io.github.iecya.reconciliation.domain

interface TransactionRepository {
    fun loadTransaction(transactionReference: String): Transaction
    fun saveTransactions(transactions: List<Transaction>)
}