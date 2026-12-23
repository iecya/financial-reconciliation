package io.github.iecya.reconciliation.domain

import java.util.UUID

class TransactionNotFoundException(transactionReference: String):
    IllegalArgumentException("Financial Transaction with transaction reference '$transactionReference' does not exist")

class FinancialTransactionIdentityConflictException(financialTransactionId: UUID, transactionReference: String):
    IllegalStateException("Financial transaction id '$financialTransactionId' and reference '$transactionReference' do not identify the same existing transaction")

class InvalidTransactionCountException(reportId: UUID, expectedCount: Long, actualCount: Long):
    IllegalStateException("Report id $reportId has an invalid transaction count. Expected number of transactions: $expectedCount, actual: $actualCount")