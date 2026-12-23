package io.github.iecya.reconciliation.domain

import io.github.iecya.reconciliation.adapters.outbound.ReportContentHasher
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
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
        handler = SourceReportHandler(repository)
    }

    @Test
    fun `GIVEN a received source report with valid SHOP structure and ingestion metadata, WHEN the handler prepares and registers it, THEN a received source report with a unique id and calculated content hash is saved`() {
        val fileContent = "transaction_id,payment_reference,transaction_date,transaction_type,transaction_status,amount,currency\r\nTX-10001,PAY-10001,2026-11-10,PAYMENT,COMPLETED,100.00,AUD\r\n"
        val filepath = tempDirectory.resolve("report.csv")
        Files.writeString(filepath, fileContent)
        val receivedAt = Instant.parse("2026-12-23T08:00:00Z")
        val command = SourceReportCommand(
            source = SourceId.SHOP,
            externalReportId = "SHOP-REPORT-10001",
            filepath = filepath,
            filename = "shop-report.csv",
            fileFormat = SourceFileFormat.CSV,
            receivedAt = receivedAt,
        )

        handler.handle(command)

        val savedReports = repository.getReports()
        assertEquals(1, savedReports.size)
        val savedReport = savedReports.single()
        assertEquals(SourceId.SHOP, savedReport.source)
        assertEquals("SHOP-REPORT-10001", savedReport.externalId)
        assertEquals(ReportContentHasher().hashNormalizedContent(filepath), savedReport.contentHash)
        assertEquals("shop-report.csv", savedReport.filename)
        assertEquals(SourceFileFormat.CSV, savedReport.fileFormat)
        assertEquals(receivedAt, savedReport.receivedAt)
        assertEquals(SourceReportStatus.RECEIVED, savedReport.status)
        assertNotNull(savedReport.internalId)
    }

    @Test
    fun `GIVEN a received SHOP report missing required columns, WHEN the handler prepares and registers it, THEN the report is rejected with the missing columns as the validation reason`() {
        val filepath = tempDirectory.resolve("invalid-shop-report.csv")
        Files.writeString(filepath, "payment_reference,transaction_date\r\nPAY-10001,2026-11-10\r\n")
        val command = SourceReportCommand(
            source = SourceId.SHOP,
            externalReportId = "SHOP-REPORT-INVALID-10001",
            filepath = filepath,
            filename = "invalid-shop-report.csv",
            fileFormat = SourceFileFormat.CSV,
            receivedAt = Instant.parse("2026-12-23T08:00:00Z"),
        )

        handler.handle(command)

        val savedReports = repository.getReports()
        assertEquals(1, savedReports.size)
        val rejectedReport = savedReports.single()
        assertEquals(SourceReportStatus.REJECTED, rejectedReport.status)
        assertNotNull(rejectedReport.errorMessage)
        assertTrue(rejectedReport.errorMessage!!.contains("transaction_id"))
        assertTrue(rejectedReport.errorMessage!!.contains("amount"))
    }
}
