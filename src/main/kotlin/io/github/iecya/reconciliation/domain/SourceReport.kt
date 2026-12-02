package io.github.iecya.reconciliation.domain

import java.time.Instant
import java.util.UUID

enum class SourceFileFormat { CSV }

enum class SourceReportStatus { RECEIVED, REJECTED, PROCESSING, PROCESSED, FAILED }

data class SourceReport(
    val source: SourceId,
    val internalId: UUID,
    val externalId: String,
    val contentHash: String,
    val filename: String,
    val fileFormat: SourceFileFormat,
    val receivedAt: Instant,
    val status: SourceReportStatus = SourceReportStatus.RECEIVED,
    val processingStartTime: Instant? = null,
    val processingEndTime: Instant? = null,
    val errorMessage: String? = null,
)
