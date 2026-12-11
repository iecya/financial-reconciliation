package io.github.iecya.reconciliation.domain

import java.util.UUID

class FinancialTransaction(private val transactionReference: String) {
    private var version = 0
    private var transactionId: UUID = UUID.randomUUID()
    private lateinit var status: TransactionStatus
    private var shopRecordStatus: RecordTransactionStatus? = null
    private var shopRecordAmount: Long? = null
    private var ppRecordStatus: RecordTransactionStatus? = null
    private var ppRecordAmount: Long? = null
    private var processRecord = true
    private val pendingTransactions = mutableListOf<Transaction>()

    internal fun load(transaction: Transaction): FinancialTransaction = this.apply(transaction)

    private fun apply(transaction: Transaction): FinancialTransaction {
        this.transactionId = transaction.financialTransactionId
        this.status = transaction.transactionStatus
        this.shopRecordStatus = transaction.shopRecordStatus
        this.shopRecordAmount = transaction.shopRecordAmount
        this.ppRecordStatus = transaction.ppRecordStatus
        this.ppRecordAmount = transaction.ppRecordAmount
        this.version = transaction.version
        return this
    }

    internal fun getPendingTransactions(): List<Transaction> = this.pendingTransactions.toList()
    internal fun clearPendingTransactions() = this.pendingTransactions.clear()

    private fun validateFinancialRecords(): Boolean = shopRecordAmount == null || ppRecordAmount == null || shopRecordAmount == ppRecordAmount

    private fun updateTransactionStatus() {
        val validFinancialDetails = validateFinancialRecords()
        if (!validFinancialDetails) {
            status = TransactionStatus.MISMATCHED
            return
        }
        when(shopRecordStatus to ppRecordStatus) {
            null to RecordTransactionStatus.PENDING,
            null to RecordTransactionStatus.COMPLETED -> status = TransactionStatus.MISSING

            RecordTransactionStatus.PENDING to null,
            RecordTransactionStatus.COMPLETED to null -> status = TransactionStatus.UNMATCHED

            RecordTransactionStatus.PENDING to RecordTransactionStatus.PENDING -> status = TransactionStatus.PENDING
            RecordTransactionStatus.COMPLETED to RecordTransactionStatus.COMPLETED -> status = TransactionStatus.MATCHED
            RecordTransactionStatus.PENDING to RecordTransactionStatus.COMPLETED,
            RecordTransactionStatus.COMPLETED to RecordTransactionStatus.PENDING -> status = TransactionStatus.PENDING

        }
    }

    private fun updateRecords(record: TransactionRecord) {
        when (record.source) {
            RecordSource.PP -> {
                if (record.transactionStatus == RecordTransactionStatus.PENDING && this.ppRecordStatus == RecordTransactionStatus.COMPLETED) {
                    this.processRecord = false
                    return
                }
                this.ppRecordStatus = record.transactionStatus
                this.ppRecordAmount = record.transactionAmount
            }
            RecordSource.SHOP -> {
                if (record.transactionStatus == RecordTransactionStatus.PENDING && this.shopRecordStatus == RecordTransactionStatus.COMPLETED) {
                    this.processRecord = false
                    return
                }
                this.shopRecordStatus = record.transactionStatus
                this.shopRecordAmount = record.transactionAmount
            }
        }
    }

    internal fun update(record: TransactionRecord) {
        updateRecords(record)
        if (!this.processRecord) return
        updateTransactionStatus()
        val transaction = Transaction(
            financialTransactionId = this.transactionId,
            transactionReference = transactionReference,
            transactionStatus = this.status,
            shopRecordStatus = this.shopRecordStatus,
            shopRecordAmount = this.shopRecordAmount,
            ppRecordStatus = this.ppRecordStatus,
            ppRecordAmount = this.ppRecordAmount,
            version = this.version + 1,

        )

        this.processTransaction(transaction)
    }

    private fun processTransaction(transaction: Transaction) {
        this.pendingTransactions.add(transaction)
        this.apply(transaction)
    }
}