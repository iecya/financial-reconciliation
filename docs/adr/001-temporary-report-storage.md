# ADR-001 — Temporary storage and lifecycle of uploaded source reports

## Context

Source reports require temporary storage to support structural validation, content hashing, incremental processing and recovery from interrupted ingestion.

## Decision

- Uploaded source reports are stored temporarily on the local filesystem.
- Files are uniquely identified by their associated Source Report internal ID.
- Temporary storage must survive application restarts.
- Files are retained while their associated Source Report has `RECEIVED` or `PROCESSING` status.
- Files associated with any other status, or without a corresponding Source Report, must be deleted.
- On application startup, temporary storage must be reconciled against the persisted Source Report statuses.

## Consequences

- Reports awaiting processing remain available.
- Interrupted ingestion can be recovered when the corresponding file remains available.
- Local storage availability limits recovery capabilities.
- Source report files are not retained permanently.

The implementation of ingestion recovery, including whether processing restarts or resumes, is outside the scope of this decision.