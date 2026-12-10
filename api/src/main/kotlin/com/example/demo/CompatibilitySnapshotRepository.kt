package com.example.demo

import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Repository
import java.sql.ResultSet
import java.util.UUID

/** Reads the selected catalog parts and the specific hardware data needed by compatibility rules. */
@Repository
class CompatibilitySnapshotRepository(private val jdbc: JdbcTemplate) {
    /** Fetches the compatibility fields for one catalog entry without creating a saved build. */
    fun findForPart(partId: UUID): CompatibilityPartSnapshot? =
        findForSelections(listOf(BuildPartWriteRequest(partId, 1))).singleOrNull()

    /** Fetches all data for one saved build in one query, preserving selected quantities. */
    fun findForBuild(buildId: UUID): List<CompatibilityPartSnapshot> = jdbc.query(
        BUILD_PARTS_QUERY,
        { resultSet, _ -> resultSet.toSnapshot() },
        buildId,
    )

    /** Loads unsaved selections using the same specification joins as saved builds. */
    fun findForSelections(parts: List<BuildPartWriteRequest>): List<CompatibilityPartSnapshot> {
        if (parts.isEmpty()) return emptyList()
        val values = parts.joinToString(", ") { "(?::uuid, ?::integer)" }
        val query = BUILD_PARTS_QUERY
            .replace("FROM public.build_parts selection", "FROM (VALUES $values) AS selection(catalog_part_id, quantity)")
            .replace("WHERE selection.build_id = ?", "")
        val arguments = parts.flatMap { listOf<Any>(it.partId, requireNotNull(it.quantity)) }.toTypedArray()
        return jdbc.query(query, { resultSet, _ -> resultSet.toSnapshot() }, *arguments)
    }

    /** Returns processors that match a motherboard socket. */
    fun findCpuSuggestions(socket: String): List<CompatiblePartSuggestion> = jdbc.query(
        """
            SELECT part.id AS part_id, part.category, part.name
            FROM public.catalog_parts part
            JOIN public.cpu_details cpu ON cpu.part_id = part.id
            WHERE part.category = 'cpu'
              AND upper(trim(cpu.socket)) = upper(trim(?))
            ORDER BY part.name, part.id
            LIMIT 3
        """.trimIndent(),
        { resultSet, _ -> resultSet.toSuggestion() },
        socket,
    )

    /** Returns motherboards that match a CPU socket. */
    fun findMotherboardSuggestions(socket: String): List<CompatiblePartSuggestion> = jdbc.query(
        """
            SELECT part.id AS part_id, part.category, part.name
            FROM public.catalog_parts part
            JOIN public.motherboard_details motherboard ON motherboard.part_id = part.id
            WHERE part.category = 'motherboard'
              AND upper(trim(motherboard.socket)) = upper(trim(?))
            ORDER BY part.name, part.id
            LIMIT 3
        """.trimIndent(),
        { resultSet, _ -> resultSet.toSuggestion() },
        socket,
    )

    /** Returns memory kits of the motherboard's reported generation that fit in its slot count. */
    fun findMemorySuggestions(memoryType: String, memorySlots: Int?): List<CompatiblePartSuggestion> =
        if (memorySlots == null) {
            jdbc.query(
                MEMORY_SUGGESTIONS_QUERY,
                { resultSet, _ -> resultSet.toSuggestion() },
                memoryType,
            )
        } else {
            jdbc.query(
                MEMORY_SUGGESTIONS_WITH_SLOT_LIMIT_QUERY,
                { resultSet, _ -> resultSet.toSuggestion() },
                memoryType,
                memorySlots,
            )
        }

