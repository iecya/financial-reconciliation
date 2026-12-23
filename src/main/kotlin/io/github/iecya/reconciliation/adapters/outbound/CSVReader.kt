package io.github.iecya.reconciliation.adapters.outbound

import io.github.iecya.reconciliation.domain.SourceReportReader
import org.apache.commons.csv.CSVFormat
import org.apache.commons.csv.CSVParser
import org.apache.commons.io.ByteOrderMark
import org.apache.commons.io.input.BOMInputStream
import java.nio.file.Files
import java.nio.file.Path

class CSVReader : SourceReportReader {
    override fun getHeaders(file: Path): List<String> {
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

    override fun forEachRecord(file: Path, consume: (Map<String, String>) -> Unit) {
        val format = CSVFormat.DEFAULT.builder()
            .setHeader()
            .setSkipHeaderRecord(true)
            .get()

        return BOMInputStream.builder()
            .setInputStream(Files.newInputStream(file))
            .setByteOrderMarks(ByteOrderMark.UTF_8)
            .setInclude(false)
            .get()
            .use { stream ->
                CSVParser.parse(stream, Charsets.UTF_8, format).use { parser ->
                    for (record in parser) {
                        val row: Map<String, String> = record.toMap()
                        consume(row)
                    }
                }
            }
    }
}
