package io.github.iecya.reconciliation.domain

interface TransactionRepository {
    fun loadTransaction(transactionReference: String): Transaction
    fun loadTransactionVersion(transactionReference: String, version: Int): Transaction
    fun saveTransactions(transactions: List<Transaction>)
}