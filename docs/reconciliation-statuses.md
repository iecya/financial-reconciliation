# Financial Transaction Reconciliation Statuses

Reconciliation status describes the Financial Transaction, not the payment processing status reported by an individual source. SHOP is the internal source and PP is the external payment provider. Source-reported statuses are normalised as described in [Source Report Formats](source-report-formats.md).

## Status definitions

| Status | Meaning |
|---|---|
| `MATCHED` | Both sources have records that agree on transaction type, amount and currency, and both payments are completed. |
| `UNMATCHED` | A SHOP record exists, but its PP counterpart is missing. |
| `MISSING` | A PP record exists, but its SHOP counterpart is missing. |
| `PENDING` | Both sources have agreeing records, but at least one payment is pending. |
| `MISMATCHED` | Records contain conflicting financial information. |

## Precedence

- Missing counterparts take precedence over source-reported pending status.
- Where both counterparts exist, discrepancies take precedence over pending settlement.

Detailed transition rules, including legitimate source-reported transaction updates, remain to be specified.
