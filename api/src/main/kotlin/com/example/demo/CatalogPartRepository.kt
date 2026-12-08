package com.example.demo

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.JpaSpecificationExecutor
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import jakarta.persistence.LockModeType
import java.math.BigDecimal
import java.util.UUID

/** Provides catalog persistence, UUID lookup, and database pagination through JPA. */
interface CatalogPartRepository : JpaRepository<CatalogPart, UUID>, JpaSpecificationExecutor<CatalogPart> {
    /** Returns the smallest listed catalog price, ignoring parts without a price. */
    @Query("select min(part.price) from CatalogPart part")
    /** Handles find Minimum Price. */
    fun findMinimumPrice(): BigDecimal?

    /** Returns the largest listed catalog price, ignoring parts without a price. */
    @Query("select max(part.price) from CatalogPart part")
    /** Handles find Maximum Price. */
    fun findMaximumPrice(): BigDecimal?

    /** Returns catalog parts in a requested category using bounded pagination. */
    fun findByCategory(category: String, pageable: Pageable): Page<CatalogPart>

    /** Returns catalog parts ordered by how many units appear in saved builds. */
    @Query(
        value = """
            SELECT part.*
            FROM public.catalog_parts part
            LEFT JOIN public.build_parts selection ON selection.catalog_part_id = part.id
            GROUP BY part.id
            ORDER BY COALESCE(SUM(selection.quantity), 0) DESC, part.id ASC
        """,
        countQuery = "SELECT COUNT(*) FROM public.catalog_parts",
        nativeQuery = true,
    )
    /** Handles find Most Used. */
    fun findMostUsed(pageable: Pageable): Page<CatalogPart>

