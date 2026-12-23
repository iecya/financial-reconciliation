package io.github.iecya.reconciliation.domain

import io.github.iecya.reconciliation.adapters.outbound.ReportContentHasher
import io.github.iecya.reconciliation.adapters.outbound.CSVReader
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import java.nio.file.Files
import java.nio.file.Path
import java.time.Instant

class SourceReportHandlerTest {
    @TempDir
    lateinit var tempDirectory: Path

    private lateinit var repository: InMemorySourceReportRepository
    private lateinit var handler: SourceReportHandler

    @BeforeEach
    fun setup() {
        repository = InMemorySourceReportRepository()
        handler = SourceReportHandler(repository, CSVReader(), ReportContentHasher())
    }

    @ParameterizedTest
    @EnumSource(SourceId::class)
    fun `GIVEN a received source report with valid structure and ingestion metadata, WHEN the handler prepares and registers it, THEN a received source report with a unique id and calculated content hash is saved`(source: SourceId) {
        val (fileContent, externalReportId) = when (source) {
            SourceId.SHOP -> "transaction_id,payment_reference,transaction_date,transaction_type,transaction_status,amount,currency\r\nTX-10001,PAY-10001,2026-11-10,PAYMENT,COMPLETED,100.00,AUD\r\n" to "SHOP-REPORT-10001"
            SourceId.PP -> "Event ID,Merchant Reference,Event Date,Event Type,Event Status,Gross Amount,Currency Code\r\nEV-10001,PAY-10001,10/11/2026,SALE,SETTLED,10000,AUD\r\n" to "PP-REPORT-10001"
        }
        val filename = "${source.name.lowercase()}-report.csv"
        val filepath = tempDirectory.resolve(filename)
        Files.writeString(filepath, fileContent)
        val receivedAt = Instant.parse("2026-12-23T08:00:00Z")
        val command = SourceReportCommand(
            source = source,
            externalReportId = externalReportId,
            filepath = filepath,
            filename = filename,
            fileFormat = SourceFileFormat.CSV,
            receivedAt = receivedAt,
        )

        handler.handle(command)

        val savedReports = repository.getReports()
        assertEquals(1, savedReports.size)
        val savedReport = savedReports.single()
        assertEquals(source, savedReport.source)
        assertEquals(externalReportId, savedReport.externalId)
        assertEquals(ReportContentHasher().hashNormalizedContent(filepath), savedReport.contentHash)
        assertEquals(filename, savedReport.filename)
        assertEquals(SourceFileFormat.CSV, savedReport.fileFormat)
        assertEquals(receivedAt, savedReport.receivedAt)
        assertEquals(SourceReportStatus.RECEIVED, savedReport.status)
        assertNotNull(savedReport.internalId)
    }

    @ParameterizedTest
    @EnumSource(SourceId::class)
    fun `GIVEN a received source report missing required columns, WHEN the handler prepares and registers it, THEN the report is rejected with source-specific missing columns in the validation reason`(source: SourceId) {
        val (fileContent, missingColumns) = when (source) {
            SourceId.SHOP -> "payment_reference,transaction_date\r\nPAY-10001,2026-11-10\r\n" to listOf(
                "transaction_id",
                "transaction_type",
                "transaction_status",
                "amount",
                "currency",
            )
            SourceId.PP -> "Merchant Reference,Event Date\r\nPAY-10001,10/11/2026\r\n" to listOf(
                "Event ID",
                "Event Type",
                "Event Status",
                "Gross Amount",
                "Currency Code",
            )
        }
        val filename = "invalid-${source.name.lowercase()}-report.csv"
        val filepath = tempDirectory.resolve(filename)
        Files.writeString(filepath, fileContent)
        val command = SourceReportCommand(
            source = source,
            externalReportId = "${source.name}-REPORT-INVALID-10001",
            filepath = filepath,
            filename = filename,
            fileFormat = SourceFileFormat.CSV,
            receivedAt = Instant.parse("2026-12-23T08:00:00Z"),
        )

        handler.handle(command)

        val savedReports = repository.getReports()
        assertEquals(1, savedReports.size)
        val rejectedReport = savedReports.single()
        assertEquals(SourceReportStatus.REJECTED, rejectedReport.status)
        assertEquals(ReportContentHasher().hashNormalizedContent(filepath), rejectedReport.contentHash)
        assertNotNull(rejectedReport.errorMessage)
        missingColumns.forEach { missingColumn ->
            assertTrue(rejectedReport.errorMessage!!.contains(missingColumn))
        }
    }
}
