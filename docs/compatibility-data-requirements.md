# Compatibility database requirements

The API evaluates saved builds using native category-detail tables. It needs the
V4 schema migration and trustworthy catalog specifications to return useful
results. The intended behavior for missing specifications is `UNKNOWN`, never an
assumed zero or proof of compatibility; current exceptions are listed below.
Price is not compatibility evidence.

## 1. Schema setup

For an existing Supabase database, apply
[`V4__native_compatibility_schema.sql`](../api/src/main/resources/db/migration/V4__native_compatibility_schema.sql)
once before deploying an API version that exposes compatibility. The migration
adds nullable columns and checks, preserves catalog rows, and commits its own
transaction. The application does not run Flyway or modify the remote schema.
Fresh local/test databases use the committed initial schema.

The API reads the current `cpu_details`, `cpu_cooler_details`,
`motherboard_details`, `memory_details`, `case_details`, `case_fan_details`,
`video_card_details`, `power_supply_details`, and `catalog_parts` tables. The
historic `part_compatibility_details` table is not read by this endpoint.

## 2. Fields added by V4

| Table | Fields | Used for |
| --- | --- | --- |
| `cpu_details` | `socket`, `power_draw_w` | CPU/motherboard socket and estimated PSU headroom |
| `memory_details` | `memory_type`, `rated_speed_mt_s`, `module_count`, `module_capacity_gb` | RAM generation, total occupied slots, and capacity |
| `motherboard_details` | `memory_type`, `min_memory_speed_mt_s`, `max_memory_speed_mt_s`, `m2_slot_count`, `m2_supported_sizes`, `m2_supported_interfaces`, `sata_port_count`, `case_fan_header_count`, `internal_usb2_headers`, `internal_usb3_type_a_headers`, `internal_usb_type_c_headers` | RAM support, storage slots, case-fan headers, and internal USB headers |
| `cpu_cooler_details` | `supported_sockets`, `cooler_type`, `height_mm`, `radiator_size_mm` | CPU socket and case cooler/radiator fit |
| `case_details` | `supported_motherboard_form_factors`, `max_gpu_length_mm`, `max_cpu_cooler_height_mm`, `psu_form_factor`, `supported_radiator_sizes_mm`, `front_usb2_ports`, `front_usb3_type_a_ports`, `front_usb_type_c_ports` | Board, GPU, cooler, radiator, PSU, and front USB fit/capacity |
| `case_fan_details` | `header_count` | Fan-header recommendation totals |
| `video_card_details` | `power_draw_w`, `recommended_psu_w`, `power_connectors` | Estimated PSU headroom and GPU power connectors |
| `power_supply_details` | `form_factor`, `atx_version`, `eps_8_pin_count`, `pcie_8_pin_count`, `pcie_12vhpwr_count`, `pcie_12v2x6_count` | PSU fit, descriptive ATX version, and recorded connector counts |
| `catalog_parts` | `price_is_estimate`, `price_source_url`, `price_checked_at`, `specification_source_url`, `specification_verified_at` | Price/specification provenance; prices do not affect compatibility |

All V4 fields are nullable so existing rows survive migration. Populate fields
from model-specific manufacturer specifications or reliable model-level sources;
avoid copying generic family values to board-specific products. Keep unknown data
NULL. A verified “none” must be represented explicitly, such as an empty GPU
connector array, rather than as NULL.

## 3. Data the checks need

- **CPU and motherboard:** CPU socket and motherboard socket; CPU power draw if
  estimating headroom.
- **Memory:** RAM type, rated speed, number of modules and capacity per module;
  motherboard type, supported speed range, slot count, and maximum capacity.
- **Storage:** motherboard M.2 slot count, supported M.2 sizes and interfaces, and
  SATA port count; selected drive type/interface/size facts must also be present
  in the corresponding detail rows.
- **Cooler and case:** cooler supported sockets and type; air-cooler height or
  liquid radiator size; case-supported motherboard sizes, GPU clearance, CPU
  cooler clearance, PSU form factor, and supported radiator sizes.
- **Fans and USB:** each selected case fan's `header_count`; motherboard fan-header
  count; case front USB port counts; motherboard internal USB headers. USB and fan
  header capacity results are recommendations/inferences, not hard conflicts.
- **GPU and PSU:** GPU power draw and connector list; PSU wattage, form factor, and
  PCIe connector counts. PSU headroom uses CPU+GPU draw with a 20% multiplier and
  is labeled estimated. It does not establish connector compatibility.

Quantities in the build are included in aggregate counts for memory modules,
drives, fans, and required power connectors. Ensure each selected part has its
own detail row keyed by `part_id` and that numeric capacities use consistent units
(MT/s, GB, mm, W, and connector counts).