    /** Filters catalog parts by search text, category, price bounds, and category-specific detail columns. */
    @Query(
        value = """
            SELECT cp.*
            FROM public.catalog_parts cp
            LEFT JOIN public.cpu_details cpu ON cpu.part_id = cp.id
            LEFT JOIN public.motherboard_details mb ON mb.part_id = cp.id
            LEFT JOIN public.video_card_details gpu ON gpu.part_id = cp.id
            LEFT JOIN public.power_supply_details psu ON psu.part_id = cp.id
            LEFT JOIN public.case_details pc_case ON pc_case.part_id = cp.id
            WHERE (CAST(:searchPattern AS text) IS NULL
                   OR LOWER(cp.name) LIKE CAST(:searchPattern AS text) ESCAPE '!'
                   OR LOWER(cp.category) LIKE CAST(:searchPattern AS text) ESCAPE '!'
                   OR cp.id = CAST(:searchId AS uuid))
              AND (CAST(:category AS text) IS NULL OR cp.category = CAST(:category AS text))
              AND (CAST(:minPrice AS numeric) IS NULL OR (cp.price IS NOT NULL AND cp.price >= CAST(:minPrice AS numeric)))
              AND (CAST(:maxPrice AS numeric) IS NULL OR (cp.price IS NOT NULL AND cp.price <= CAST(:maxPrice AS numeric)))
              AND (CAST(:minCores AS integer) IS NULL OR cpu.core_count >= CAST(:minCores AS integer))
              AND (CAST(:maxTdp AS integer) IS NULL OR cpu.tdp <= CAST(:maxTdp AS integer))
              AND (CAST(:microarchitecture AS text) IS NULL OR LOWER(cpu.microarchitecture) LIKE LOWER(CONCAT('%', CAST(:microarchitecture AS text), '%')))
              AND (CAST(:socket AS text) IS NULL OR LOWER(mb.socket) = LOWER(CAST(:socket AS text)))
              AND (CAST(:formFactor AS text) IS NULL OR LOWER(mb.form_factor) = LOWER(CAST(:formFactor AS text)))
              AND (CAST(:minMemorySlots AS integer) IS NULL OR mb.memory_slots >= CAST(:minMemorySlots AS integer))
              AND (CAST(:chipset AS text) IS NULL OR LOWER(gpu.chipset) LIKE LOWER(CONCAT('%', CAST(:chipset AS text), '%')))
              AND (CAST(:minMemory AS numeric) IS NULL OR gpu.memory >= CAST(:minMemory AS numeric))
              AND (CAST(:maxLength AS numeric) IS NULL OR gpu.length <= CAST(:maxLength AS numeric))
              AND (CAST(:minWattage AS integer) IS NULL OR psu.wattage >= CAST(:minWattage AS integer))
              AND (CAST(:efficiency AS text) IS NULL OR LOWER(psu.efficiency) = LOWER(CAST(:efficiency AS text)))
              AND (CAST(:modular AS text) IS NULL OR LOWER(psu.modular) = LOWER(CAST(:modular AS text)))
              AND (CAST(:caseType AS text) IS NULL OR LOWER(pc_case.type) LIKE LOWER(CONCAT('%', CAST(:caseType AS text), '%')))
              AND (CAST(:color AS text) IS NULL OR LOWER(pc_case.color) LIKE LOWER(CONCAT('%', CAST(:color AS text), '%')))
            ORDER BY cp.name ASC, cp.id ASC
        """,
        countQuery = """
            SELECT COUNT(*)
            FROM public.catalog_parts cp
            LEFT JOIN public.cpu_details cpu ON cpu.part_id = cp.id
            LEFT JOIN public.motherboard_details mb ON mb.part_id = cp.id
            LEFT JOIN public.video_card_details gpu ON gpu.part_id = cp.id
            LEFT JOIN public.power_supply_details psu ON psu.part_id = cp.id
            LEFT JOIN public.case_details pc_case ON pc_case.part_id = cp.id
            WHERE (CAST(:searchPattern AS text) IS NULL
                   OR LOWER(cp.name) LIKE CAST(:searchPattern AS text) ESCAPE '!'
                   OR LOWER(cp.category) LIKE CAST(:searchPattern AS text) ESCAPE '!'
                   OR cp.id = CAST(:searchId AS uuid))
              AND (CAST(:category AS text) IS NULL OR cp.category = CAST(:category AS text))
              AND (CAST(:minPrice AS numeric) IS NULL OR (cp.price IS NOT NULL AND cp.price >= CAST(:minPrice AS numeric)))
              AND (CAST(:maxPrice AS numeric) IS NULL OR (cp.price IS NOT NULL AND cp.price <= CAST(:maxPrice AS numeric)))
              AND (CAST(:minCores AS integer) IS NULL OR cpu.core_count >= CAST(:minCores AS integer))
              AND (CAST(:maxTdp AS integer) IS NULL OR cpu.tdp <= CAST(:maxTdp AS integer))
              AND (CAST(:microarchitecture AS text) IS NULL OR LOWER(cpu.microarchitecture) LIKE LOWER(CONCAT('%', CAST(:microarchitecture AS text), '%')))
              AND (CAST(:socket AS text) IS NULL OR LOWER(mb.socket) = LOWER(CAST(:socket AS text)))
              AND (CAST(:formFactor AS text) IS NULL OR LOWER(mb.form_factor) = LOWER(CAST(:formFactor AS text)))
              AND (CAST(:minMemorySlots AS integer) IS NULL OR mb.memory_slots >= CAST(:minMemorySlots AS integer))
              AND (CAST(:chipset AS text) IS NULL OR LOWER(gpu.chipset) LIKE LOWER(CONCAT('%', CAST(:chipset AS text), '%')))
              AND (CAST(:minMemory AS numeric) IS NULL OR gpu.memory >= CAST(:minMemory AS numeric))
              AND (CAST(:maxLength AS numeric) IS NULL OR gpu.length <= CAST(:maxLength AS numeric))
              AND (CAST(:minWattage AS integer) IS NULL OR psu.wattage >= CAST(:minWattage AS integer))
              AND (CAST(:efficiency AS text) IS NULL OR LOWER(psu.efficiency) = LOWER(CAST(:efficiency AS text)))
              AND (CAST(:modular AS text) IS NULL OR LOWER(psu.modular) = LOWER(CAST(:modular AS text)))
              AND (CAST(:caseType AS text) IS NULL OR LOWER(pc_case.type) LIKE LOWER(CONCAT('%', CAST(:caseType AS text), '%')))
              AND (CAST(:color AS text) IS NULL OR LOWER(pc_case.color) LIKE LOWER(CONCAT('%', CAST(:color AS text), '%')))
        """,
        nativeQuery = true,
    )
    fun findFilteredWithSpecs(
        @Param("searchPattern") searchPattern: String?,
        @Param("searchId") searchId: UUID?,
        @Param("category") category: String?,
        @Param("minPrice") minPrice: BigDecimal?,
        @Param("maxPrice") maxPrice: BigDecimal?,
        @Param("minCores") minCores: Int?,
        @Param("maxTdp") maxTdp: Int?,
        @Param("microarchitecture") microarchitecture: String?,
        @Param("socket") socket: String?,
        @Param("formFactor") formFactor: String?,
        @Param("minMemorySlots") minMemorySlots: Int?,
        @Param("chipset") chipset: String?,
        @Param("minMemory") minMemory: BigDecimal?,
        @Param("maxLength") maxLength: BigDecimal?,
        @Param("minWattage") minWattage: Int?,
        @Param("efficiency") efficiency: String?,
        @Param("modular") modular: String?,
        @Param("caseType") caseType: String?,
        @Param("color") color: String?,
        pageable: Pageable,
    ): Page<CatalogPart>

    /** Serializes administrative deletion against inserts of build selections referencing the part. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select part from CatalogPart part where part.id = :id")
    /** Handles find By Id For Update. */
    fun findByIdForUpdate(@Param("id") id: UUID): CatalogPart?

}
