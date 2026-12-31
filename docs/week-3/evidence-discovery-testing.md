
# Issue #59 — Evidence Discovery Concurrency & Session Isolation

## Overview

This document describes the integration tests for concurrent Evidence discovery and session isolation.

The tests verify that:
- Evidence cannot be discovered more than once within the same Mission Session.
- Concurrent discovery requests do not create duplicate database records.
- The same Evidence can be discovered independently in different Sessions.
- Evidence journals remain isolated between Sessions.
- Users who are not members of a Session cannot access its Evidence journal.

## Test Environment

The tests use:

- Spring Boot integration test context.
- Real PostgreSQL database.
- Real JPA repositories.
- Real EvidenceService implementation.
- Existing EvidenceController endpoints.
- Two or more independent player identities.

Tests run with the Spring `test` profile and use the dedicated `escapehub_test` database.

The tests do not use mocked repositories or an in-memory database.

## 1. Concurrent Evidence Discovery

**Test class:** `EvidenceDiscoveryConcurrencyTest`

**Test method:**
`simultaneousDiscoveryByDifferentPlayersPersistsOnlyOneDiscovery`

### Scenario

Two active players belong to the same Mission Session and are located in the same room.

Both players attempt to discover the same Evidence concurrently.

### Expected behavior

| Request | Expected HTTP status |
|---|---|
| First successful discovery | 201 Created |
| Duplicate discovery | 409 Conflict |

The API must not return an unmanaged HTTP 500 error.

### Database verification

After both requests complete:

- Exactly one `SessionEvidenceDiscovery` record must exist.
- The record must reference the correct Session.
- The record must reference the requested Evidence.
- The discovering user must be one of the two participating players.

### Database integrity

The `session_evidence_discoveries` table enforces uniqueness across:

- `session_id`
- `evidence_id`

The unique constraint is named:

`uk_session_evidence_discovery`

The service also checks whether the Evidence has already been discovered before attempting insertion.

If a concurrent request encounters a database uniqueness violation, the service converts it into HTTP 409 Conflict.

### Concurrency testing limitation

The current test starts both HTTP requests using two independent worker threads and a `CountDownLatch`.

This coordinates the request start but does not guarantee that both requests complete their initial existence checks before either inserts its record.

The test therefore verifies concurrent request handling and the database uniqueness guarantee, but does not deterministically force the exact check-then-insert race.

## 2. Evidence Session Isolation

**Test class:** `EvidenceSessionIsolationTest`

**Test method:**
`evidenceDiscoveryAndJournalAreIsolatedBetweenSessions`

### Scenario

Two independent Mission Sessions use the same mission version and room.

Both Sessions have different players, but the same Evidence definition is available to them.

### Expected behavior

| Scenario | Expected result |
|---|---|
| Player One discovers Evidence in Session One | 201 Created |
| Session Two checks available Evidence | Evidence remains available |
| Session One retrieves its journal | One discovery entry |
| Session Two retrieves its journal | Empty journal |
| Player Two discovers the same Evidence in Session Two | 201 Created |
| Session One retrieves its journal again | Only Player One's discovery |
| Session Two retrieves its journal again | Only Player Two's discovery |

### Database verification

After both discoveries:

- Session One has exactly one discovery record.
- Session Two has exactly one discovery record.
- Both records reference the same Evidence ID.
- Each record references its corresponding Session ID.
- Each record identifies the correct discovering player.

The same Evidence can therefore be discovered independently in multiple Sessions.

## 3. Session Journal Access Control

The isolation test also verifies that a user who is not a member of a Mission Session cannot retrieve its Evidence journal.

### Expected behavior

| Request | Expected HTTP status |
|---|---|
| Non-member requests Session One journal | 403 Forbidden |
| Non-member requests Session Two journal | 403 Forbidden |

Session membership is validated by the backend.

## 4. API Endpoints Covered

| Method | Endpoint | Purpose |
|---|---|---|
| GET | `/api/v1/sessions/{sessionId}/evidence` | Retrieve the Session Evidence journal |
| GET | `/api/v1/sessions/{sessionId}/nodes/{nodeId}/evidence` | Retrieve undiscovered Evidence in a room |
| POST | `/api/v1/sessions/{sessionId}/evidence/{evidenceId}/discover` | Discover Evidence |

No new API endpoints are introduced by these tests.

## 5. Running the Tests

Run all Evidence integration tests from the project root:

```powershell
.\gradlew.bat test --tests "com.escapehub.escapehub.evidence.*"
```

The tests use the dedicated PostgreSQL test database configured through the Spring `test` profile.

## 6. Scope and Constraints

These tests are limited to Evidence discovery and Session isolation.

They do not introduce:

- New API endpoints.
- A synchronization mechanism for gameplay.
- Changes to Inventory or Puzzle concurrency.
- Additional testing frameworks.
- Changes to the production Evidence implementation.

Production behavior should only be modified if testing identifies a genuine application defect.
