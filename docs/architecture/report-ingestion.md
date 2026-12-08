# Report Ingestion Architecture

## Report Preparation

Report preparation is responsible for validating the structure of a received source report and generating its content hash before transaction records are ingested.

### Structural Validation

The CSV reader and report validator have separate responsibilities:

- `CSVReader` reads a locally stored CSV file, extracts its column headers, and can deliver its data records incrementally as maps from header names to cell values. The header row is not delivered as a data record. An initial UTF-8 BOM is ignored when reading the file.
- `ReportValidator` compares the extracted headers against the mandatory columns required by the originating source and identifies any missing columns.

The reader and validator operate independently of source-specific report requirements. The reader owns the file and CSV parsing lifecycle while delivering each complete record to its callback; it does not select or invoke source-specific parsers. Their coordination is the responsibility of the report preparation process.

Individual transaction record validation is performed during record processing, not during report preparation.

### Content Hashing

`ReportContentHasher` calculates a SHA-256 hash of the normalised report content.

The hash depends exclusively on the normalised file content. Filenames, source identifiers, report identifiers and other metadata do not contribute to the hash.

#### File-Level Normalisation

The following transformations are applied before calculating the content hash:

- CRLF and standalone CR line endings are converted to LF.
- Existing LF line endings remain unchanged.
- All trailing newline characters are omitted.
- An initial UTF-8 BOM is removed, if present.

All other content is preserved, including whitespace, CSV quoting, column ordering, record ordering and internal blank lines.

Normalisation and hashing are performed incrementally without loading the entire report into memory.

#### Original File Preservation

Normalisation is performed exclusively for content hashing purposes. The original stored report is not modified.

The original file remains available for subsequent transaction processing and recovery.

Temporary file retention and cleanup are governed by [ADR-001 — Temporary storage and lifecycle of uploaded source reports](../adr/001-temporary-report-storage.md).
