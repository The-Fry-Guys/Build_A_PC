# Architecture

## Context — C4 level 1

Members browse parts and manage PC builds. Administrators search users and parts.
GitHub sign-in works on web and Android; Google web and Android flows are implemented,
but real Google Android sign-in still needs signing-key registration and device verification.

```mermaid
flowchart LR
    Member["Member"] -->|"Browse parts and manage builds"| System["Build A PC"]
    Admin["Administrator"] -->|"Search users and parts"| System
    System <-->|"Sign in"| GitHub["GitHub"]
    System <-->|"Web and native sign-in"| Google["Google"]
```

## Containers — C4 level 2

Web and Android share Expo screens, session handling, and API client code. Supabase
hosts PostgreSQL; it is not the authentication provider. The API is deployed on Render;
the Expo web client is currently run locally and has no production host configured here.

```mermaid
flowchart TB
    Person["Member or administrator"]
    subgraph System["Build A PC"]
        Web["Web client — Expo / React Native Web"]
        Android["Android client — Expo / React Native"]
        API["API — Spring Boot / Kotlin"]
        DB[("Database — Supabase PostgreSQL")]
        Web -->|"HTTPS JSON + app JWT"| API
        Android -->|"HTTPS JSON + app JWT"| API
        API -->|"SQL through JDBC / HikariCP"| DB
    end
    Person --> Web
    Person --> Android
    Web -->|"Authorization popup + PKCE"| GitHub["GitHub"]
    Android -->|"Browser + PKCE"| GitHub
    API -->|"Exchange code; fetch verified identity"| GitHub
    Web -->|"Authorization popup + PKCE"| Google["Google"]
    Android -->|"Native Sign-In; ID token to API"| Google
    API -->|"Exchange code; verify ID token with Google public keys"| Google
```

The API issues a one-hour app JWT and enforces ownership and current database admin
roles. Android stores the token in SecureStore; web uses sessionStorage. Provider
secrets stay on the API. Local development uses HTTP; production must use HTTPS.

Build compatibility is evaluated in the API after the ownership check, using the
saved build's native category-detail fields rather than the legacy compatibility
extension table. It checks sockets, RAM type/speed/capacity, M.2 and SATA capacity
and declared M.2 size/interface, CPU-cooler fit, case clearances, front USB, fan
headers, PSU form factor/connectors, and PSU headroom. Every applicable rule returns one of three outcomes:
`COMPATIBLE`, confirmed `INCOMPATIBLE`, or `UNKNOWN` when required catalog values
are absent. It also returns compared values, missing values, quantity-aware totals,
and a `VERIFIED_CATALOG`, `UNVERIFIED_CATALOG`, `INCOMPLETE_CATALOG`, `INFERRED`,
or `ESTIMATED` basis. A populated but not yet source-verified catalog row is not
presented as verified evidence.
Green means every
applicable check is compatible; yellow means an unknown result or incompatible
recommendation; red means a confirmed hard conflict. PSU headroom is explicitly an
estimate, while physical form-factor and PCIe connector checks are confirmed
conflicts. Front-USB port capacity uses a documented header-to-port inference;
PSU modularity remains a descriptive fact rather than a compatibility result. This
keeps web and Android results identical and never treats catalog gaps or price data
as compatibility evidence.

The compatibility endpoint depends on the one-time V4 schema migration and on
source-checked values in the catalog. Migration success alone does not mean the
catalog is ready; checks with missing data generally produce `UNKNOWN`, with known
checker gaps listed in the data requirements. The client displays compatibility
results on My Build and in the parts catalog. See the
[database requirements](compatibility-data-requirements.md) and
[catalog audit](compatibility-audit/README.md) for readiness and known gaps.

See [OAuth sequence](auth-sequence.md), [data model](erd.md),
[API contract](openapi.yaml), [security](security.md), and [decisions](adr/).
