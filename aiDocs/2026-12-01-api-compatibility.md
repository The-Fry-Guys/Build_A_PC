# API compatibility evaluation

Date: 2026-12-01

## Implemented

- Added authenticated `GET /api/v1/builds/{id}/compatibility`. It first applies the
  same ownership lookup used by the other build routes, then evaluates the saved
  selections without changing the build.
- Results are API-owned, so web and Android will consume identical rules. The
  response has `GREEN`/`YELLOW`/`RED` status, exact display summary (`No issues`,
  `Warning`, or `Error`), structured user-actionable issues, affected part IDs,
  and catalog suggestions where the data supports them. `compatible` means no red
  error; warnings do not prevent the computer from operating.
- Red rules cover CPU/motherboard socket mismatch, one-per-build core-component
  limits, RAM type/slot/capacity limits, M.2 and SATA limits, motherboard/case and
  GPU/case physical fit, and CPU/GPU power demand exceeding a PSU with 20% headroom.
  Front USB header shortfalls are yellow because the PC can work while affected front
  ports do not. Missing values for an otherwise applicable rule are yellow rather
  than a false green result.
- PSU modularity is returned as an informational fact, normalized to fully,
  partially, or non-modular when catalog data uses those forms.
- Added `part_compatibility_details` to the fresh schema and a separately runnable
  `V2__compatibility_schema.sql` for the hosted Supabase schema. It holds the
  structured compatibility fields absent from the imported part tables. The API
  joins it with the existing CPU, motherboard, drive, GPU, PSU, and case detail
  tables in one read query.

## Validation

- Added service-level coverage for red socket/slot/capacity/power results, yellow
  front-I/O results, green fully specified builds, PSU modularity, and socket
  suggestions. Added a controller test for the authenticated response contract.
- Focused backend tests pass:
  `BuildCompatibilityServiceTests` (4 tests) and `PCBuildControllerTest` (6 tests).

## Deployment requirement

The application does not run Flyway. Apply
`api/src/main/resources/db/migration/V2__compatibility_schema.sql` to the hosted
Supabase database before releasing this endpoint, and populate compatibility values
for catalog parts. Without required values, the endpoint intentionally returns a
yellow warning instead of claiming that the relevant limit was checked.