## 4. Value conventions and evidence

- M.2 sizes use four-digit strings such as `2280`; interfaces use `NVMe` and/or
  `SATA`.
- GPU connectors use `6-pin`, `8-pin`, `12VHPWR`, or `12V-2x6`; repeated array
  entries mean multiple connectors. Empty array means no external connector is
  needed; NULL means unknown.
- `front_usb2_ports` and `front_usb3_type_a_ports` are compared at two ports per
  motherboard header; Type-C uses one port per header. The API marks these results
  inferred because implementation varies.
- Populate `specification_source_url` and `specification_verified_at` when source
  data has been checked. These are row-level fields, not per-spec provenance; there
  is no `catalog_part_provenance` table in the current schema.
- Estimated/list prices and PSU modularity are informational only. Do not use them
  to declare a build compatible or incompatible.

## 5. Importing the compatibility CSV archive

The archive's `catalog_part_provenance.csv` is a CSV filename, not a table in this
schema. Its `part_id` identifies the `catalog_parts` row; its other columns map to
`catalog_parts.price_is_estimate`, `price_source_url`, `price_checked_at`,
`specification_source_url`, and `specification_verified_at`. Do not create a
permanent `catalog_part_provenance` table just to load this file. Load it into a
temporary/staging table, then update `catalog_parts` by `id = part_id`.

The repository's [`compatibility_csv_import.sql`](../compatibility_csv_import.sql)
does this staging and update through psql `\copy` commands. Extract all nine CSVs
into `/home/kyle/Downloads/compatibility_import_csvs` or edit its `\cd` line;
run it with psql connected to Supabase. It is not executable in Supabase's SQL
Editor because `\copy` is a psql client command.

Treat empty CSV cells as “no update,” not as a request to clear database values.
This archive has blank price-provenance fields throughout, so importing those as
NULL would erase any existing price metadata. Update only target fields whose
staged values are non-empty; preserve current values for blank cells. Keep the
detail CSVs similarly scoped to their named detail tables and match each row by
`part_id`; do not replace whole tables or touch `users`, `pc_builds`, or
`build_parts`.

The reviewed archive has 66,778 provenance rows, but only 25,937 include a
specification source and verification date. Among its detail rows, 1,985 of 4,973
motherboards include memory/M.2 support data, 644 of 2,744 case fans lack header
counts, 80 of 368 liquid coolers lack radiator sizes, and 763 of 6,626 cases lack
supported motherboard form factors. Missing values leave those checks incomplete.

## 6. Known schema/checker gaps

These facts are not fully checkable with the current schema and evaluator:

1. **Legacy 6-pin PCIe GPU power:** GPU data can record `6-pin`, but the PSU schema
   has no 6-pin connector count and the checker does not match it. Add PSU 6-pin
   support and evaluator handling before claiming those GPU power checks are
   verified.
2. **CPU EPS power connector:** the PSU's `eps_8_pin_count` is stored, but there is
   no CPU EPS requirement field or CPU-to-PSU comparison. Add the requirement and
   check if CPU power-connector compatibility is in scope.
3. **Cooler type completeness:** the evaluator needs a recognized air/liquid type
   to select the relevant height or radiator fit rule. At present, a missing or
   unrecognized type skips that fit check instead of returning `UNKNOWN`; fix the
   checker to report missing evidence before treating cooler fit as covered.
4. **Field-level provenance:** catalog-level source URL and verification timestamp
   do not show which field each source supports. Add a per-field provenance model if
   auditability must identify evidence for every compatibility fact.
5. **Unknown GPU connector requirement:** the query currently converts a NULL
   `power_connectors` array to an empty string, which the evaluator interprets as
   no external connector needed. Preserve NULL through the query so unknown
   connector data returns `UNKNOWN` rather than a false pass.

The audit manifest in [`compatibility-audit/`](compatibility-audit/README.md)
records verified corrections, not a completed review of the entire catalog. Its
current review covers 21,119 of 42,234 detail rows, and unreviewed or missing facts
must remain unknown until verified.

## 7. Before release

1. Apply V4 once to the target database and confirm the API database role can read
   the added columns under the existing access policies.
2. Populate and source-check the required values for supported component types;
   preserve NULL when a fact cannot be established.
3. Confirm the API response reports missing fields as `UNKNOWN` and includes the
   compared/missing values and evidence basis, including the GPU connector and
   cooler-type cases listed above.
4. Keep unsupported connector requirements and unreviewed catalog rows explicit as
   gaps; do not label the entire catalog verified based only on migration success.
