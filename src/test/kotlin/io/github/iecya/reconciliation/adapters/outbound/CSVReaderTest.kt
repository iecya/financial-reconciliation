package io.github.iecya.reconciliation.adapters.outbound

import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import java.nio.file.Path
import java.nio.file.Files
import kotlin.test.assertEquals

class CSVReaderTest {

    private val csvReader = CSVReader()

   companion object {
       private lateinit var tempDir: Path
       private lateinit var csvReport: Path
       private val csvContent = """
            transaction_id,amount,currency
            TX001,100.00,AUD
            TX002,50.00,AUD
        """.trimIndent()

       @JvmStatic
       @BeforeAll
       fun createCsvFiles() {
           tempDir = Files.createTempDirectory("csv-reader-test")
           csvReport = tempDir.resolve("csv-report.csv")
           Files.writeString(csvReport, csvContent)
       }

       @JvmStatic
       @AfterAll
       fun deleteCsvFiles() {
           Files.deleteIfExists(csvReport)
           Files.deleteIfExists(tempDir)
       }
   }


    @Test
    fun`GIVEN a valid CSV report containing a header and transaction records, WHEN its headers are read, THEN all column names are returned`() {
        val headers = csvReader.getHeaders(csvReport)
        val expectedHeaders = listOf("amount", "currency", "transaction_id")
        assertEquals(expectedHeaders.sorted(), headers.sorted())
    }
}