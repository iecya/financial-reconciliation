package io.github.iecya.reconciliation.domain

import java.nio.file.Path
import java.time.Instant

data class SourceReportCommand(
    val source: SourceId,
    val externalReportId: String,
    val filepath: Path,
    val filename: String,
    val fileFormat: SourceFileFormat,
    val receivedAt: Instant,
)
