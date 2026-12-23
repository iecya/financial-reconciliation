package io.github.iecya.reconciliation.domain

import java.nio.file.Path

interface SourceReportReader {
    fun getHeaders(file: Path): List<String>

    fun forEachRecord(file: Path, consume: (Map<String, String>) -> Unit)
}
