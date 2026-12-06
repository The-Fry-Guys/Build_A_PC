-- Import compatibility CSV data into the existing Supabase schema.
-- Run with psql, not Supabase SQL Editor: \copy reads files from this computer.
-- First unzip compatibility_import_csvs(3).zip to the directory below, or edit
-- the \cd path to the directory containing the nine CSV files.
-- Prerequisite: apply api/src/main/resources/db/migration/V4__native_compatibility_schema.sql.
-- This script updates matching records only. Blank CSV cells preserve DB values.

\set ON_ERROR_STOP on
\cd '/home/kyle/Downloads/compatibility_import_csvs'

BEGIN;

CREATE TEMP TABLE import_case_details (
    part_id uuid PRIMARY KEY,
    supported_motherboard_form_factors text,
    max_gpu_length_mm text,
    max_cpu_cooler_height_mm text,
    psu_form_factor text,
    supported_radiator_sizes_mm text,
    front_usb2_ports text,
    front_usb3_type_a_ports text,
    front_usb_type_c_ports text
) ON COMMIT DROP;

CREATE TEMP TABLE import_case_fan_details (
    part_id uuid PRIMARY KEY,
    header_count text
) ON COMMIT DROP;

CREATE TEMP TABLE import_catalog_part_provenance (
    part_id uuid PRIMARY KEY,
    price_is_estimate text,
    price_source_url text,
    price_checked_at text,
    specification_source_url text,
    specification_verified_at text
) ON COMMIT DROP;

CREATE TEMP TABLE import_cpu_cooler_details (
    part_id uuid PRIMARY KEY,
    supported_sockets text,
    cooler_type text,
    height_mm text,
    radiator_size_mm text
) ON COMMIT DROP;

CREATE TEMP TABLE import_cpu_details (
    part_id uuid PRIMARY KEY,
    socket text,
    power_draw_w text
) ON COMMIT DROP;

CREATE TEMP TABLE import_memory_details (
    part_id uuid PRIMARY KEY,
    memory_type text,
    rated_speed_mt_s text,
    module_count text,
    module_capacity_gb text
) ON COMMIT DROP;

CREATE TEMP TABLE import_motherboard_details (
    part_id uuid PRIMARY KEY,
    memory_type text,
    min_memory_speed_mt_s text,
    max_memory_speed_mt_s text,
    m2_slot_count text,
    m2_supported_sizes text,
    m2_supported_interfaces text,
    sata_port_count text,
    case_fan_header_count text,
    internal_usb2_headers text,
    internal_usb3_type_a_headers text,
    internal_usb_type_c_headers text
) ON COMMIT DROP;

CREATE TEMP TABLE import_power_supply_details (
    part_id uuid PRIMARY KEY,
    form_factor text,
    atx_version text,
    eps_8_pin_count text,
    pcie_8_pin_count text,
    pcie_12vhpwr_count text,
    pcie_12v2x6_count text
) ON COMMIT DROP;

CREATE TEMP TABLE import_video_card_details (
    part_id uuid PRIMARY KEY,
    power_draw_w text,
    recommended_psu_w text,
    power_connectors text
) ON COMMIT DROP;

\copy import_case_details(part_id, supported_motherboard_form_factors, max_gpu_length_mm, max_cpu_cooler_height_mm, psu_form_factor, supported_radiator_sizes_mm, front_usb2_ports, front_usb3_type_a_ports, front_usb_type_c_ports) FROM 'case_details.csv' WITH (FORMAT csv, HEADER true)
\copy import_case_fan_details(part_id, header_count) FROM 'case_fan_details.csv' WITH (FORMAT csv, HEADER true)
\copy import_catalog_part_provenance(part_id, price_is_estimate, price_source_url, price_checked_at, specification_source_url, specification_verified_at) FROM 'catalog_part_provenance.csv' WITH (FORMAT csv, HEADER true)
\copy import_cpu_cooler_details(part_id, supported_sockets, cooler_type, height_mm, radiator_size_mm) FROM 'cpu_cooler_details.csv' WITH (FORMAT csv, HEADER true)
\copy import_cpu_details(part_id, socket, power_draw_w) FROM 'cpu_details.csv' WITH (FORMAT csv, HEADER true)
\copy import_memory_details(part_id, memory_type, rated_speed_mt_s, module_count, module_capacity_gb) FROM 'memory_details.csv' WITH (FORMAT csv, HEADER true)
\copy import_motherboard_details(part_id, memory_type, min_memory_speed_mt_s, max_memory_speed_mt_s, m2_slot_count, m2_supported_sizes, m2_supported_interfaces, sata_port_count, case_fan_header_count, internal_usb2_headers, internal_usb3_type_a_headers, internal_usb_type_c_headers) FROM 'motherboard_details.csv' WITH (FORMAT csv, HEADER true)
\copy import_power_supply_details(part_id, form_factor, atx_version, eps_8_pin_count, pcie_8_pin_count, pcie_12vhpwr_count, pcie_12v2x6_count) FROM 'power_supply_details.csv' WITH (FORMAT csv, HEADER true)
\copy import_video_card_details(part_id, power_draw_w, recommended_psu_w, power_connectors) FROM 'video_card_details.csv' WITH (FORMAT csv, HEADER true)

