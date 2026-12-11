package io.github.iecya.reconciliation.domain

import java.time.LocalDate

data class ReportQuery(
    val startDate: LocalDate,
    val endDate: LocalDate,
    val reportName: String,
)
