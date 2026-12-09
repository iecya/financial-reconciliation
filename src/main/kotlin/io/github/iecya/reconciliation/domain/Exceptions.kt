package io.github.iecya.reconciliation.domain

class TransactionNotFoundException(transactionReference: String):
    IllegalArgumentException("Financial Transaction with transaction reference '$transactionReference' does not exist")