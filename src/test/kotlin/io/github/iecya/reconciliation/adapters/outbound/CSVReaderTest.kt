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
    fun `GIVEN a CSV report with a header and transaction rows, WHEN rows are read, THEN each data row is delivered as a header-keyed map and the header is excluded`() {
        val csvFile = writeCsvFile(
            "transaction-rows.csv",
            """
                transaction_id,amount,currency
                TX001,100.00,AUD
                TX002,50.00,AUD
            """.trimIndent()
        )
        val records = mutableListOf<Map<String, String>>()

        csvReader.forEachRecord(csvFile) { record -> records.add(record) }

        assertEquals(
            listOf(
                mapOf("transaction_id" to "TX001", "amount" to "100.00", "currency" to "AUD"),
                mapOf("transaction_id" to "TX002", "amount" to "50.00", "currency" to "AUD"),
            ),
            records,
        )
    }

    @Test
    fun `GIVEN a CSV report whose header is preceded by a UTF-8 BOM, WHEN rows are read, THEN the header keys do not contain the BOM`() {
        val csvFile = writeCsvFile(
            "bom-transaction-rows.csv",
            "\uFEFF" + """
                transaction_id,amount,currency
                TX001,100.00,AUD
            """.trimIndent()
        )
        val records = mutableListOf<Map<String, String>>()

        csvReader.forEachRecord(csvFile) { record -> records.add(record) }

        assertEquals(
            listOf(mapOf("transaction_id" to "TX001", "amount" to "100.00", "currency" to "AUD")),
            records,
        )
    }

    @Test
    fun `GIVEN a CSV report with a quoted comma in a field, WHEN rows are read, THEN the comma remains part of that field value`() {
        val csvFile = writeCsvFile(
            "quoted-comma-transaction-row.csv",
            """
                transaction_id,payment_reference,amount
                TX001,"PAY,10001",100.00
            """.trimIndent()
        )
        val records = mutableListOf<Map<String, String>>()

        csvReader.forEachRecord(csvFile) { record -> records.add(record) }

        assertEquals(
            listOf(mapOf("transaction_id" to "TX001", "payment_reference" to "PAY,10001", "amount" to "100.00")),
            records,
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
