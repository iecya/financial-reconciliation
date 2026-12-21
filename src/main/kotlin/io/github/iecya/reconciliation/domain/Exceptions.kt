package io.github.iecya.reconciliation.domain

import java.util.UUID

class TransactionNotFoundException(transactionReference: String):
    IllegalArgumentException("Financial Transaction with transaction reference '$transactionReference' does not exist")

class InvalidTransactionCountException(reportId: UUID, expectedCount: Long, actualCount: Long):
    IllegalArgumentException("Report id $reportId has an invalid transaction count. Expected number of transactions: $expectedCount, actual: $actualCount")