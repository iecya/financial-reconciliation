package io.github.iecya.reconciliation.adapters.outbound

import org.apache.commons.csv.CSVFormat
import org.apache.commons.csv.CSVParser
import java.nio.file.Files
import java.nio.file.Path

class CSVReader {
    fun getHeaders(file: Path): List<String> {
        Files.newBufferedReader(file).use { reader ->
            CSVParser.parse(reader, CSVFormat.DEFAULT).use { parser ->
                val firstRecord = parser.firstOrNull() ?: return emptyList()
                return firstRecord.toList()
            }
        }
    }
}