-- Abort before updates if any CSV row does not match an existing detail/catalog row.
DO $$
DECLARE
    item record;
    unmatched bigint;
BEGIN
    FOR item IN
        SELECT * FROM (VALUES
            ('import_case_details', 'case_details', 'part_id'),
            ('import_case_fan_details', 'case_fan_details', 'part_id'),
            ('import_cpu_cooler_details', 'cpu_cooler_details', 'part_id'),
            ('import_cpu_details', 'cpu_details', 'part_id'),
            ('import_memory_details', 'memory_details', 'part_id'),
            ('import_motherboard_details', 'motherboard_details', 'part_id'),
            ('import_power_supply_details', 'power_supply_details', 'part_id'),
            ('import_video_card_details', 'video_card_details', 'part_id'),
            ('import_catalog_part_provenance', 'catalog_parts', 'id')
        ) AS files(stage_table, target_table, target_key)
    LOOP
        EXECUTE format(
            'SELECT count(*) FROM pg_temp.%I s LEFT JOIN public.%I t ON t.%I = s.part_id WHERE t.%I IS NULL',
            item.stage_table, item.target_table, item.target_key, item.target_key
        ) INTO unmatched;
        IF unmatched > 0 THEN
            RAISE EXCEPTION '% has % part_id values with no matching row in public.%',
                item.stage_table, unmatched, item.target_table;
        END IF;
    END LOOP;
END $$;

UPDATE public.case_details AS t
SET supported_motherboard_form_factors = COALESCE(NULLIF(btrim(s.supported_motherboard_form_factors), '')::text[], t.supported_motherboard_form_factors),
    max_gpu_length_mm = COALESCE(NULLIF(btrim(s.max_gpu_length_mm), '')::numeric, t.max_gpu_length_mm),
    max_cpu_cooler_height_mm = COALESCE(NULLIF(btrim(s.max_cpu_cooler_height_mm), '')::numeric, t.max_cpu_cooler_height_mm),
    psu_form_factor = COALESCE(NULLIF(btrim(s.psu_form_factor), ''), t.psu_form_factor),
    supported_radiator_sizes_mm = COALESCE(NULLIF(btrim(s.supported_radiator_sizes_mm), '')::integer[], t.supported_radiator_sizes_mm),
    front_usb2_ports = COALESCE(NULLIF(btrim(s.front_usb2_ports), '')::integer, t.front_usb2_ports),
    front_usb3_type_a_ports = COALESCE(NULLIF(btrim(s.front_usb3_type_a_ports), '')::integer, t.front_usb3_type_a_ports),
    front_usb_type_c_ports = COALESCE(NULLIF(btrim(s.front_usb_type_c_ports), '')::integer, t.front_usb_type_c_ports)
FROM import_case_details AS s
WHERE t.part_id = s.part_id;

UPDATE public.case_fan_details AS t
SET header_count = COALESCE(NULLIF(btrim(s.header_count), '')::integer, t.header_count)
FROM import_case_fan_details AS s
WHERE t.part_id = s.part_id;

-- Provenance is stored on catalog_parts; catalog_part_provenance is only the CSV name.
UPDATE public.catalog_parts AS t
SET price_is_estimate = COALESCE(NULLIF(btrim(s.price_is_estimate), '')::boolean, t.price_is_estimate),
    price_source_url = COALESCE(NULLIF(btrim(s.price_source_url), ''), t.price_source_url),
    price_checked_at = COALESCE(NULLIF(btrim(s.price_checked_at), '')::timestamptz, t.price_checked_at),
    specification_source_url = COALESCE(NULLIF(btrim(s.specification_source_url), ''), t.specification_source_url),
    specification_verified_at = COALESCE(NULLIF(btrim(s.specification_verified_at), '')::timestamptz, t.specification_verified_at)
FROM import_catalog_part_provenance AS s
WHERE t.id = s.part_id;

