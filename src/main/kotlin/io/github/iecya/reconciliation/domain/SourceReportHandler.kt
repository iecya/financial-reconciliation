package io.github.iecya.reconciliation.domain

import io.github.iecya.reconciliation.adapters.outbound.ReportContentHasher
import java.util.UUID

class SourceReportHandler(private val repository: SourceReportRepository) {
    fun handle(command: SourceReportCommand) {
        val reportHash = ReportContentHasher().hashNormalizedContent(command.filepath)
        val report = SourceReport(
            source = command.source,
            internalId = UUID.randomUUID(),
            externalId = command.externalReportId,
            contentHash = reportHash,
            filename = command.filename,
            fileFormat = command.fileFormat,
            receivedAt = command.receivedAt,
            status = SourceReportStatus.RECEIVED,
        )
        repository.saveReport(report)

    }
}