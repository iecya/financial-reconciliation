package io.github.iecya.reconciliation.adapters.outbound

import org.apache.commons.csv.CSVFormat
import org.apache.commons.csv.CSVParser
import org.apache.commons.io.ByteOrderMark
import org.apache.commons.io.input.BOMInputStream
import java.nio.file.Files
import java.nio.file.Path

class CSVReader {
    fun getHeaders(file: Path): List<String> {
        return BOMInputStream.builder()
            .setInputStream(Files.newInputStream(file))
            .setByteOrderMarks(ByteOrderMark.UTF_8)
            .setInclude(false)
            .get()
            .use { stream ->
                CSVParser.parse(stream, Charsets.UTF_8, CSVFormat.DEFAULT).use { parser ->
                    val firstRecord = parser.firstOrNull() ?: return emptyList()
                    firstRecord.toList()
                }
            }
    }
}