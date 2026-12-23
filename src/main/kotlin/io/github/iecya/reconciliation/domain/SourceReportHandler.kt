package io.github.iecya.reconciliation.domain

import io.github.iecya.reconciliation.adapters.outbound.CSVReader
import io.github.iecya.reconciliation.adapters.outbound.ReportContentHasher
import java.util.UUID

class SourceReportHandler(private val repository: SourceReportRepository) {
    fun handle(command: SourceReportCommand) {
        val schema = SourceReportSchemas.forSource(command.source)
        val headers = CSVReader().getHeaders(command.filepath)
        val validationResult = ReportValidator().validate(headers, schema.requiredColumns)
        val reportHash = ReportContentHasher().hashNormalizedContent(command.filepath)
        val report = SourceReport(
            source = command.source,
            internalId = UUID.randomUUID(),
            externalId = command.externalReportId,
            contentHash = reportHash,
            filename = command.filename,
            fileFormat = command.fileFormat,
            receivedAt = command.receivedAt,
            status = if (validationResult.isValid) SourceReportStatus.RECEIVED else SourceReportStatus.REJECTED,
            errorMessage = if (validationResult.isValid) null else
                "Missing required columns: ${validationResult.missingColumns.joinToString(", ")}",
        )
        repository.saveReport(report)

    }
}
