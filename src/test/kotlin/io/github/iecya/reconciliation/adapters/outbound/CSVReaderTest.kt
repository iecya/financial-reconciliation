package io.github.iecya.reconciliation.adapters.outbound

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.UncheckedIOException
import java.nio.file.Files
import java.nio.file.Path

class CSVReaderTest {

    @TempDir
    lateinit var tempDir: Path

    private val csvReader = CSVReader()

    private fun writeCsvFile(name: String, content: String): Path {
        val file = tempDir.resolve(name)
        Files.writeString(file, content)
        return file
    }

    @Test
    fun `GIVEN a valid CSV report containing a header and transaction records, WHEN its headers are read, THEN all column names are returned in CSV order`() {
        val csvFile = writeCsvFile(
            "csv-report.csv",
            """
                transaction_id,amount,currency
                TX001,100.00,AUD
                TX002,50.00,AUD
            """.trimIndent()
        )

        val headers = csvReader.getHeaders(csvFile)

        assertEquals(
            listOf("transaction_id", "amount", "currency"),
            headers,
            "Expected headers to be returned in CSV column order"
        )
    }

    @Test
    fun `GIVEN a CSV report containing quoted column headers, WHEN its headers are read, THEN all column names are returned without quotation marks`() {
        val csvFile = writeCsvFile(
            "quoted-csv-report.csv",
            """
                "transaction_id","amount","currency"
                "TX001","100.00","AUD"
            """.trimIndent()
        )

        val headers = csvReader.getHeaders(csvFile)

        assertEquals(
            listOf("transaction_id", "amount", "currency"),
            headers,
            "Expected parsed header values without their CSV quoting syntax"
        )
    }

    @Test
    fun `GIVEN a CSV report containing an unclosed quoted header field, WHEN its headers are read, THEN an UncheckedIOException is thrown`() {
        val csvFile = writeCsvFile(
            "malformed-csv-report.csv",
            """
                "transaction_id,amount,currency
                TX001,100.00,AUD
                TX002,50.00,AUD
            """.trimIndent()
        )

        assertThrows(
            UncheckedIOException::class.java,
            { csvReader.getHeaders(csvFile) },
            "Expected reading an unclosed quoted header field to throw UncheckedIOException"
        )
    }

    @Test
    fun `GIVEN a CSV report whose first header is preceded by a UTF-8 BOM, WHEN its headers are read, THEN the returned column names do not contain the BOM`() {
        val csvFile = writeCsvFile(
            "bom-csv-report.csv",
            "\uFEFF" + """
                transaction_id,amount,currency
                TX001,100.00,AUD
                TX002,50.00,AUD
            """.trimIndent()
        )

        val headers = csvReader.getHeaders(csvFile)

        assertEquals(
            listOf("transaction_id", "amount", "currency"),
            headers
        )
    }
}
