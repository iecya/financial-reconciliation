package io.github.iecya.reconciliation.domain

enum class SourceId { SHOP, PP }

data class Source(
    val id: SourceId,
    val name: String,
)
