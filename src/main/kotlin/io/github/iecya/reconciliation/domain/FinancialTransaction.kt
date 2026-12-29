package io.github.iecya.reconciliation.domain

import java.time.LocalDate
import java.util.UUID

class FinancialTransaction(private val transactionReference: String) {
    private var version = 0
    private var transactionId: UUID = UUID.randomUUID()
    private lateinit var status: TransactionStatus
    private var shopRecordStatus: RecordTransactionStatus? = null
    private var shopRecordAmount: Long? = null
    private var shopRecordTransactionDate: LocalDate? = null
    private var ppRecordStatus: RecordTransactionStatus? = null
    private var ppRecordAmount: Long? = null
    private var ppRecordTransactionDate: LocalDate? = null
    private val pendingTransactions = mutableListOf<Transaction>()

    internal fun load(transaction: Transaction): FinancialTransaction = this.apply(transaction)

    private fun apply(transaction: Transaction): FinancialTransaction {
        this.transactionId = transaction.financialTransactionId
        this.status = transaction.transactionStatus
        this.shopRecordStatus = transaction.shopRecordStatus
        this.shopRecordAmount = transaction.shopRecordAmount
        this.shopRecordTransactionDate = transaction.shopRecordTransactionDate
        this.ppRecordStatus = transaction.ppRecordStatus
        this.ppRecordAmount = transaction.ppRecordAmount
        this.ppRecordTransactionDate = transaction.ppRecordTransactionDate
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

    private fun isStatusRegression(currentStatus: RecordTransactionStatus?, record: TransactionRecord): Boolean =
        record.transactionStatus == RecordTransactionStatus.PENDING && currentStatus == RecordTransactionStatus.COMPLETED

    private fun isSameRecord(record: TransactionRecord): Boolean {
        return when (record.source) {
            RecordSource.PP -> {
                this.ppRecordStatus == record.transactionStatus &&
                this.ppRecordAmount == record.transactionAmount &&
                this.ppRecordTransactionDate == record.transactionDate
            }
            RecordSource.SHOP -> {
                this.shopRecordStatus == record.transactionStatus &&
                this.shopRecordAmount == record.transactionAmount &&
                this.shopRecordTransactionDate == record.transactionDate
            }
        }
    }

    private fun updateRecords(record: TransactionRecord): Boolean {
        if (isSameRecord(record)) return false
        when (record.source) {
            RecordSource.PP -> {
                if (isStatusRegression(this.ppRecordStatus, record)) return false
                this.ppRecordStatus = record.transactionStatus
                this.ppRecordAmount = record.transactionAmount
                this.ppRecordTransactionDate = record.transactionDate
            }
            RecordSource.SHOP -> {
                if (isStatusRegression(this.shopRecordStatus, record)) return false
                this.shopRecordStatus = record.transactionStatus
                this.shopRecordAmount = record.transactionAmount
                this.shopRecordTransactionDate = record.transactionDate
            }
        }
        return true
    }

    internal fun update(record: TransactionRecord) {
        if (!updateRecords(record)) return
        updateTransactionStatus()
        val transaction = Transaction(
            financialTransactionId = this.transactionId,
            transactionReference = transactionReference,
            transactionStatus = this.status,
            shopRecordStatus = this.shopRecordStatus,
            shopRecordAmount = this.shopRecordAmount,
            shopRecordTransactionDate = this.shopRecordTransactionDate,
            ppRecordStatus = this.ppRecordStatus,
            ppRecordAmount = this.ppRecordAmount,
            ppRecordTransactionDate = this.ppRecordTransactionDate,
            version = this.version + 1,
        )

        this.processTransaction(transaction)
    }

    private fun processTransaction(transaction: Transaction) {
        this.pendingTransactions.add(transaction)
        this.apply(transaction)
    }
}
