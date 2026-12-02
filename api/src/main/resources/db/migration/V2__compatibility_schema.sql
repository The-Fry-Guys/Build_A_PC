-- Apply this once to the existing hosted Supabase schema before deploying the
-- compatibility endpoint. Fresh local and test databases receive the same table
-- directly from V1__initial_schema.sql.

CREATE TABLE IF NOT EXISTS public.part_compatibility_details (
    part_id uuid PRIMARY KEY REFERENCES public.catalog_parts(id) ON DELETE CASCADE,
    cpu_socket text,
    memory_type text,
    memory_modules_per_kit integer CHECK ((memory_modules_per_kit IS NULL) OR (memory_modules_per_kit > 0)),
    memory_capacity_gb_per_kit integer CHECK ((memory_capacity_gb_per_kit IS NULL) OR (memory_capacity_gb_per_kit > 0)),
    motherboard_m2_slots integer CHECK ((motherboard_m2_slots IS NULL) OR (motherboard_m2_slots >= 0)),
    motherboard_sata_ports integer CHECK ((motherboard_sata_ports IS NULL) OR (motherboard_sata_ports >= 0)),
    motherboard_usb3_headers integer CHECK ((motherboard_usb3_headers IS NULL) OR (motherboard_usb3_headers >= 0)),
    motherboard_usb_c_headers integer CHECK ((motherboard_usb_c_headers IS NULL) OR (motherboard_usb_c_headers >= 0)),
    motherboard_fan_headers integer CHECK ((motherboard_fan_headers IS NULL) OR (motherboard_fan_headers >= 0)),
    fan_header_requirements integer CHECK ((fan_header_requirements IS NULL) OR (fan_header_requirements >= 0)),
    psu_form_factor text,
    psu_pcie_power_connectors integer CHECK ((psu_pcie_power_connectors IS NULL) OR (psu_pcie_power_connectors >= 0)),
    gpu_power_draw_watts integer CHECK ((gpu_power_draw_watts IS NULL) OR (gpu_power_draw_watts > 0)),
    gpu_required_pcie_power_connectors integer CHECK ((gpu_required_pcie_power_connectors IS NULL) OR (gpu_required_pcie_power_connectors >= 0)),
    case_max_gpu_length_mm integer CHECK ((case_max_gpu_length_mm IS NULL) OR (case_max_gpu_length_mm > 0)),
    case_supported_motherboard_form_factors text,
    case_supported_psu_form_factors text,
    case_usb3_header_requirements integer CHECK ((case_usb3_header_requirements IS NULL) OR (case_usb3_header_requirements >= 0)),
    case_usb_c_header_requirements integer CHECK ((case_usb_c_header_requirements IS NULL) OR (case_usb_c_header_requirements >= 0))
);

ALTER TABLE public.part_compatibility_details ENABLE ROW LEVEL SECURITY;
