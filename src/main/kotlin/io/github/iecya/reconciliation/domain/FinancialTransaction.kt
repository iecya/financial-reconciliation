package io.github.iecya.reconciliation.domain

import java.util.UUID

class FinancialTransaction(private val transactionReference: String) {
    private var version = 0
    private var transactionId: UUID = UUID.randomUUID()
    private var status: TransactionStatus = TransactionStatus.PENDING
    private val pendingTransactions = mutableListOf<Transaction>()

    internal fun load(transaction: Transaction): FinancialTransaction = this.apply(transaction)

    private fun apply(transaction: Transaction): FinancialTransaction {
        this.transactionId = transaction.financialTransactionId
        this.status = transaction.transactionStatus
        this.version = transaction.version
        return this
    }

    internal fun getPendingTransactions(): List<Transaction> = this.pendingTransactions.toList()
    internal fun clearPendingTransactions() = this.pendingTransactions.clear()

    internal fun update(record: TransactionRecord) {
        val transaction = Transaction(
            this.transactionId,
            transactionReference,
            // TODO: determine status based on record reconciliation
            this.status,
            this.version + 1,

        )

        this.processTransaction(transaction)
    }

    private fun processTransaction(transaction: Transaction) {
        this.pendingTransactions.add(transaction)
        this.apply(transaction)
    }
}