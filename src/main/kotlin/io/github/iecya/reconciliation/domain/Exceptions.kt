package io.github.iecya.reconciliation.domain

import java.util.UUID

class TransactionNotFoundException(transactionReference: String):
    IllegalArgumentException("Financial transaction reference '$transactionReference' does not exist.")

class FinancialTransactionNotFoundException(financialTransactionId: UUID):
    IllegalArgumentException("Financial transaction id '$financialTransactionId' does not exist.")

class FinancialTransactionIdentityConflictException(financialTransactionId: UUID, transactionReference: String):
    IllegalStateException("Financial transaction id '$financialTransactionId' and reference '$transactionReference' belong to different transactions.")

class InvalidTransactionVersionException(transaction: Transaction):
    IllegalArgumentException("Financial transaction id '${transaction.financialTransactionId}' has version ${transaction.version}; the version must be at least 1.")

class InvalidSourceRecordException(source: String, transaction: Transaction):
    IllegalArgumentException("The $source record for financial transaction id '${transaction.financialTransactionId}' and reference '${transaction.transactionReference}' is incomplete; provide its status, amount, and date together.")

class MissingSourceRecordException(transaction: Transaction):
    IllegalArgumentException("Financial transaction id '${transaction.financialTransactionId}' and reference '${transaction.transactionReference}' do not include a SHOP or PP record.")

class InvalidTransactionReferenceException(transaction: Transaction):
    IllegalArgumentException("Financial transaction id '${transaction.financialTransactionId}' has a blank reference; provide a non-blank valid transaction reference.")

class InvalidTransactionCountException(reportId: UUID, expectedCount: Long, actualCount: Long):
    IllegalStateException("Report '$reportId' contains $actualCount transactions; expected $expectedCount.")

class ConcurrencyViolationException(transaction: Transaction):
    IllegalStateException("Version ${transaction.version} already exists for financial transaction id '${transaction.financialTransactionId}' and reference '${transaction.transactionReference}'.")
