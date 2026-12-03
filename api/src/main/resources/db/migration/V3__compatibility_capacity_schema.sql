-- Apply after V2 when the hosted schema already has part_compatibility_details.
-- Fresh local and test databases receive these columns directly from V1.

ALTER TABLE public.part_compatibility_details
    ADD COLUMN IF NOT EXISTS motherboard_fan_headers integer CHECK ((motherboard_fan_headers IS NULL) OR (motherboard_fan_headers >= 0)),
    ADD COLUMN IF NOT EXISTS fan_header_requirements integer CHECK ((fan_header_requirements IS NULL) OR (fan_header_requirements >= 0)),
    ADD COLUMN IF NOT EXISTS psu_form_factor text,
    ADD COLUMN IF NOT EXISTS psu_pcie_power_connectors integer CHECK ((psu_pcie_power_connectors IS NULL) OR (psu_pcie_power_connectors >= 0)),
    ADD COLUMN IF NOT EXISTS gpu_required_pcie_power_connectors integer CHECK ((gpu_required_pcie_power_connectors IS NULL) OR (gpu_required_pcie_power_connectors >= 0)),
    ADD COLUMN IF NOT EXISTS case_supported_psu_form_factors text;