UPDATE public.cpu_cooler_details AS t
SET supported_sockets = COALESCE(NULLIF(btrim(s.supported_sockets), '')::text[], t.supported_sockets),
    cooler_type = COALESCE(NULLIF(btrim(s.cooler_type), ''), t.cooler_type),
    height_mm = COALESCE(NULLIF(btrim(s.height_mm), '')::numeric, t.height_mm),
    radiator_size_mm = COALESCE(NULLIF(btrim(s.radiator_size_mm), '')::integer, t.radiator_size_mm)
FROM import_cpu_cooler_details AS s
WHERE t.part_id = s.part_id;

UPDATE public.cpu_details AS t
SET socket = COALESCE(NULLIF(btrim(s.socket), ''), t.socket),
    power_draw_w = COALESCE(NULLIF(btrim(s.power_draw_w), '')::numeric, t.power_draw_w)
FROM import_cpu_details AS s
WHERE t.part_id = s.part_id;

UPDATE public.memory_details AS t
SET memory_type = COALESCE(NULLIF(btrim(s.memory_type), ''), t.memory_type),
    rated_speed_mt_s = COALESCE(NULLIF(btrim(s.rated_speed_mt_s), '')::integer, t.rated_speed_mt_s),
    module_count = COALESCE(NULLIF(btrim(s.module_count), '')::integer, t.module_count),
    module_capacity_gb = COALESCE(NULLIF(btrim(s.module_capacity_gb), '')::numeric, t.module_capacity_gb)
FROM import_memory_details AS s
WHERE t.part_id = s.part_id;

UPDATE public.motherboard_details AS t
SET memory_type = COALESCE(NULLIF(btrim(s.memory_type), ''), t.memory_type),
    min_memory_speed_mt_s = COALESCE(NULLIF(btrim(s.min_memory_speed_mt_s), '')::integer, t.min_memory_speed_mt_s),
    max_memory_speed_mt_s = COALESCE(NULLIF(btrim(s.max_memory_speed_mt_s), '')::integer, t.max_memory_speed_mt_s),
    m2_slot_count = COALESCE(NULLIF(btrim(s.m2_slot_count), '')::integer, t.m2_slot_count),
    m2_supported_sizes = COALESCE(NULLIF(btrim(s.m2_supported_sizes), '')::text[], t.m2_supported_sizes),
    m2_supported_interfaces = COALESCE(NULLIF(btrim(s.m2_supported_interfaces), '')::text[], t.m2_supported_interfaces),
    sata_port_count = COALESCE(NULLIF(btrim(s.sata_port_count), '')::integer, t.sata_port_count),
    case_fan_header_count = COALESCE(NULLIF(btrim(s.case_fan_header_count), '')::integer, t.case_fan_header_count),
    internal_usb2_headers = COALESCE(NULLIF(btrim(s.internal_usb2_headers), '')::integer, t.internal_usb2_headers),
    internal_usb3_type_a_headers = COALESCE(NULLIF(btrim(s.internal_usb3_type_a_headers), '')::integer, t.internal_usb3_type_a_headers),
    internal_usb_type_c_headers = COALESCE(NULLIF(btrim(s.internal_usb_type_c_headers), '')::integer, t.internal_usb_type_c_headers)
FROM import_motherboard_details AS s
WHERE t.part_id = s.part_id;

UPDATE public.power_supply_details AS t
SET form_factor = COALESCE(NULLIF(btrim(s.form_factor), ''), t.form_factor),
    atx_version = COALESCE(NULLIF(btrim(s.atx_version), ''), t.atx_version),
    eps_8_pin_count = COALESCE(NULLIF(btrim(s.eps_8_pin_count), '')::integer, t.eps_8_pin_count),
    pcie_8_pin_count = COALESCE(NULLIF(btrim(s.pcie_8_pin_count), '')::integer, t.pcie_8_pin_count),
    pcie_12vhpwr_count = COALESCE(NULLIF(btrim(s.pcie_12vhpwr_count), '')::integer, t.pcie_12vhpwr_count),
    pcie_12v2x6_count = COALESCE(NULLIF(btrim(s.pcie_12v2x6_count), '')::integer, t.pcie_12v2x6_count)
FROM import_power_supply_details AS s
WHERE t.part_id = s.part_id;

UPDATE public.video_card_details AS t
SET power_draw_w = COALESCE(NULLIF(btrim(s.power_draw_w), '')::numeric, t.power_draw_w),
    recommended_psu_w = COALESCE(NULLIF(btrim(s.recommended_psu_w), '')::integer, t.recommended_psu_w),
    power_connectors = COALESCE(NULLIF(btrim(s.power_connectors), '')::text[], t.power_connectors)
FROM import_video_card_details AS s
WHERE t.part_id = s.part_id;

COMMIT;

\echo 'Compatibility CSV import committed. Each UPDATE command above reports its matched row count.'
