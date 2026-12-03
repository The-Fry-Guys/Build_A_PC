# API compatibility evaluation

Date: 2026-12-01

## Implemented

- Added authenticated `GET /api/v1/builds/{id}/compatibility`. It first applies the
  same ownership lookup used by the other build routes, then evaluates the saved
  selections without changing the build.
- Results are API-owned, so web and Android consume identical rules. Every applicable
  check now returns `COMPATIBLE`, `INCOMPATIBLE`, or `UNKNOWN`; a hard conflict or
  non-blocking recommendation classification; a `VERIFIED_CATALOG`,
  `INCOMPLETE_CATALOG`, `INFERRED`, or `ESTIMATED` basis; compared values; and
  missing values. Unknown is neither a pass
  nor a confirmed failure. `GREEN` means all applicable checks are compatible,
  `YELLOW` means an unknown result or incompatible recommendation, and `RED` means a
  confirmed hard conflict. `compatible` means no confirmed hard conflict exists.
- Hard checks cover CPU/motherboard sockets, one-per-build core-component limits,
  RAM type/slot/capacity limits, M.2 and SATA limits, motherboard/case and GPU/case
  physical fit, PSU/case form factor, and GPU PCIe power connectors. RAM modules,
  drives, fans, headers, ports, connector needs, and CPU/GPU draw are evaluated with
  selected quantities. Front USB and fan-header shortfalls are recommendations.
  PSU headroom is a CPU/GPU-only estimate with a documented 20% multiplier; it is
  never used as proof of connector compatibility. Price is never compatibility evidence.
- Suggestions are returned only for confirmed hard conflicts, and each names the
  requirement it satisfies. PSU modularity remains a descriptive fact, not a check.
- PSU modularity is returned as an informational fact, normalized to fully,
  partially, or non-modular when catalog data uses those forms.
- Added `part_compatibility_details` to the fresh schema and separately runnable
  `V2__compatibility_schema.sql` and `V3__compatibility_capacity_schema.sql` scripts
  for the hosted Supabase schema. It holds the
  structured compatibility fields absent from the imported part tables. The API
  joins it with the existing CPU, motherboard, drive, GPU, PSU, and case detail
  tables in one read query.

## Validation

- Added service-level coverage for hard socket conflicts and explained suggestions,
  unknown missing specifications, quantity-aware RAM/drive/fan totals, estimated PSU
  headroom versus confirmed connectors, and green fully specified builds. Added a
  controller test for the authenticated response contract.

## Deployment requirement

The application does not run Flyway. Apply
`api/src/main/resources/db/migration/V2__compatibility_schema.sql` and then
`V3__compatibility_capacity_schema.sql` to the hosted Supabase database before
releasing this endpoint, and populate compatibility values
for catalog parts. Without required values, the endpoint intentionally returns a
yellow warning instead of claiming that the relevant limit was checked.
