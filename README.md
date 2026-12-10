# Build_A_PC

Project 3 for CST438 Software Engineering

## Quick setup and launch steps

You can access the currently hosted website at:
[https://build-a-pc-bprm.onrender.com/](https://build-a-pc-bprm.onrender.com/)

After creating `.env`, run the matching command from the repository root to load
its variables into the current terminal before running tests or local commands.
Docker Compose also reads the root `.env` automatically.

**Linux/macOS (Bash):**

```bash
set -a
source .env
set +a
```

**Windows (PowerShell; for the simple `KEY=value` entries in `.env`):**

```powershell
Get-Content .env | Where-Object { $_ -match '^\s*[^#].*=' } | ForEach-Object {
  $name, $value = $_ -split '=', 2
  Set-Item -Path "Env:$($name.Trim())" -Value $value.Trim()
}
```

### Local Website, API, Database

1. From terminal clone repo and enter it:

```bash
git clone https://github.com/The-Fry-Guys/Build_A_PC.git
cd Build_A_PC
cp .env.example .env
cp client/.env.example client/.env
```

2. Fill in the root .env with a local database password and API signing key. OAuth settings are only needed if you want to sign in; guest catalog browsing works without them.
3. Start website, API, and database:
```bash
docker compose up --build
```
4. Open [http://localhost:8081](http://localhost:8081). The API health check is located at [http://localhost:8080/actuator/health](http://localhost:8080)

#### To Stop:
1. Stop everything with `Ctrl+C`, then run `docker compose down` from the repository root.

The local database starts without catalog parts.

### Local Website with hosted API and database
From the repository root, run:

```bash
docker compose -f compose.yml -f compose.hosted.yml --profile hosted up --build
```

Open [http://localhost:8081](http://localhost:8081). This runs the website on your computer and uses the Render API and its Supabase database. Stop it with:

```bash
docker compose -f compose.yml -f compose.hosted.yml --profile hosted down
```

### Android App

For emulator development against the local API:

1. Start the local Compose stack using the steps above.
2. Install Android Studio and its Android SDK; create and start an emulator.
3. From `client/`, install dependencies and launch the app:

   `npm ci`<br>
   `npm run android:emulator`

The emulator uses 10.0.2.2 to reach the API running on your computer.

To build and install the standalone APK configured for the hosted Render API, start the Pixel_9 emulator, then run this from `client/`:

`npm ci`<br>
`npm run android:emulator:apk`

That script targets Render directly; it does not use the local Compose API.

## Quick Testing Steps

Needs Docker, Node.js 24, and Java 21.

### API tests & Coverage

Docker must be running.

1. From `api/`:
```bash
./gradlew build --no-daemon --console=plain
```

### Website & App Tests

1. From `client/`:

```bash
npm ci
npm tsc --noEmit
npm test -- --runInBand --coverage --forceExit
```

To also run the Expo Android App and web export checks:

```bash
npx expo export --platform android --output-dir dist/android
npx expo export --platform web --output-dir dist/web
```

### Browser tests on desktop and mobile

Docker Desktop must be launched.

These use their own disposable API and database. Run from the repository root:

```bash
docker compose --env-file /dev/null -f compose.e2e.yml -p buildapc-e2e up --build -d
```

Then from `client/`:

```bash
npm ci
npx playwright install chromium
npm run test:e2e -- --workers=1
```

When the tests finish, return to the repository root and remove the test stack and its data:

```bash
docker compose --env-file /dev/null -f compose.e2e.yml -p buildapc-e2e down --volumes
```

These browser tests cover desktop and mobile layouts, guest browsing, and test-account build flows. They use fixture sign-in, so they do not test real GitHub or Google login.

### Importer tests

From the repository root:

```bash
python3 -B -m unittest discover -s scripts/tests -v
```

### Supabase connection check

This is an optional, read-only API test. From `api/`, provide `COMPOSE_DB_URL`, `DB_USER`, and `DB_PASSWORD` to the shell, then run:

```bash
./gradlew supabaseTest
```

The task does not load `.env` files. In this branch it expects `COMPOSE_DB_URL` for the JDBC URL, along with `DB_USER` and `DB_PASSWORD`.




> **Compatibility catalog status:** the compatibility CSVs are structurally
> aligned with V4, but their data is incomplete. In the reviewed archive, 1,985
> of 4,973 motherboards have memory/M.2 specifications, 644 of 2,744 case fans
> lack header counts, and 80 of 368 liquid coolers lack radiator sizes. The
> current checker also cannot verify legacy 6-pin GPU power or CPU EPS connector
> needs.

---

## Project documentation

[Architecture](docs/architecture.md) · [Decisions](docs/adr/) ·
[Security](docs/security.md) · [Runbook](docs/runbook.md) ·
[Demo](docs/demo.md) · [Visitor onboarding](docs/onboarding.md) ·
[Admin tools](docs/admin-tools.md) · [API contract](docs/openapi.yaml)

## Start the project with Docker Compose **(ONLY IMPORTANT PART FOR DEMO BUILD)**

You need Git and Docker Engine or Docker Desktop with Docker Compose v2. Run the
commands below from the repository root (`Build_A_PC/`), not from `api/`.
By default, Docker starts Expo, the Spring API, and a local PostgreSQL database.

1. Clone the repository and create the environment files:

   ```bash
   git clone https://github.com/The-Fry-Guys/Build_A_PC.git
   cd Build_A_PC
   cp .env.example .env
   cp client/.env.example client/.env
   ```

   Set a local `DB_PASSWORD` and set `APP_JWT_SECRET_BASE64` to the output of
   `openssl rand -base64 32`. GitHub sign-in needs the OAuth settings described
   below; the catalog is public.

2. Build and start Expo, the local API, and PostgreSQL:

   ```bash
   docker compose up --build
   ```

3. Open [http://localhost:8081](http://localhost:8081). The local API health
   check is [here](http://localhost:8080/actuator/health). Press `Ctrl+C` to stop;
   `docker compose down` stops the stack and keeps the database volume.

To run Expo against the deployed Render API without starting local API/Postgres,
run this from the repository root:

```bash
docker compose -f compose.yml -f compose.hosted.yml --profile hosted up --build
```

Docker Compose has no `up --hosted` flag; the override file selects the hosted
API URL and leaves the local API/database stopped. Stop hosted mode with
`docker compose -f compose.yml -f compose.hosted.yml --profile hosted down`.
Stop local mode with `docker compose down`.

Choose **Browse parts as a guest** to search and filter the catalog, including
part names and prices, without signing in. GitHub sign-in is required to manage
builds and access account features; the catalog also remains directly accessible
at `/parts`.

The local database schema is initialized on first start and has no catalog rows
by default. `docker compose down` keeps its data volume; add `--volumes` only when
you intentionally want to delete local database data.

### Local compatibility testing with an exported catalog

With Docker running, Python 3 installed, and the normal root/client environment
files configured, run from the repository root:

```bash
python3 scripts/local-compatibility.py --start
```

The command reads `.temp/supabase-export/catalog-data.sql` and the nine CSVs in
`.temp/compatibility_import_csvs(3)/`. Use `--dump /path/to/catalog-data.sql` and
`--csv-dir /path/to/csv-directory` for other locations, or `--validate-only` to
check the files without starting Docker. Exported data stays Git-ignored.

The importer validates IDs and categories, loads catalog/detail records, and
overlays the compatibility CSVs in one transaction. Re-running updates matching
parts without duplicating them and preserves local users and builds. Provenance
CSV fields map to `catalog_parts`; blank specifications remain unknown. The
current local schema must contain the imported columns; older database volumes
may need the local compatibility schema migration before importing.

`--start` also builds and starts the local API and web client, explicitly selecting
the Compose database and `http://localhost:8080/api/v1` for this run. It does not
change hosted Supabase data or the normal hosted-API default. Open
<http://localhost:8081> and sign in again if an existing browser session belongs
to the hosted database.

For a manual check, add **Asus PRIME B550M-A** and **HP EX900** to My Build. The
imported board has two M.2 slots: quantities 1 and 2 should have no storage
conflict, quantity 3 should show an M.2 capacity conflict, and decreasing back to
2 should clear it. **AMD Ryzen 5 5600** matches that board's imported AM4 socket;
**Intel Core i3-12100** should produce a socket conflict. Results follow the
imported specifications; loading them does not independently verify their
accuracy. Missing data produces warnings.

Stop with `docker compose down` (without `--volumes`) to keep the
catalog and saved builds. Run the setup command again to restart. Importer
validation tests: `python3 -B -m unittest discover -s scripts/tests -v`.

## Render API

The API is deployed at <https://build-a-pc-w99e.onrender.com>; its health check is
<https://build-a-pc-w99e.onrender.com/actuator/health>. The root
[`render.yaml`](render.yaml) describes the API service. Expo web is currently run
locally with Docker or Expo CLI; this repository does not configure a production
web-client host. Keep database and OAuth credentials in Render's environment,
never in Git or `EXPO_PUBLIC_*` values.

## Expo development

Install Node.js 24.x and npm. From `client/`, run `npm ci`, then
`npx expo start --web`; Expo reads `client/.env`. Set `EXPO_PUBLIC_API_URL` to a
URL ending in `/api/v1`. Use `http://localhost:8080/api/v1` for a browser with
the local API, `http://10.0.2.2:8080/api/v1` for an Android emulator, or the
computer's reachable LAN address for a physical device. For the complete local
Docker stack, use the Compose command above instead.

### Standalone APK testing (Pixel 9)

Install Android Studio with Android SDK Platform 36, Build-Tools, Platform-Tools,
and the emulator. Create and start a virtual device named `Pixel_9`. Configure the
root `.env` and `client/.env`; Docker is not needed when the API uses the hosted
Supabase database.

The APK command checks Java before prebuild or bundling. It uses `JAVA_HOME` if
set (including in `client/.env.local`), otherwise searches `PATH`, standard Android
Studio installations, and common system JDK folders. It requires a full JDK with
`javac`; Java 17–26 is accepted for the current Gradle 9.4.1 wrapper. JDK 21 is
recommended; Android Studio's bundled Java 25 has also been tested locally.
If Java is missing, install JDK 21 or Android Studio and retry. The script prints
the selected Java directory and only changes the build's child environment.

For nonstandard installations, add absolute paths to the Git-ignored
`client/.env.local` (no `export`, `~`, or `$HOME`):

```dotenv
JAVA_HOME=/absolute/path/to/jdk
ANDROID_HOME=/absolute/path/to/Android/Sdk
```

On Windows, forward slashes work, for example
`JAVA_HOME=C:/Program Files/Android/Android Studio/jbr`. SDK installation, a
running emulator, and Google signing-key registration are still required.

1. Start **Pixel_9** in Android Studio → Device Manager.
2. From `api/`, load the root `.env` into the shell and start the backend:

   ```bash
   set -a
   source ../.env
   set +a
   ./gradlew bootRun
   ```

   Windows PowerShell: use `.\load_env.ps1` instead.

3. In another terminal opened in `client/`, build, install, and open the app:

   ```bash
   npm run android:emulator:apk
   ```

4. Wait for the app to open, then test GitHub sign-in, restarting the app, and
   logout. This standalone build does **not** need Metro running.

The command targets Pixel_9 and currently uses the hosted Render API. Its emulator
network policy permits local HTTP only to `10.0.2.2`; it restores normal generated
network settings afterward.
The APK is saved at `client/android/app/build/outputs/apk/release/app-release.apk`.
Rebuild with this command after code changes; this setup is for emulator testing,
not production or physical phones.

## Spring Boot development

Use Java 21. From `api/`, load the root `.env` and start the API:

```bash
set -a
source ../.env
set +a
./gradlew bootRun
```

To build the API Docker image manually, run
`docker build -f api/Dockerfile .` from the repository root.

- `curl -i http://localhost:8080/api/v1/` returns API information.
- `curl -i http://localhost:8080/actuator/health` reports database readiness (200 UP or 503 DOWN).
- Responses include `X-Request-ID`; find that ID in the API logs. See the concise [scenario runbook](docs/runbook.md).
- `curl -i 'http://localhost:8080/api/v1/parts?page=0&size=10'` returns a catalog page.
- `curl -i http://localhost:8080/api/v1/parts/{id}` returns a part by UUID.
- [Admin tools (PRD-6)](docs/admin-tools.md) explains admin provisioning and supported app behavior.

API docs: [Swagger UI](http://localhost:8080/swagger-ui/index.html) displays the
handwritten contract at `/openapi.yaml`; SpringDoc's generated implemented routes
are at `/v3/api-docs`. See [the OAuth sequence](docs/auth-sequence.md).

Local API startup defaults to `localhost:5432/buildapc`; Docker Compose overrides
that URL to the `db` service. For Supabase, set `DB_URL`, `DB_USER`, and
`DB_PASSWORD` in the process environment. Copy the JDBC host and username from
the Supabase dashboard's Connect dialog; shared pooler usernames include the
project reference (typically `postgres.<project-ref>`). See the
[Supabase connection guide](https://supabase.com/docs/guides/database/connecting-to-postgres).
An `ENOIDENTIFIER` / `no tenant identifier provided` response means the pooler could
not identify the target project; check the supplied shared-pooler username first.
Hibernate does not create or alter the remote schema. The existing schema must
match [`docs/erd.md`](docs/erd.md). In particular, apply
`api/src/main/resources/db/migration/V4__native_compatibility_schema.sql` once to
an existing Supabase database before deploying the compatibility endpoint; the
application does not run this migration automatically. V4 adds nullable native
compatibility fields and catalog provenance without deleting existing rows.

The catalog and admin user directory accept `q`, `page`, and `size`:

- `GET /api/v1/parts?q=memory&page=0&size=10` searches public part names/categories.
- `GET /api/v1/admin/users?q=member&page=0&size=10` searches user email/display name;
  it requires an API bearer token and a current database role of `ADMIN`.
- `GET /api/v1/parts/price-range` returns listed-price bounds. Catalog search also
  accepts inclusive `minPrice` and `maxPrice` filters.
- Both directories also accept an exact record UUID in `q`. Private user results use
  `Cache-Control: no-store`.

These directory pages contain `content`, `page`, `size`, `totalElements`, and `totalPages`.
Page indexes start at 0; page size defaults to 10 and must be between 1 and 100.
Catalog results sort by ID. An empty or out-of-range page returns empty content;
invalid paging parameters return 400 Problem Details. See `docs/openapi.yaml` for
the implemented API contract, including compatibility checks.

The authenticated build controller exposes `GET /api/v1/builds`, `POST /api/v1/builds`,
`GET /api/v1/builds/{id}`, `PUT /api/v1/builds/{id}`, `PATCH /api/v1/builds/{id}`,
and `DELETE /api/v1/builds/{id}`.
Build listing is paginated and returns the signed-in user's saved builds, newest first.
Builds store an optional budget and selected parts; updates and deletion require ownership.
Administrators can update or delete users at `/api/v1/admin/users/{id}` and update or
delete catalog parts at `/api/v1/parts/{id}`. Part deletion is rejected while a saved
build references that part. Saved and unsaved compatibility checks use the same rules.
The authenticated `GET /api/v1/builds/{id}/compatibility` evaluates a saved build
using native category-detail data without changing it. Results distinguish confirmed
conflicts from unknowns when specifications are missing. The client also presents
compatibility results for saved and unsaved builds. See
[`docs/compatibility-data-requirements.md`](docs/compatibility-data-requirements.md)
for required database fields and known schema gaps.

`PATCH /api/v1/me` updates only the signed-in user's display name with
`{"displayName":"Austin"}`. Profile editing uses PATCH; the existing PUT route is
also supported for older clients. `PATCH /api/v1/builds/{id}` accepts
`{"budget":500}` to change only an owned build's budget, or `{"budget":null}` to
clear it. Empty patches are rejected. Names, parts, and quantities are preserved.
The client uses this PATCH when finalizing a budget-only edit to a loaded saved
build; other build edits still use PUT, and new builds use POST. Budget edits
remain drafts until Finalize Build or Save Build is submitted. No database migration is needed.

### CI and test coverage

GitHub Actions checks the API build/tests and 70% JaCoCo line-coverage threshold,
builds both Docker images, typechecks and tests the client, exports Android and web
bundles, scans committed history with Gitleaks, and reports Detekt findings. From `api/`, run
`./gradlew build --no-daemon --console=plain`; this runs the API tests and enforces
the configured coverage threshold. Reports are written to
`api/build/reports/jacoco/test/html/index.html` and
`api/build/reports/jacoco/test/jacocoTestReport.xml`.

From `client/`, reproduce the Expo CI steps with `npx tsc --noEmit`,
`npm test -- --runInBand --coverage --forceExit`,
`npx expo export --platform android --output-dir dist/android`, and
`npx expo export --platform web --output-dir dist/web`.

The JaCoCo HTML report shows overall API coverage, while the 70% API build
gate applies to the service and authorization classes selected in
`api/build.gradle`. Client coverage and its 70% thresholds apply to the files
listed in `client/jest.config.cjs`, not every client screen.

### Browser acceptance tests

The browser suite uses a disposable local database and test-only accounts, not
the hosted database or real OAuth sign-in. From the repository root, with Docker
running and ports 8080 and 8081 free:

```bash
docker compose --env-file /dev/null -f compose.e2e.yml -p buildapc-e2e up --build -d
cd client
npx playwright install chromium
npm run test:e2e -- --workers=1
cd ..
docker compose --env-file /dev/null -f compose.e2e.yml -p buildapc-e2e down
```

The tests cover guest browsing, OAuth popup setup, admin access, and a signed-in
user saving and reopening a budgeted build. The test API issues fixture tokens;
real GitHub and Google sign-in still require the manual configuration below.

### API tests

Each running API instance uses at most 3 database connections and maintains a minimum
of 1 idle connection. Both the local test profile and the Supabase integration tests
limit their pools to 1 connection, with no minimum idle connections. The Supabase
connection check reuses the read-only transaction's connection. These limits apply
per application context, so multiple running instances still share Supabase's total
session capacity. Restart existing API processes to apply the new settings.

From `api/`, run `./gradlew test` with Docker running. Database-backed tests use
disposable PostgreSQL 16 Testcontainers initialized from the committed SQL schema;
no Supabase credentials or manually initialized test database are required.
`ApiHttpIntegrationTests` uses REST Assured against a real test server and that
Postgres database, covering login, JWTs, 400/401/403/404/409, and documentation.
GitHub's identity client and Google's verification boundary are mocked; cryptographic
Google verification has separate tests. No real provider login is needed.
Run account repository tests alone with
`./gradlew test --tests com.example.demo.AccountRepositoryTests`.

To verify the actual Supabase connection, supply `DB_URL`, `DB_USER`, and `DB_PASSWORD` through
your existing secret mechanism and run `./gradlew supabaseTest` from `api/`. This separate,
explicitly invoked task verifies the PostgreSQL driver, Supabase hostname, connection
validity, `SELECT 1`, and a bounded catalog repository query. It uses read-only
transactions, disables schema changes and SQL initialization, and works with an empty
catalog. For the shared session pooler, use its dashboard-copied host on port 5432 and
the matching `postgres.<project-ref>` username; `ENOIDENTIFIER` means the host and user
did not identify a Supabase project. The task does not load `.env` files. It fails if
credentials, network access, or the expected schema are unavailable. Passing the isolated tests alone does not prove that
the remote Supabase connection works.

## GitHub OAuth configuration

The auth contract is in `docs/openapi.yaml`: `POST /api/v1/auth/github` accepts
`{ code, codeVerifier, redirectUri }` and returns `{ token, user }`;
`GET /api/v1/me` requires our API-issued Bearer JWT. GitHub login, account
persistence, JWT validation, CORS, session restoration, and logout are implemented
for Expo web and Android.

1. Copy the root `.env.example` to `.env`, and `client/.env.example` to `client/.env`.
   Both local files are ignored by Git. Fill in your database settings; the root
   template uses local Postgres, while `DB_URL` can also point to Supabase.
2. Reuse the team's web and Android GitHub **OAuth Apps**; teammates do not need
   separate registrations. For a new setup, register two apps under GitHub Settings
   → Developer settings → OAuth Apps. Register
   callback `http://localhost:8081/auth` for the web app and `client://auth` for the
   Expo Android app. Keep the existing Expo scheme `client` in `client/app.json`.
3. Put each registration's client ID and secret in the corresponding root
   `GITHUB_WEB_*` or `GITHUB_ANDROID_*` variables. Copy only the client IDs into
   the matching `EXPO_PUBLIC_GITHUB_*` variables in `client/.env`.
4. Generate the API signing key with `openssl rand -base64 32` and set
   `APP_JWT_SECRET_BASE64` locally. Keep the default one-hour TTL (`PT1H`). Never
   place client secrets or signing keys in `EXPO_PUBLIC_*` variables.
5. Set `EXPO_PUBLIC_API_URL` to the API base URL including `/api/v1`. Android
   emulators use `http://10.0.2.2:8080/api/v1`; physical devices need the computer's
   reachable LAN address. Web uses `http://localhost:8080/api/v1`.

Expo reads `client/.env` when started from `client/`. Docker Compose loads the
environment files for services it starts and applies its settings for the local
database and API.

The configured web and Android redirect URIs define the exact allowlist:
the API selects the matching server-owned credentials and rejects other URIs.
The browser origin allowlist defaults to `http://localhost:8081` via
`APP_CORS_ORIGINS`; native callbacks are not browser CORS origins. Production will
need separate callback registrations/configuration and an explicit HTTPS origin.
No refresh tokens or account linking are part of this increment.

## Google OAuth — web

Google web and Android login paths are implemented. Real Android Google sign-in
remains to be checked after registering the build's signing SHA-1.
`POST /api/v1/auth/google` accepts web `{ code, code_verifier, redirect_uri }` or
Android `{ idToken }` (never both), and returns `{ token, user }`. Both providers share app JWTs, `/me`, storage, and logout.

1. Use a Google **Web application** OAuth client with origin `http://localhost:8081`
   and callback `http://localhost:8081/auth`. Request only `openid email profile`.
2. In the root `.env`, set `GOOGLE_WEB_CLIENT_ID`, `GOOGLE_WEB_CLIENT_SECRET`, and
   `GOOGLE_WEB_REDIRECT_URI=http://localhost:8081/auth`.
3. Copy only the ID to `EXPO_PUBLIC_GOOGLE_WEB_CLIENT_ID` in `client/.env`.
   Compose supplies this public ID from the root settings.
4. Start the API from `api/` with `.\load_env.ps1` (PowerShell) or
   `bash load_env.sh` (Linux/macOS), then run
   `npm run web -- --port 8081` from `client/`. Check login, refresh, logout,
   sign-in again, and cancellation/retry. An email already registered through GitHub
   returns 409; accounts are not automatically linked.

Android setup:

1. Register an **Android OAuth client** in the same Google Cloud project, using
   package `com.anonymous.client` and the SHA-1 of the key actually signing the APK.
   Reuse the registration if the package/key pair is already registered.
2. Reuse `EXPO_PUBLIC_GOOGLE_WEB_CLIENT_ID` on Android; it must match the backend's
   `GOOGLE_WEB_CLIENT_ID`. No Android client secret, Firebase, or downloaded JSON is needed.
3. From `client/`, print the configured development key's SHA-1 in PowerShell:

   ```powershell
   & "$env:JAVA_HOME\bin\keytool.exe" -list -v -keystore .\signing\android-debug.jks -alias androiddebugkey -storepass android | Select-String 'SHA1:'
   ```

   This path applies when `APP_ANDROID_DEBUG_KEYSTORE=./signing/android-debug.jks`.
   Otherwise inspect `android/app/debug.keystore` after prebuild. Register each
   teammate's signing key, or securely share the team's development key; never commit it.
4. Start the API, use a Google Play-enabled emulator, and run
   `npm run android:emulator:apk` from `client/`. Rebuild after installing the native
   dependency; Expo Go and an old APK cannot load it. Native Android uses autolinking;
   do not add Firebase configuration or an iOS URL scheme for this Android-only setup.
5. Test Google login, cancellation/retry, restart, logout, and GitHub login. A signing
   key change may require uninstalling the old APK first (clears its local app data).
   `DEVELOPER_ERROR` / code 10 means to check the package, SHA-1 and Web client ID.

Tests: from `api/`, run `./gradlew test --tests 'com.example.demo.Google*'`;
from `client/`, run `npm test -- --runInBand`. Automated tests use synthetic
provider responses and tokens; real browser login was checked locally. Android
registration and interactive sign-in are manual checks, not claims made by these tests.

## Database schema reference

The existing hosted Supabase schema is documented in [docs/erd.md](docs/erd.md),
based on the team's 2026-11-09 export. It includes current defaults, nullable fields,
category values, foreign-key behavior, and differences from the planned auth schema.
The export is context only; do not run it as a migration or recreate hosted tables.


## Live build compatibility

Signed-in users see current-build compatibility on My Build and a compact status
in the parts catalog. Results refresh after edits, including before the first save.
Drives, RAM kits, case fans, and GPUs support multiple models and quantities;
other categories keep one selection. RAM quantity counts kits, not individual modules.
Conflicts explain the affected parts and do not block adding parts or saving drafts.
Expand compatibility evidence for compared specifications, missing data, and alternatives.

The client calls `POST /api/v1/builds/compatibility/preview` against the configured API.
Deploy/rebuild the updated API before using this UI against Render, and apply Kyle's
compatibility schema migrations to existing databases as documented. No additional
schema migration is required for previewing. An API error is shown with Retry; it
is never presented as compatibility success. Checks cover selected parts only,
so a green result does not mean the PC is complete or every catalog fact is verified.

The real-browser regression test in `client/src/test/e2e/compatibility.spec.ts` uses only the
isolated Compose database and fixture users. It adds three M.2 drives to a two-slot
motherboard, checks the conflict, reduces the quantity, and scans both screens with axe.
