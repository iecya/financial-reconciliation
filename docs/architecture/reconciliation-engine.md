# Reconciliation Engine Architecture

## Scope

The engine reconciles validated, eligible payment observations from SHOP (internal) and PP (payment provider) using a shared transaction reference. The current implementation supports AUD payments, with amounts represented as integer cents using Kotlin Long values. It is independent of report ingestion and database technology.

## Components

| Component | Responsibility |
|---|---|
| `TransactionRecord` | Validated input containing source, reference, payment status, amount and currency. |
| `RecordHandler` | Coordinates loading the aggregate, applying the incoming record, saving pending snapshots and clearing the pending list after saving. Blank references are ignored defensively. |
| `FinancialTransaction` | Owns source-specific state, reconciliation rules, update eligibility and snapshot creation. |
| `Transaction` | Immutable snapshot of aggregate identity, reference, reconciliation status, each source's reported status and amount, and version. |
| `FinancialTransactionRepository` | Reconstructs an aggregate from its latest snapshot or creates a new aggregate if no transaction exists; delegates persistence of pending snapshots. |
| `TransactionRepository` | Storage contract for retrieving the latest or a specific version and saving snapshots. |
| `InMemoryRepository` | Current implementation, maintaining an append-only list of snapshots per reference during normal processing. |

## Processing flow

```mermaid
flowchart TD
    A[Eligible TransactionRecord] --> B[RecordHandler]
    B --> C[Load aggregate by reference]
    C --> D[Restore latest snapshot or create new aggregate]
    D --> E{Same-source status regression?}
    E -->|Yes| F[Leave aggregate unchanged]
    E -->|No| G[Update incoming source state]
    G --> H[Determine reconciliation status]
    H --> I[Create next version]
    I --> J[Save pending snapshots]
    F --> J
    J --> K[Clear pending snapshots]
```

An ignored update leaves the pending list empty for the freshly loaded aggregate; the in-memory repository treats an empty save as a no-op.

## Reconciliation rules

The aggregate retains independent SHOP and PP status and amount fields. It compares amounts when both sources exist; currency and transaction type are restricted by the MVP input scope rather than compared dynamically.

- If both amounts exist and differ, the status is MISMATCHED, irrespective of payment status.
- If only SHOP exists, the status is UNMATCHED; if only PP exists, it is MISSING.
- If both agree and both are COMPLETED, the status is MATCHED.
- If both agree and at least one is PENDING, the status is PENDING.

See [Reconciliation statuses](../reconciliation-statuses.md) for definitions.

## Same-source updates and versioning

A COMPLETED observation takes precedence over a subsequent PENDING observation from the same source, regardless of amount or aggregate reconciliation status. The entire regressing record is ignored; neither source state nor version changes.

Other eligible observations replace the reporting source's status and amount, preserve the counterpart, and trigger reconciliation again. PENDING can progress to COMPLETED, and financial corrections may introduce or resolve discrepancies. Equally ranked statuses are accepted in processing order; timestamp-based ordering is deferred.

The first accepted observation produces version 1. Each accepted update currently creates the next immutable snapshot with the same aggregate UUID and reference. Previous snapshots remain available by reference and version. The aggregate is reconstructed directly from its latest snapshot rather than replaying historical events; these are state snapshots, not an event-sourced log of domain events.

Unchanged reconciliation information is assumed to be excluded upstream by future upstream deduplication. The engine does not currently suppress identical eligible updates itself. This assumption must be revisited when duplicate identity and eligibility rules are defined.

## Boundaries and deferred work

The [report ingestion workflow](report-ingestion.md) will own source-record validation, retention, duplicate detection and conversion to eligible inputs. The engine does not persist original source records or expose an explicit rejection outcome to the upstream caller yet.

PostgreSQL integration, transaction/concurrency controls, timestamp ordering, historical point-in-time reporting and report generation are not implemented by this engine. Historical snapshot retrieval is supported in memory, but is distinct from historical reporting.

## Verification

RecordHandler tests exercise the engine through its repository boundary, covering creation, matching, missing counterparts, pending payments, amount discrepancies, payment progression, corrections and status regression. Accepted updates are checked for identity, full source state and version progression; Update and regression tests also verify previous snapshots remain unchanged and regressions do not create a new version.
