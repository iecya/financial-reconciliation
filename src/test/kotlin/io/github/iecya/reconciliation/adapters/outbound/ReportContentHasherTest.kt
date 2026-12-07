package io.github.iecya.reconciliation.adapters.outbound

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest

class ReportContentHasherTest {

    @TempDir
    lateinit var tempDir: Path

    private val reportContentHasher = ReportContentHasher()

    private fun writeCsvFile(name: String, content: String): Path {
        val file = tempDir.resolve(name)
        Files.writeString(file, content)
        return file
    }

    @Test
    fun `GIVEN a report with LF line endings, WHEN its normalized content hash is computed, THEN the hash is based on the content with LF line endings`() {
        val content = "header\nrow"
        val csvFile = writeCsvFile("LF-csv-report.csv", content)
        val expectedHash = MessageDigest
            .getInstance("SHA-256")
            .digest(content.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

        assertEquals(expectedHash, reportContentHasher.hashNormalizedContent(csvFile))
    }

    @Test
    fun `GIVEN a report with CRLF line endings, WHEN its normalized content hash is computed, THEN the hash matches the hash for the same report with LF line endings`() {
        val content = "header\r\nrow"
        val csvFile = writeCsvFile("CRLF-csv-report.csv", content)

        val normalisedContent = "header\nrow"
        val expectedHash = MessageDigest
            .getInstance("SHA-256")
            .digest(normalisedContent.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

        assertEquals(expectedHash, reportContentHasher.hashNormalizedContent(csvFile))
    }

    @Test
    fun `GIVEN a report with mixed LF and CRLF line endings, WHEN its normalized content hash is computed, THEN the hash matches the equivalent report with all LF line endings`() {
        val content = "header\nrow1\r\nrow2"
        val csvFile = writeCsvFile("CRLF-LF-csv-report.csv", content)

        val normalisedContent = "header\nrow1\nrow2"
        val expectedHash = MessageDigest
            .getInstance("SHA-256")
            .digest(normalisedContent.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

        assertEquals(expectedHash, reportContentHasher.hashNormalizedContent(csvFile))
    }

    @Test
    fun `GIVEN a report with no line endings, WHEN its normalized content hash is computed, THEN its content is hashed unchanged`() {
        val content = "transaction_id,payment_reference,transaction_date"
        val csvFile = writeCsvFile("single-line-csv-report.csv", content)
        val expectedHash = MessageDigest
            .getInstance("SHA-256")
            .digest(content.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

        assertEquals(expectedHash, reportContentHasher.hashNormalizedContent(csvFile))
    }

    @Test
    fun `GIVEN a report with an empty file, WHEN its normalized content hash is computed, THEN the result is the hash of empty content`() {
        val content = ""
        val csvFile = writeCsvFile("empty-csv-report.csv", content)
        val expectedHash = MessageDigest
            .getInstance("SHA-256")
            .digest(content.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

        assertEquals(expectedHash, reportContentHasher.hashNormalizedContent(csvFile))
    }

    @Test
    fun `GIVEN a report containing other bytes, including non-ASCII UTF-8 text, WHEN its normalized content hash is computed, THEN those bytes remain represented unchanged in the hash input`() {
        val content = "transaction_id,payment_reference\r\n123,Café"
        val csvFile = writeCsvFile("non-ASCII-char-csv-report.csv", content)

        val normalisedContent = "transaction_id,payment_reference\n123,Café"
        val expectedHash = MessageDigest
            .getInstance("SHA-256")
            .digest(normalisedContent.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

        assertEquals(expectedHash, reportContentHasher.hashNormalizedContent(csvFile))
    }

    @Test
    fun `GIVEN a report containing consecutive CRLF line endings, WHEN its normalized content hash is computed, THEN each CRLF becomes one LF`() {
        val content = "transaction_id,payment_reference\r\n\r\n123,Café"
        val csvFile = writeCsvFile("consecutive-CRLF-csv-report.csv", content)

        val normalisedContent = "transaction_id,payment_reference\n\n123,Café"
        val expectedHash = MessageDigest
            .getInstance("SHA-256")
            .digest(normalisedContent.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

        assertEquals(expectedHash, reportContentHasher.hashNormalizedContent(csvFile))
    }

    @Test
    fun `GIVEN a report containing a standalone CR, WHEN its normalized content hash is computed, THEN the standalone CR becomes one LF`() {
        val content = "transaction_id,payment_reference\r123,Café"
        val csvFile = writeCsvFile("standalone-CR-csv-report.csv", content)

        val normalisedContent = "transaction_id,payment_reference\n123,Café"
        val expectedHash = MessageDigest
            .getInstance("SHA-256")
            .digest(normalisedContent.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

        assertEquals(expectedHash, reportContentHasher.hashNormalizedContent(csvFile))
    }

    @Test
    fun `GIVEN a report whose content ends with multiple LF characters, WHEN its normalized content hash is computed, THEN the hash is calculated from the content with all trailing LFs omitted`() {
        val content = "header\nrow\n\n"
        val csvFile = writeCsvFile("trailing-lf-csv-report.csv", content)

        val normalisedContent = "header\nrow"
        val expectedHash = MessageDigest
            .getInstance("SHA-256")
            .digest(normalisedContent.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

        assertEquals(expectedHash, reportContentHasher.hashNormalizedContent(csvFile))
    }

    @Test
    fun `GIVEN a report whose content ends with CRLF, WHEN its normalized content hash is computed, THEN the CRLF is normalized to LF, then omitted as a trailing newline`() {
        val content = "transaction_id,payment_reference\r\n"
        val csvFile = writeCsvFile("trailing-crlf-csv-report.csv", content)

        val normalisedContent = "transaction_id,payment_reference"
        val expectedHash = MessageDigest
            .getInstance("SHA-256")
            .digest(normalisedContent.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

        assertEquals(expectedHash, reportContentHasher.hashNormalizedContent(csvFile))
    }

    @Test
    fun `GIVEN a report that starts with a UTF-8 BOM followed by content, WHEN its normalized content hash is computed, THEN the hash is calculated from the content without the initial BOM`() {
        val content = "\uFEFFtransaction_id,payment_reference"
        val csvFile = writeCsvFile("bom-csv-report.csv", content)

        val normalisedContent = "transaction_id,payment_reference"
        val expectedHash = MessageDigest
            .getInstance("SHA-256")
            .digest(normalisedContent.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

        assertEquals(expectedHash, reportContentHasher.hashNormalizedContent(csvFile))
    }

    @Test
    fun `GIVEN a report containing one byte that do not form a complete UTF-8 BOM, WHEN its normalized content hash is computed, THEN those bytes are preserved and included in the hash unchanged`() {
        val content = "A"
        val csvFile = writeCsvFile("less-than-3-bytes-csv-report.csv", content)

        val normalisedContent = "A"
        val expectedHash = MessageDigest
            .getInstance("SHA-256")
            .digest(normalisedContent.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

        assertEquals(expectedHash, reportContentHasher.hashNormalizedContent(csvFile))
    }
}
