package io.github.iecya.reconciliation.domain

import java.util.UUID

class SourceReportHandler(
    private val repository: SourceReportRepository,
    private val reader: SourceReportReader,
    private val contentHasher: SourceReportContentHasher,
    private val parser: SourceReportParser,
) {
    fun handle(command: SourceReportCommand) {
        val reportHash = contentHasher.hashNormalizedContent(command.filepath)
        if (repository.loadProcessedReportBySourceSha(command.source, reportHash) != null) return
        val schema = SourceReportSchemas.forSource(command.source)
        val headers = reader.getHeaders(command.filepath)
        val validationResult = ReportValidator().validate(headers, schema.requiredColumns)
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

        if (!validationResult.isValid) return

        repository.updateReportStatus(report.internalId, SourceReportStatus.PROCESSING)
        try {
            reader.forEachRecord(command.filepath) { row ->
                val sourceRecord = parser.parseCSVTransactionRecord(report.internalId, row)
                repository.saveSourceRecords(listOf(sourceRecord))
            }
            repository.updateReportStatus(report.internalId, SourceReportStatus.PROCESSED)

        } catch (e: Exception) {
            val errorMessage = "Failed to process source report ${report.internalId}: " + (e.message ?: "Unexpected error")
            repository.updateReportStatus(report.internalId, SourceReportStatus.FAILED, errorMessage)
        }
    }
}
