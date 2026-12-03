-- Apply once to an existing hosted schema. Nullable fields preserve current catalog rows.
BEGIN;

ALTER TABLE public.cpu_details
  ADD COLUMN IF NOT EXISTS socket text,
  ADD COLUMN IF NOT EXISTS power_draw_w numeric;

ALTER TABLE public.memory_details
  ADD COLUMN IF NOT EXISTS memory_type text,
  ADD COLUMN IF NOT EXISTS rated_speed_mt_s integer,
  ADD COLUMN IF NOT EXISTS module_count integer,
  ADD COLUMN IF NOT EXISTS module_capacity_gb numeric;

ALTER TABLE public.motherboard_details
  ADD COLUMN IF NOT EXISTS memory_type text,
  ADD COLUMN IF NOT EXISTS min_memory_speed_mt_s integer,
  ADD COLUMN IF NOT EXISTS max_memory_speed_mt_s integer,
  ADD COLUMN IF NOT EXISTS m2_slot_count integer,
  ADD COLUMN IF NOT EXISTS m2_supported_sizes text[],
  ADD COLUMN IF NOT EXISTS m2_supported_interfaces text[],
  ADD COLUMN IF NOT EXISTS sata_port_count integer,
  ADD COLUMN IF NOT EXISTS case_fan_header_count integer,
  ADD COLUMN IF NOT EXISTS internal_usb2_headers integer,
  ADD COLUMN IF NOT EXISTS internal_usb3_type_a_headers integer,
  ADD COLUMN IF NOT EXISTS internal_usb_type_c_headers integer;

ALTER TABLE public.cpu_cooler_details
  ADD COLUMN IF NOT EXISTS supported_sockets text[],
  ADD COLUMN IF NOT EXISTS cooler_type text,
  ADD COLUMN IF NOT EXISTS height_mm numeric,
  ADD COLUMN IF NOT EXISTS radiator_size_mm integer;

ALTER TABLE public.case_details
  ADD COLUMN IF NOT EXISTS supported_motherboard_form_factors text[],
  ADD COLUMN IF NOT EXISTS max_gpu_length_mm numeric,
  ADD COLUMN IF NOT EXISTS max_cpu_cooler_height_mm numeric,
  ADD COLUMN IF NOT EXISTS psu_form_factor text,
  ADD COLUMN IF NOT EXISTS supported_radiator_sizes_mm integer[],
  ADD COLUMN IF NOT EXISTS front_usb2_ports integer,
  ADD COLUMN IF NOT EXISTS front_usb3_type_a_ports integer,
  ADD COLUMN IF NOT EXISTS front_usb_type_c_ports integer;

ALTER TABLE public.case_fan_details
  ADD COLUMN IF NOT EXISTS header_count integer;

ALTER TABLE public.video_card_details
  ADD COLUMN IF NOT EXISTS power_draw_w numeric,
  ADD COLUMN IF NOT EXISTS recommended_psu_w integer,
  ADD COLUMN IF NOT EXISTS power_connectors text[];

ALTER TABLE public.power_supply_details
  ADD COLUMN IF NOT EXISTS form_factor text,
  ADD COLUMN IF NOT EXISTS atx_version text,
  ADD COLUMN IF NOT EXISTS eps_8_pin_count integer,
  ADD COLUMN IF NOT EXISTS pcie_8_pin_count integer,
  ADD COLUMN IF NOT EXISTS pcie_12vhpwr_count integer,
  ADD COLUMN IF NOT EXISTS pcie_12v2x6_count integer;

ALTER TABLE public.catalog_parts
  ADD COLUMN IF NOT EXISTS price_is_estimate boolean,
  ADD COLUMN IF NOT EXISTS price_source_url text,
  ADD COLUMN IF NOT EXISTS price_checked_at timestamptz,
  ADD COLUMN IF NOT EXISTS specification_source_url text,
  ADD COLUMN IF NOT EXISTS specification_verified_at timestamptz;

DO $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'cpu_details_power_draw_nonnegative') THEN
    ALTER TABLE public.cpu_details ADD CONSTRAINT cpu_details_power_draw_nonnegative CHECK (power_draw_w IS NULL OR power_draw_w >= 0);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'memory_details_module_count_positive') THEN
    ALTER TABLE public.memory_details ADD CONSTRAINT memory_details_module_count_positive CHECK (module_count IS NULL OR module_count > 0);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'memory_details_module_capacity_positive') THEN
    ALTER TABLE public.memory_details ADD CONSTRAINT memory_details_module_capacity_positive CHECK (module_capacity_gb IS NULL OR module_capacity_gb > 0);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'memory_details_speed_positive') THEN
    ALTER TABLE public.memory_details ADD CONSTRAINT memory_details_speed_positive CHECK (rated_speed_mt_s IS NULL OR rated_speed_mt_s > 0);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'motherboard_details_capacity_counts_nonnegative') THEN
    ALTER TABLE public.motherboard_details ADD CONSTRAINT motherboard_details_capacity_counts_nonnegative CHECK (
      (m2_slot_count IS NULL OR m2_slot_count >= 0) AND (sata_port_count IS NULL OR sata_port_count >= 0) AND
      (case_fan_header_count IS NULL OR case_fan_header_count >= 0) AND (internal_usb2_headers IS NULL OR internal_usb2_headers >= 0) AND
      (internal_usb3_type_a_headers IS NULL OR internal_usb3_type_a_headers >= 0) AND (internal_usb_type_c_headers IS NULL OR internal_usb_type_c_headers >= 0));
  END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'case_details_clearances_nonnegative') THEN
    ALTER TABLE public.case_details ADD CONSTRAINT case_details_clearances_nonnegative CHECK (
      (max_gpu_length_mm IS NULL OR max_gpu_length_mm >= 0) AND (max_cpu_cooler_height_mm IS NULL OR max_cpu_cooler_height_mm >= 0) AND
      (front_usb2_ports IS NULL OR front_usb2_ports >= 0) AND (front_usb3_type_a_ports IS NULL OR front_usb3_type_a_ports >= 0) AND
      (front_usb_type_c_ports IS NULL OR front_usb_type_c_ports >= 0));
  END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'case_fan_details_header_count_nonnegative') THEN
    ALTER TABLE public.case_fan_details ADD CONSTRAINT case_fan_details_header_count_nonnegative CHECK (header_count IS NULL OR header_count >= 0);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'video_card_details_power_nonnegative') THEN
    ALTER TABLE public.video_card_details ADD CONSTRAINT video_card_details_power_nonnegative CHECK ((power_draw_w IS NULL OR power_draw_w >= 0) AND (recommended_psu_w IS NULL OR recommended_psu_w > 0));
  END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'power_supply_details_wattage_positive') THEN
    ALTER TABLE public.power_supply_details ADD CONSTRAINT power_supply_details_wattage_positive CHECK (wattage IS NULL OR wattage > 0);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'power_supply_details_connector_counts_nonnegative') THEN
    ALTER TABLE public.power_supply_details ADD CONSTRAINT power_supply_details_connector_counts_nonnegative CHECK (
      (eps_8_pin_count IS NULL OR eps_8_pin_count >= 0) AND (pcie_8_pin_count IS NULL OR pcie_8_pin_count >= 0) AND
      (pcie_12vhpwr_count IS NULL OR pcie_12vhpwr_count >= 0) AND (pcie_12v2x6_count IS NULL OR pcie_12v2x6_count >= 0));
  END IF;
END $$;

COMMIT;
