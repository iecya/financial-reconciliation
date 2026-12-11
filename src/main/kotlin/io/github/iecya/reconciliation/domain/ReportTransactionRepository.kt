package io.github.iecya.reconciliation.domain

import java.time.LocalDate

interface ReportTransactionRepository {
    fun loadReportTransactions(startDate: LocalDate, endDate: LocalDate): List<ReportTransaction>
}