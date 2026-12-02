package com.example.demo

import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Repository
import java.sql.ResultSet
import java.util.UUID

/** Reads the selected catalog parts and the specific hardware data needed by compatibility rules. */
@Repository
class CompatibilitySnapshotRepository(private val jdbc: JdbcTemplate) {
    /** Fetches all data for one saved build in one query, preserving selected quantities. */
    fun findForBuild(buildId: UUID): List<CompatibilityPartSnapshot> = jdbc.query(
        BUILD_PARTS_QUERY,
        { resultSet, _ -> resultSet.toSnapshot() },
        buildId,
    )

    /** Returns processors that match a motherboard socket. */
    fun findCpuSuggestions(socket: String): List<CompatiblePartSuggestion> = jdbc.query(
        """
            SELECT part.id AS part_id, part.category, part.name
            FROM public.catalog_parts part
            JOIN public.part_compatibility_details compatibility ON compatibility.part_id = part.id
            WHERE part.category = 'cpu'
              AND upper(trim(compatibility.cpu_socket)) = upper(trim(?))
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
        cpuSocket = getString("cpu_socket"),
        cpuTdpWatts = getIntOrNull("cpu_tdp_watts"),
        motherboardSocket = getString("motherboard_socket"),
        motherboardFormFactor = getString("motherboard_form_factor"),
        motherboardMemorySlots = getIntOrNull("motherboard_memory_slots"),
        motherboardMaxMemoryGb = getIntOrNull("motherboard_max_memory_gb"),
        motherboardFanHeaders = getIntOrNull("motherboard_fan_headers"),
        memoryType = getString("memory_type"),
        memoryModulesPerKit = getIntOrNull("memory_modules_per_kit"),
        memoryCapacityGbPerKit = getIntOrNull("memory_capacity_gb_per_kit"),
        motherboardM2Slots = getIntOrNull("motherboard_m2_slots"),
        motherboardSataPorts = getIntOrNull("motherboard_sata_ports"),
        motherboardUsb3Headers = getIntOrNull("motherboard_usb3_headers"),
        motherboardUsbCHeaders = getIntOrNull("motherboard_usb_c_headers"),
        storageInterface = getString("storage_interface"),
        storageFormFactor = getString("storage_form_factor"),
        fanHeaderRequirements = getIntOrNull("fan_header_requirements"),
        psuWattage = getIntOrNull("psu_wattage"),
        psuModularity = getString("psu_modularity"),
        psuFormFactor = getString("psu_form_factor"),
        psuPciePowerConnectors = getIntOrNull("psu_pcie_power_connectors"),
        gpuLengthMm = getIntOrNull("gpu_length_mm"),
        gpuPowerDrawWatts = getIntOrNull("gpu_power_draw_watts"),
        gpuRequiredPciePowerConnectors = getIntOrNull("gpu_required_pcie_power_connectors"),
        caseMaxGpuLengthMm = getIntOrNull("case_max_gpu_length_mm"),
        caseSupportedMotherboardFormFactors = getString("case_supported_motherboard_form_factors"),
        caseSupportedPsuFormFactors = getString("case_supported_psu_form_factors"),
        caseUsb3HeaderRequirements = getIntOrNull("case_usb3_header_requirements"),
        caseUsbCHeaderRequirements = getIntOrNull("case_usb_c_header_requirements"),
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
                JOIN public.part_compatibility_details compatibility ON compatibility.part_id = part.id
                WHERE part.category = 'memory'
                  AND upper(trim(compatibility.memory_type)) = upper(trim(?))
                ORDER BY part.name, part.id
                LIMIT 3
            """.trimIndent()

        val MEMORY_SUGGESTIONS_WITH_SLOT_LIMIT_QUERY =
            """
                SELECT part.id AS part_id, part.category, part.name
                FROM public.catalog_parts part
                JOIN public.part_compatibility_details compatibility ON compatibility.part_id = part.id
                WHERE part.category = 'memory'
                  AND upper(trim(compatibility.memory_type)) = upper(trim(?))
                  AND compatibility.memory_modules_per_kit <= ?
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
                    compatibility.cpu_socket,
                    cpu.tdp AS cpu_tdp_watts,
                    motherboard.socket AS motherboard_socket,
                    motherboard.form_factor AS motherboard_form_factor,
                    motherboard.memory_slots AS motherboard_memory_slots,
                    motherboard.max_memory AS motherboard_max_memory_gb,
                    compatibility.motherboard_fan_headers,
                    compatibility.memory_type,
                    compatibility.memory_modules_per_kit,
                    compatibility.memory_capacity_gb_per_kit,
                    compatibility.motherboard_m2_slots,
                    compatibility.motherboard_sata_ports,
                    compatibility.motherboard_usb3_headers,
                    compatibility.motherboard_usb_c_headers,
                    drive.interface AS storage_interface,
                    drive.form_factor AS storage_form_factor,
                    compatibility.fan_header_requirements,
                    psu.wattage AS psu_wattage,
                    psu.modular AS psu_modularity,
                    compatibility.psu_form_factor,
                    compatibility.psu_pcie_power_connectors,
                    gpu.length AS gpu_length_mm,
                    compatibility.gpu_power_draw_watts,
                    compatibility.gpu_required_pcie_power_connectors,
                    compatibility.case_max_gpu_length_mm,
                    compatibility.case_supported_motherboard_form_factors,
                    compatibility.case_supported_psu_form_factors,
                    compatibility.case_usb3_header_requirements,
                    compatibility.case_usb_c_header_requirements
                FROM public.build_parts selection
                JOIN public.catalog_parts part ON part.id = selection.catalog_part_id
                LEFT JOIN public.part_compatibility_details compatibility ON compatibility.part_id = part.id
                LEFT JOIN public.cpu_details cpu ON cpu.part_id = part.id
                LEFT JOIN public.motherboard_details motherboard ON motherboard.part_id = part.id
                LEFT JOIN public.internal_hard_drive_details drive ON drive.part_id = part.id
                LEFT JOIN public.power_supply_details psu ON psu.part_id = part.id
                LEFT JOIN public.video_card_details gpu ON gpu.part_id = part.id
                WHERE selection.build_id = ?
                ORDER BY part.id
            """.trimIndent()
    }
}
