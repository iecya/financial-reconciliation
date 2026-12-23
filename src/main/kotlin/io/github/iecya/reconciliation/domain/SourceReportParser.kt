package io.github.iecya.reconciliation.domain

import java.util.UUID

interface SourceReportParser {
    fun parseCSVTransactionRecord(reportId: UUID, record: Map<String, String>): SourceRecord
}
