
# Source Report Formats

## General specifications

The application supports two sources:

- `SHOP`: Internal e-commerce system.
- `PP`: External payment provider.

Both sources provide CSV reports with the following characteristics:

- UTF-8 encoding, with or without an initial byte order mark (BOM).
- Comma-separated values.
- Header row required.
- Standard CSV quoting conventions.
- LF, CRLF or CR line endings.
- Source identifier and external report ID supplied separately during ingestion.

Mandatory fields must have a value in every transaction record.
Optional fields may be absent or empty.
Unnecessary fields are ignored.

The MVP supports pending and completed payments only.
Monetary amounts are expressed in AUD.

## SHOP

| Column | Mandatory | Format |
|---|---|---|
| transaction_id | Yes | String |
| payment_reference | Yes | String |
| transaction_date | Yes | yyyy-MM-dd |
| transaction_type | Yes | PAYMENT |
| transaction_status | Yes | PENDING, COMPLETED |
| amount | Yes | Non-negative decimal, two decimal places |
| currency | Yes | AUD |
| order_id | No | Ignored |
| customer_email | No | Ignored |

## PP

| Column | Mandatory | Format |
|---|---|---|
| Event ID | Yes | String |
| Merchant Reference | Yes | String |
| Event Date | Yes | dd/MM/yyyy |
| Settlement Date | No | dd/MM/yyyy |
| Event Type | Yes | SALE |
| Event Status | Yes | PENDING, SETTLED |
| Gross Amount | Yes | Non-negative integer in cents |
| Currency Code | Yes | AUD |
| Processing Fee | No | Ignored |
| Net Amount | No | Ignored |

## Domain mapping

| Domain attribute | SHOP | PP |
|---|---|---|
| External Transaction ID | transaction_id | Event ID |
| Transaction Reference | payment_reference | Merchant Reference |
| Transaction Date | transaction_date | Event Date |
| Transaction Processing Date | Not provided | Settlement Date |
| Transaction Type | transaction_type | Event Type |
| Transaction Status | transaction_status | Event Status |
| Amount | amount | Gross Amount |
| Currency | currency | Currency Code |

### Normalisation rules

- Dates are converted to a common date representation.
- Monetary amounts are normalised to integer minor units (cents). SHOP decimal amounts are converted to cents without rounding. PP amounts are already expressed in cents.
- PP transaction type SALE maps to PAYMENT.
- PP transaction status SETTLED maps to COMPLETED.
- PENDING maps to PENDING for both sources.
- Unnecessary fields are not persisted.

## Example reports

Synthetic source reports are available in the `samples/` directory:

- `shop-report-001.csv`
- `pp-report-001.csv`