    /** Handles to Snapshot. */
    private fun ResultSet.toSnapshot() = CompatibilityPartSnapshot(
        partId = getObject("part_id", UUID::class.java),
        category = getString("category"),
        name = getString("name"),
        quantity = getInt("quantity"),
        specificationVerified = getObject("specification_verified_at") != null,
        cpuSocket = getString("cpu_socket"),
        cpuTdpWatts = getIntOrNull("cpu_tdp_watts"),
        motherboardSocket = getString("motherboard_socket"),
        motherboardFormFactor = getString("motherboard_form_factor"),
        motherboardMemorySlots = getIntOrNull("motherboard_memory_slots"),
        motherboardMaxMemoryGb = getIntOrNull("motherboard_max_memory_gb"),
        motherboardMemoryType = getString("motherboard_memory_type"),
        motherboardMinMemorySpeedMtS = getIntOrNull("motherboard_min_memory_speed_mt_s"),
        motherboardMaxMemorySpeedMtS = getIntOrNull("motherboard_max_memory_speed_mt_s"),
        motherboardFanHeaders = getIntOrNull("motherboard_fan_headers"),
        memoryType = getString("memory_type"),
        memoryModulesPerKit = getIntOrNull("memory_modules_per_kit"),
        memoryCapacityGbPerKit = getIntOrNull("memory_capacity_gb_per_kit"),
        motherboardM2Slots = getIntOrNull("motherboard_m2_slots"),
        motherboardM2SupportedSizes = getString("motherboard_m2_supported_sizes"),
        motherboardM2SupportedInterfaces = getString("motherboard_m2_supported_interfaces"),
        motherboardSataPorts = getIntOrNull("motherboard_sata_ports"),
        motherboardUsb2Headers = getIntOrNull("motherboard_usb2_headers"),
        motherboardUsb3Headers = getIntOrNull("motherboard_usb3_headers"),
        motherboardUsbCHeaders = getIntOrNull("motherboard_usb_c_headers"),
        memoryRatedSpeedMtS = getIntOrNull("memory_rated_speed_mt_s"),
        storageInterface = getString("storage_interface"),
        storageFormFactor = getString("storage_form_factor"),
        fanHeaderRequirements = getIntOrNull("fan_header_requirements"),
        psuWattage = getIntOrNull("psu_wattage"),
        psuModularity = getString("psu_modularity"),
        psuFormFactor = getString("psu_form_factor"),
        psuEps8PinCount = getIntOrNull("psu_eps_8_pin_count"),
        psuPcie8PinCount = getIntOrNull("psu_pcie_8_pin_count"),
        psuPcie12VhpwrCount = getIntOrNull("psu_pcie_12vhpwr_count"),
        psuPcie12V2x6Count = getIntOrNull("psu_pcie_12v2x6_count"),
        gpuLengthMm = getIntOrNull("gpu_length_mm"),
        gpuPowerDrawWatts = getIntOrNull("gpu_power_draw_watts"),
        gpuPowerConnectors = getString("gpu_power_connectors"),
        gpuRecommendedPsuWatts = getIntOrNull("gpu_recommended_psu_watts"),
        caseMaxGpuLengthMm = getIntOrNull("case_max_gpu_length_mm"),
        caseSupportedMotherboardFormFactors = getString("case_supported_motherboard_form_factors"),
        caseSupportedPsuFormFactors = getString("case_supported_psu_form_factors"),
        caseMaxCpuCoolerHeightMm = getIntOrNull("case_max_cpu_cooler_height_mm"),
        caseSupportedRadiatorSizesMm = getString("case_supported_radiator_sizes_mm"),
        caseFrontUsb2Ports = getIntOrNull("case_front_usb2_ports"),
        caseFrontUsb3TypeAPorts = getIntOrNull("case_front_usb3_type_a_ports"),
        caseFrontUsbTypeCPorts = getIntOrNull("case_front_usb_type_c_ports"),
        cpuCoolerSupportedSockets = getString("cpu_cooler_supported_sockets"),
        cpuCoolerType = getString("cpu_cooler_type"),
        cpuCoolerHeightMm = getIntOrNull("cpu_cooler_height_mm"),
        cpuCoolerRadiatorSizeMm = getIntOrNull("cpu_cooler_radiator_size_mm"),
    )

    /** Handles to Suggestion. */
    private fun ResultSet.toSuggestion() = CompatiblePartSuggestion(
        partId = getObject("part_id", UUID::class.java),
        category = getString("category"),
        name = getString("name"),
    )

    /** Handles get Int Or Null. */
    private fun ResultSet.getIntOrNull(column: String): Int? = (getObject(column) as? Number)?.toInt()

