package io.github.iecya.reconciliation.domain

import java.nio.file.Path

interface SourceReportContentHasher {
    fun hashNormalizedContent(file: Path): String
}
