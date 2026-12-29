package io.github.iecya.reconciliation.domain

import io.github.iecya.reconciliation.adapters.outbound.ReportContentHasher
import io.github.iecya.reconciliation.adapters.outbound.CSVReader
import io.github.iecya.reconciliation.adapters.PPTransactionParser
import io.github.iecya.reconciliation.adapters.ShopTransactionParser
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import java.nio.file.Files
import java.nio.file.Path
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

class SourceReportHandlerTest {
    @TempDir
    lateinit var tempDirectory: Path

    private lateinit var repository: InMemorySourceReportRepository

    @BeforeEach
    fun setup() {
        repository = InMemorySourceReportRepository()
    }

    private fun handlerFor(source: SourceId) = SourceReportHandler(
        repository,
        CSVReader(),
        ReportContentHasher(),
        when (source) {
            SourceId.SHOP -> ShopTransactionParser()
            SourceId.PP -> PPTransactionParser()
        },
    )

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

        handlerFor(source).handle(command)

        val savedReports = repository.getReports()
        assertEquals(1, savedReports.size)
        val savedReport = savedReports.single()
        assertEquals(source, savedReport.source)
        assertEquals(externalReportId, savedReport.externalId)
        assertEquals(ReportContentHasher().hashNormalizedContent(filepath), savedReport.contentHash)
        assertEquals(filename, savedReport.filename)
        assertEquals(SourceFileFormat.CSV, savedReport.fileFormat)
        assertEquals(receivedAt, savedReport.receivedAt)
        assertEquals(SourceReportStatus.PROCESSED, savedReport.status)
        assertNotNull(savedReport.internalId)
    }

    @ParameterizedTest
    @EnumSource(SourceId::class)
    fun `GIVEN an existing FAILED report has the same source and normalised hash, WHEN the handler receives a structurally valid report, THEN it registers a new report and ingests its records using the normal flow`(source: SourceId) {
        val (fileContent, externalReportId) = when (source) {
            SourceId.SHOP -> "transaction_id,payment_reference,transaction_date,transaction_type,transaction_status,amount,currency\r\nTX-10001,PAY-10001,2026-11-10,PAYMENT,COMPLETED,100.00,AUD\r\n" to "SHOP-REPORT-NEW-10001"
            SourceId.PP -> "Event ID,Merchant Reference,Event Date,Event Type,Event Status,Gross Amount,Currency Code\r\nEV-10001,PAY-10001,10/11/2026,SALE,SETTLED,10000,AUD\r\n" to "PP-REPORT-NEW-10001"
        }
        val filepath = tempDirectory.resolve("${source.name.lowercase()}-report-new.csv")
        Files.writeString(filepath, fileContent)
        val receivedAt = Instant.parse("2026-12-23T08:00:00Z")
        val command = SourceReportCommand(
            source = source,
            externalReportId = externalReportId,
            filepath = filepath,
            filename = filepath.fileName.toString(),
            fileFormat = SourceFileFormat.CSV,
            receivedAt = receivedAt,
        )
        val contentHash = ReportContentHasher().hashNormalizedContent(filepath)
        val failedReport = SourceReport(
            source = source,
            internalId = UUID.randomUUID(),
            externalId = "${source.name}-REPORT-FAILED-10001",
            contentHash = contentHash,
            filename = "failed-${source.name.lowercase()}-report.csv",
            fileFormat = SourceFileFormat.CSV,
            receivedAt = Instant.parse("2026-12-22T08:00:00Z"),
            status = SourceReportStatus.FAILED,
            processingStartTime = Instant.parse("2026-12-22T08:01:00Z"),
            processingEndTime = Instant.parse("2026-12-22T08:02:00Z"),
            errorMessage = "Previous processing attempt failed",
        )
        repository.injectReport(failedReport)

        handlerFor(source).handle(command)

        val savedReports = repository.getReports()
        assertEquals(2, savedReports.size)
        assertEquals(failedReport, savedReports.first())
        val savedReport = savedReports.last()
        assertTrue(savedReport.internalId != failedReport.internalId)
        assertEquals(source, savedReport.source)
        assertEquals(externalReportId, savedReport.externalId)
        assertEquals(contentHash, savedReport.contentHash)
        assertEquals(SourceReportStatus.PROCESSED, savedReport.status)
        assertEquals(receivedAt, savedReport.receivedAt)
        val savedRecord = repository.getSourceRecords().single()
        assertEquals(savedReport.internalId, savedRecord.sourceReportId)
        assertEquals(if (source == SourceId.SHOP) RecordSource.SHOP else RecordSource.PP, savedRecord.source)
        assertEquals(if (source == SourceId.SHOP) "TX-10001" else "EV-10001", savedRecord.externalTransactionId)
        assertEquals("PAY-10001", savedRecord.transactionReference)
        assertEquals(RecordTransactionStatus.COMPLETED, savedRecord.transactionStatus)
        assertEquals(10_000L, savedRecord.transactionAmount)
        assertEquals(LocalDate.of(2026, 11, 10), savedRecord.transactionDate)
        assertEquals(RecordType.PAYMENT, savedRecord.transactionType)
        assertEquals(RecordCurrency.AUD, savedRecord.transactionCurrency)
        assertTrue(savedRecord.validationErrors.isEmpty())
    }

    @ParameterizedTest
    @EnumSource(SourceId::class)
    fun `GIVEN an existing PROCESSED source report, WHEN the handler receives a report from the same source with the same normalised SHA-256 content hash, THEN the incoming report is ignored, no new report or source records are stored, and the existing report and its records are unchanged`(source: SourceId) {
        val (fileContent, incomingExternalReportId) = when (source) {
            SourceId.SHOP -> "transaction_id,payment_reference,transaction_date,transaction_type,transaction_status,amount,currency\r\nTX-40001,PAY-40001,2026-11-10,PAYMENT,COMPLETED,100.00,AUD\r\n" to "SHOP-REPORT-RETRY-40001"
            SourceId.PP -> "Event ID,Merchant Reference,Event Date,Event Type,Event Status,Gross Amount,Currency Code\r\nEV-40001,PAY-40001,10/11/2026,SALE,SETTLED,10000,AUD\r\n" to "PP-REPORT-RETRY-40001"
        }
        val filepath = tempDirectory.resolve("${source.name.lowercase()}-report-retry.csv")
        Files.writeString(filepath, fileContent)
        val contentHash = ReportContentHasher().hashNormalizedContent(filepath)
        val existingReportId = UUID.randomUUID()
        val originalReceivedAt = Instant.parse("2026-12-23T08:00:00Z")
        val existingReport = SourceReport(
            source = source,
            internalId = existingReportId,
            externalId = "${source.name}-REPORT-ORIGINAL-40001",
            contentHash = contentHash,
            filename = "original-${source.name.lowercase()}-report.csv",
            fileFormat = SourceFileFormat.CSV,
            receivedAt = originalReceivedAt,
            status = SourceReportStatus.PROCESSED,
            processingStartTime = Instant.parse("2026-12-23T08:01:00Z"),
            processingEndTime = Instant.parse("2026-12-23T08:02:00Z"),
        )
        val existingRecord = SourceRecord(
            source = if (source == SourceId.SHOP) RecordSource.SHOP else RecordSource.PP,
            transactionReference = "PAY-40001",
            transactionStatus = RecordTransactionStatus.COMPLETED,
            transactionAmount = 10_000L,
            transactionCurrency = RecordCurrency.AUD,
            internalRecordId = UUID.randomUUID(),
            sourceReportId = existingReportId,
            externalTransactionId = if (source == SourceId.SHOP) "TX-40001" else "EV-40001",
            transactionDate = LocalDate.of(2026, 11, 10),
            transactionType = RecordType.PAYMENT,
        )
        repository.injectReport(existingReport)
        repository.injectRecords(listOf(existingRecord))
        val command = SourceReportCommand(
            source = source,
            externalReportId = incomingExternalReportId,
            filepath = filepath,
            filename = filepath.fileName.toString(),
            fileFormat = SourceFileFormat.CSV,
            receivedAt = Instant.parse("2026-12-24T08:00:00Z"),
        )

        handlerFor(source).handle(command)

        assertEquals(listOf(existingReport), repository.getReports())
        assertEquals(listOf(existingRecord), repository.getSourceRecords())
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

        handlerFor(source).handle(command)

        val savedReports = repository.getReports()
        assertEquals(1, savedReports.size)
        val rejectedReport = savedReports.single()
        assertEquals(SourceReportStatus.REJECTED, rejectedReport.status)
        assertEquals(ReportContentHasher().hashNormalizedContent(filepath), rejectedReport.contentHash)
        assertTrue(repository.getSourceRecords().isEmpty())
        assertNotNull(rejectedReport.errorMessage)
        missingColumns.forEach { missingColumn ->
            assertTrue(rejectedReport.errorMessage!!.contains(missingColumn))
        }
    }

    @ParameterizedTest
    @EnumSource(SourceId::class)
    fun `GIVEN a registered RECEIVED source report containing valid and invalid transaction records, WHEN its records are ingested, THEN all records are saved with their report association and validation errors, and ingestion continues after invalid records`(source: SourceId) {
        val fileContent = when (source) {
            SourceId.SHOP -> "transaction_id,payment_reference,transaction_date,transaction_type,transaction_status,amount,currency\r\n" +
                "TX-10001,PAY-10001,2026-11-10,PAYMENT,COMPLETED,12.34,AUD\r\n" +
                "TX-10002,PAY-10002,invalid-date,PAYMENT,COMPLETED,5.00,AUD\r\n" +
                "TX-10003,PAY-10003,2026-11-12,PAYMENT,PENDING,5.00,AUD\r\n"
            SourceId.PP -> "Event ID,Merchant Reference,Event Date,Settlement Date,Event Type,Event Status,Gross Amount,Currency Code\r\n" +
                "EV-10001,PAY-10001,10/11/2026,,SALE,SETTLED,1234,AUD\r\n" +
                "EV-10002,PAY-10002,invalid-date,,SALE,SETTLED,500,AUD\r\n" +
                "EV-10003,PAY-10003,12/11/2026,,SALE,PENDING,500,AUD\r\n"
        }
        val firstExternalId = if (source == SourceId.SHOP) "TX-10001" else "EV-10001"
        val invalidExternalId = if (source == SourceId.SHOP) "TX-10002" else "EV-10002"
        val lastExternalId = if (source == SourceId.SHOP) "TX-10003" else "EV-10003"
        val invalidDateColumn = if (source == SourceId.SHOP) "transaction_date" else "Event Date"
        val recordSource = if (source == SourceId.SHOP) RecordSource.SHOP else RecordSource.PP
        val filepath = tempDirectory.resolve("${source.name.lowercase()}-report-with-invalid-record.csv")
        Files.writeString(filepath, fileContent)
        val command = SourceReportCommand(
            source = source,
            externalReportId = "${source.name}-REPORT-MIXED-RECORDS",
            filepath = filepath,
            filename = filepath.fileName.toString(),
            fileFormat = SourceFileFormat.CSV,
            receivedAt = Instant.parse("2026-12-23T08:00:00Z"),
        )

        handlerFor(source).handle(command)

        val registeredReport = repository.getReports().single()
        val sourceRecords = repository.getSourceRecords()
        assertEquals(SourceReportStatus.PROCESSED, registeredReport.status)
        assertEquals(3, sourceRecords.size)
        assertTrue(sourceRecords.all { it.sourceReportId == registeredReport.internalId })
        assertTrue(sourceRecords.all { it.source == recordSource })
        assertEquals(firstExternalId, sourceRecords[0].externalTransactionId)
        assertEquals(1_234L, sourceRecords[0].transactionAmount)
        assertEquals(LocalDate.of(2026, 11, 10), sourceRecords[0].transactionDate)
        assertEquals(RecordTransactionStatus.COMPLETED, sourceRecords[0].transactionStatus)
        assertEquals(RecordType.PAYMENT, sourceRecords[0].transactionType)
        assertEquals(RecordCurrency.AUD, sourceRecords[0].transactionCurrency)
        assertTrue(sourceRecords[0].validationErrors.isEmpty())
        assertEquals(invalidExternalId, sourceRecords[1].externalTransactionId)
        assertEquals(null, sourceRecords[1].transactionDate)
        assertTrue(sourceRecords[1].validationErrors.any { it.contains(invalidDateColumn) })
        assertEquals(lastExternalId, sourceRecords[2].externalTransactionId)
        assertEquals(500L, sourceRecords[2].transactionAmount)
        assertEquals(LocalDate.of(2026, 11, 12), sourceRecords[2].transactionDate)
        assertEquals(RecordTransactionStatus.PENDING, sourceRecords[2].transactionStatus)
        assertEquals(RecordType.PAYMENT, sourceRecords[2].transactionType)
        assertEquals(RecordCurrency.AUD, sourceRecords[2].transactionCurrency)
        assertTrue(sourceRecords[2].validationErrors.isEmpty())
    }

    @ParameterizedTest
    @EnumSource(SourceId::class)
    fun `GIVEN a valid source report, WHEN all its source records are successfully stored, THEN the report status is PROCESSED, its processingStartTime and processingEndTime are recorded, its original receivedAt remains unchanged`(source: SourceId) {
        val fileContent = when (source) {
            SourceId.SHOP -> "transaction_id,payment_reference,transaction_date,transaction_type,transaction_status,amount,currency\r\n" +
                "TX-20001,PAY-20001,2026-11-10,PAYMENT,COMPLETED,12.34,AUD\r\n" +
                "TX-20002,PAY-20002,invalid-date,PAYMENT,COMPLETED,5.00,AUD\r\n"
            SourceId.PP -> "Event ID,Merchant Reference,Event Date,Settlement Date,Event Type,Event Status,Gross Amount,Currency Code\r\n" +
                "EV-20001,PAY-20001,10/11/2026,,SALE,SETTLED,1234,AUD\r\n" +
                "EV-20002,PAY-20002,invalid-date,,SALE,SETTLED,500,AUD\r\n"
        }
        val filepath = tempDirectory.resolve("${source.name.lowercase()}-report-processing-lifecycle.csv")
        Files.writeString(filepath, fileContent)
        val receivedAt = Instant.parse("2026-12-23T08:00:00Z")
        val command = SourceReportCommand(
            source = source,
            externalReportId = "${source.name}-REPORT-PROCESSING-LIFECYCLE",
            filepath = filepath,
            filename = filepath.fileName.toString(),
            fileFormat = SourceFileFormat.CSV,
            receivedAt = receivedAt,
        )

        handlerFor(source).handle(command)

        val report = repository.getReports().single()
        assertEquals(SourceReportStatus.PROCESSED, report.status)
        assertNotNull(report.processingStartTime)
        assertNotNull(report.processingEndTime)
        assertEquals(receivedAt, report.receivedAt)
        assertEquals(2, repository.getSourceRecords().size)
    }

    @Test
    fun `GIVEN a valid source report, WHEN an unexpected exception occurs during record ingestion after some records have been stored successfully, THEN the report is FAILED with processing timestamps and an error message, its original receivedAt remains unchanged, and previously stored records are retained`() {
        val filepath = tempDirectory.resolve("shop-report-with-storage-failure.csv")
        Files.writeString(
            filepath,
            "transaction_id,payment_reference,transaction_date,transaction_type,transaction_status,amount,currency\r\n" +
                "TX-30001,PAY-30001,2026-11-10,PAYMENT,COMPLETED,12.34,AUD\r\n" +
                "TX-30002,PAY-30002,2026-11-11,PAYMENT,COMPLETED,5.00,\"AUD\r\n",
        )
        val receivedAt = Instant.parse("2026-12-23T08:00:00Z")
        val command = SourceReportCommand(
            source = SourceId.SHOP,
            externalReportId = "SHOP-REPORT-STORAGE-FAILURE",
            filepath = filepath,
            filename = filepath.fileName.toString(),
            fileFormat = SourceFileFormat.CSV,
            receivedAt = receivedAt,
        )

        handlerFor(SourceId.SHOP).handle(command)

        val failedReport = repository.getReports().single()
        val retainedRecords = repository.getSourceRecords()
        assertEquals(SourceReportStatus.FAILED, failedReport.status)
        assertNotNull(failedReport.processingStartTime)
        assertNotNull(failedReport.processingEndTime)
        assertEquals(receivedAt, failedReport.receivedAt)
        assertTrue(failedReport.errorMessage!!.startsWith("Failed to process source report ${failedReport.internalId}: "))
        assertTrue(failedReport.errorMessage!!.substringAfter(": ").isNotBlank())
        assertEquals(1, retainedRecords.size)
        val retainedRecord = retainedRecords.single()
        assertEquals(
            SourceRecord(
                source = RecordSource.SHOP,
                transactionReference = "PAY-30001",
                transactionStatus = RecordTransactionStatus.COMPLETED,
                transactionAmount = 1_234L,
                transactionCurrency = RecordCurrency.AUD,
                internalRecordId = retainedRecord.internalRecordId,
                sourceReportId = failedReport.internalId,
                externalTransactionId = "TX-30001",
                transactionDate = LocalDate.of(2026, 11, 10),
                transactionType = RecordType.PAYMENT,
                validationErrors = emptyList(),
            ),
            retainedRecord,
        )
    }
}