    private companion object {
        val MEMORY_SUGGESTIONS_QUERY =
            """
                SELECT part.id AS part_id, part.category, part.name
                FROM public.catalog_parts part
                JOIN public.memory_details memory ON memory.part_id = part.id
                WHERE part.category = 'memory'
                  AND upper(trim(memory.memory_type)) = upper(trim(?))
                ORDER BY part.name, part.id
                LIMIT 3
            """.trimIndent()

        val MEMORY_SUGGESTIONS_WITH_SLOT_LIMIT_QUERY =
            """
                SELECT part.id AS part_id, part.category, part.name
                FROM public.catalog_parts part
                JOIN public.memory_details memory ON memory.part_id = part.id
                WHERE part.category = 'memory'
                  AND upper(trim(memory.memory_type)) = upper(trim(?))
                  AND memory.module_count <= ?
                ORDER BY part.name, part.id
                LIMIT 3
            """.trimIndent()

        val BUILD_PARTS_QUERY =
            """
                SELECT
                    part.id AS part_id,
                    part.category,
                    part.name,
                    selection.quantity,
                    part.specification_verified_at,
                    cpu.socket AS cpu_socket,
                    cpu.power_draw_w AS cpu_tdp_watts,
                    motherboard.socket AS motherboard_socket,
                    motherboard.form_factor AS motherboard_form_factor,
                    motherboard.memory_slots AS motherboard_memory_slots,
                    motherboard.max_memory AS motherboard_max_memory_gb,
                    motherboard.memory_type AS motherboard_memory_type,
                    motherboard.min_memory_speed_mt_s AS motherboard_min_memory_speed_mt_s,
                    motherboard.max_memory_speed_mt_s AS motherboard_max_memory_speed_mt_s,
                    motherboard.case_fan_header_count AS motherboard_fan_headers,
                    memory.memory_type,
                    memory.module_count AS memory_modules_per_kit,
                    memory.module_capacity_gb AS memory_capacity_gb_per_kit,
                    memory.rated_speed_mt_s AS memory_rated_speed_mt_s,
                    motherboard.m2_slot_count AS motherboard_m2_slots,
                    array_to_string(motherboard.m2_supported_sizes, ',') AS motherboard_m2_supported_sizes,
                    array_to_string(motherboard.m2_supported_interfaces, ',') AS motherboard_m2_supported_interfaces,
                    motherboard.sata_port_count AS motherboard_sata_ports,
                    motherboard.internal_usb2_headers AS motherboard_usb2_headers,
                    motherboard.internal_usb3_type_a_headers AS motherboard_usb3_headers,
                    motherboard.internal_usb_type_c_headers AS motherboard_usb_c_headers,
                    drive.interface AS storage_interface,
                    drive.form_factor AS storage_form_factor,
                    fan.header_count AS fan_header_requirements,
                    psu.wattage AS psu_wattage,
                    psu.modular AS psu_modularity,
                    psu.form_factor AS psu_form_factor,
                    psu.eps_8_pin_count AS psu_eps_8_pin_count,
                    psu.pcie_8_pin_count AS psu_pcie_8_pin_count,
                    psu.pcie_12vhpwr_count AS psu_pcie_12vhpwr_count,
                    psu.pcie_12v2x6_count AS psu_pcie_12v2x6_count,
                    gpu.length AS gpu_length_mm,
                    gpu.power_draw_w AS gpu_power_draw_watts,
                    COALESCE(array_to_string(gpu.power_connectors, ','), '') AS gpu_power_connectors,
                    gpu.recommended_psu_w AS gpu_recommended_psu_watts,
                    case_detail.max_gpu_length_mm AS case_max_gpu_length_mm,
                    array_to_string(case_detail.supported_motherboard_form_factors, ',') AS case_supported_motherboard_form_factors,
                    case_detail.psu_form_factor AS case_supported_psu_form_factors,
                    case_detail.max_cpu_cooler_height_mm AS case_max_cpu_cooler_height_mm,
                    array_to_string(case_detail.supported_radiator_sizes_mm, ',') AS case_supported_radiator_sizes_mm,
                    case_detail.front_usb2_ports AS case_front_usb2_ports,
                    case_detail.front_usb3_type_a_ports AS case_front_usb3_type_a_ports,
                    case_detail.front_usb_type_c_ports AS case_front_usb_type_c_ports,
                    array_to_string(cooler.supported_sockets, ',') AS cpu_cooler_supported_sockets,
                    cooler.cooler_type AS cpu_cooler_type,
                    cooler.height_mm AS cpu_cooler_height_mm,
                    cooler.radiator_size_mm AS cpu_cooler_radiator_size_mm
                FROM public.build_parts selection
                JOIN public.catalog_parts part ON part.id = selection.catalog_part_id
                LEFT JOIN public.cpu_details cpu ON cpu.part_id = part.id
                LEFT JOIN public.cpu_cooler_details cooler ON cooler.part_id = part.id
                LEFT JOIN public.motherboard_details motherboard ON motherboard.part_id = part.id
                LEFT JOIN public.memory_details memory ON memory.part_id = part.id
                LEFT JOIN public.internal_hard_drive_details drive ON drive.part_id = part.id
                LEFT JOIN public.case_fan_details fan ON fan.part_id = part.id
                LEFT JOIN public.power_supply_details psu ON psu.part_id = part.id
                LEFT JOIN public.video_card_details gpu ON gpu.part_id = part.id
                LEFT JOIN public.case_details case_detail ON case_detail.part_id = part.id
                WHERE selection.build_id = ?
                ORDER BY part.id
            """.trimIndent()
    }
}
