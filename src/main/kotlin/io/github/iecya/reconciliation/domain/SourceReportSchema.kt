package io.github.iecya.reconciliation.domain

data class SourceReportSchema(
    val source: SourceId,
    val requiredColumns: List<String>,
)

object SourceReportSchemas {
    private val schemas = mapOf(
        SourceId.SHOP to SourceReportSchema(
            source = SourceId.SHOP,
            requiredColumns = listOf(
                "transaction_id",
                "payment_reference",
                "transaction_date",
                "transaction_type",
                "transaction_status",
                "amount",
                "currency",
            ),
        ),
        SourceId.PP to SourceReportSchema(
            source = SourceId.PP,
            requiredColumns = listOf(
                "Event ID",
                "Merchant Reference",
                "Event Date",
                "Event Type",
                "Event Status",
                "Gross Amount",
                "Currency Code",
            ),
        ),
    )

    fun forSource(source: SourceId): SourceReportSchema = schemas.getValue(source)
}
