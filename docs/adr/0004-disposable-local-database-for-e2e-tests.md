# ADR-0004: Use a disposable local database for browser acceptance tests

**Status:** Accepted  
**Date:** 2026-12-02  
**Deciders:** The-Fry-Guys  
**Supersedes:** none; refines [ADR-0001](0001-switch-database-hosting-to-supabase.md) for E2E test environments  
**Related PR(s):** None yet

---

## Context

ADR-0001 selects Supabase for the deployed application's database. Browser
acceptance tests also need authenticated users and predictable catalog and build
data, but they must not modify hosted data or depend on real OAuth providers.
The test environment therefore needs to be isolated, reproducible, and safe to
start and destroy locally.

## Options considered

| Option | Pros | Cons |
|---|---|---|
| Use the hosted Supabase database | Matches the deployed environment | Risks data changes, depends on shared state, and makes tests non-reproducible |
| Use a disposable local PostgreSQL database | Isolated, repeatable, and seeded with test fixtures | Requires Docker and local startup/cleanup |
| Mock the database and authentication APIs | Fast and self-contained | Does not exercise the real API, persistence, authorization, or token flow |

## Decision

We will keep Supabase for deployed application environments, but run browser
acceptance tests against a disposable local PostgreSQL database started by
`compose.e2e.yml`. The isolated E2E API profile may issue real app JWTs only
for seeded test identities; tests will not use hosted data or real OAuth
provider sign-in.

## Consequences

- **Good:** E2E tests are safe, repeatable, and exercise the real API,
  database persistence, authorization, and client flows.
- **Bad:** Contributors need Docker, and the test stack requires explicit
  startup and cleanup.
- **Follow-up:** Keep the E2E profile guarded against production profiles and
  hosted database URLs, maintain fixture data, and document the commands for
  running the browser suite.
