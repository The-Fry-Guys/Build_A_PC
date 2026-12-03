# ADR-0004: Use local PostgreSQL for development and browser tests

**Status:** Accepted  
**Date:** 2026-12-02  
**Deciders:** The-Fry-Guys  
**Supersedes:** [ADR-0001](0001-switch-database-hosting-to-supabase.md), replacing its blanket database-hosting choice while retaining Supabase for deployed environments
**Related PR(s):** Pending: local-first Compose change (implemented in commit `e744429`)

---

## Context

ADR-0001 selected Supabase as the database host “from the start.” The project now
needs a local database for the default Compose development stack as well as for
browser acceptance tests. Tests need authenticated users and predictable catalog
and build data without modifying hosted data or depending on real OAuth providers.
Supabase remains the database for the deployed API; local development and tests
must be isolated from it.

## Options considered

| Option | Pros | Cons |
|---|---|---|
| Use Supabase for every environment | Matches the deployed environment | Local development and tests depend on shared hosted state and risk modifying it |
| Use local PostgreSQL for development and tests, Supabase for the deployed API | Isolated local work; hosted deployment remains representative of production | Requires Docker locally and separate database configuration for deployment |
| Mock the database and authentication APIs | Fast and self-contained | Does not exercise the real API, persistence, authorization, or token flow |

## Decision

Use PostgreSQL in the local Compose development stack and a separate disposable
PostgreSQL stack for browser acceptance tests (`compose.e2e.yml`). The deployed
API continues to use Supabase. The isolated E2E API profile may issue real app
JWTs only for seeded test identities; tests do not use hosted data or real OAuth
provider sign-in. This supersedes ADR-0001's environment-wide “from the start”
choice, not its selection of Supabase for deployed environments.

## Consequences

- **Good:** Local development and E2E avoid hosted data; E2E exercises the real
  API, persistence, authorization, and client flows against predictable fixtures.
- **Bad:** Contributors need Docker, and local and hosted database settings must
  stay distinct.
- **Follow-up:** Keep the E2E profile guarded against production profiles and
  hosted database URLs, maintain fixture data, and add the implementing PR link
  when it is opened.
