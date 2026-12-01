# Architecture

## Context — C4 level 1

Members browse parts and manage PC builds. Administrators search users and parts.
GitHub and Google login are implemented on web and Android. Real Google Android
sign-in still needs registration and device verification.

```mermaid
flowchart LR
    Member["Member"] -->|"Browse parts and manage builds"| System["Build A PC"]
    Admin["Administrator"] -->|"Search users and parts"| System
    System <-->|"Sign in"| GitHub["GitHub"]
    System <-->|"Web and native sign-in"| Google["Google"]
```

## Containers — C4 level 2

Web and Android share Expo screens, session handling, and API client code. Supabase
hosts PostgreSQL; it is not the authentication provider. Render is the intended API
host; production deployment has not been verified here.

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
saved build's catalog details. The client receives a tiered, read-only result rather
than duplicating hardware rules locally: green means no applicable issue was found,
yellow identifies non-blocking fit/front-I/O or missing-specification warnings, and
red identifies parts that cannot function together. This keeps web and Android
results identical and makes catalog-data gaps visible instead of treating them as a
successful check.

See [OAuth sequence](auth-sequence.md), [data model](erd.md),
[API contract](openapi.yaml), [security](security.md), and [decisions](adr/).
