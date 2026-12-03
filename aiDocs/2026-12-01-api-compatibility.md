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
- The API reads native category detail tables; it no longer queries the historic
  `part_compatibility_details` extension table. Existing Supabase databases need
  the one-time `V4__native_compatibility_schema.sql` migration before deploying
  this endpoint. V4 adds nullable fields for CPU socket/power, memory type/speed/
  modules, motherboard capacities and headers, cooler fit, case clearances and
  ports, GPU power/connectors, PSU form factor/connectors, and catalog provenance.
  The full field inventory and population guidance are in
  [`docs/compatibility-data-requirements.md`](../docs/compatibility-data-requirements.md).

## Validation

- Added service-level coverage for hard socket conflicts and explained suggestions,
  unknown missing specifications, quantity-aware RAM/drive/fan totals, estimated PSU
  headroom versus confirmed connectors, and green fully specified builds. Added a
  controller test for the authenticated response contract.

## Deployment requirement

The application does not run Flyway. Apply V4 to the hosted Supabase database
before releasing this endpoint, then populate and source-check compatibility values
for catalog parts. The catalog audit remains incomplete, and the current schema and
checker do not fully handle legacy 6-pin GPU power or CPU EPS requirements. Without
required values, checks generally return `UNKNOWN`; known exceptions are documented
in the data requirements (including missing cooler type and NULL GPU connectors).
The client does not yet display compatibility results.
