package io.github.iecya.reconciliation.domain

import java.time.LocalDate

class InMemoryRepository(): TransactionRepository, ReportTransactionRepository {
    private val financialTransactionsLedger = mutableMapOf<String, MutableList<Transaction>>()
    private val reportTransactionsLedger = mutableListOf<ReportTransaction>()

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

    override fun loadReportTransactions(startDate: LocalDate, endDate: LocalDate): List<ReportTransaction> {
        return reportTransactionsLedger.filter { it.transactionDate in startDate..endDate }
    }

    internal fun injectTransaction(transaction: Transaction) = financialTransactionsLedger.put(transaction.transactionReference, mutableListOf(transaction))
    internal fun injectReportTransactions(transactions: List<ReportTransaction>) {
        reportTransactionsLedger.addAll(transactions)
    }
}
