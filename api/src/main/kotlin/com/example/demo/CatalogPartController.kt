package com.example.demo

import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.ResponseStatus
import com.fasterxml.jackson.annotation.JsonProperty
import org.springframework.http.MediaType
import org.springframework.http.HttpStatus
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException
import org.springframework.data.jpa.domain.Specification
import jakarta.persistence.criteria.Predicate
import java.math.BigDecimal
import java.util.UUID
import java.time.Instant
import org.springframework.data.domain.PageRequest

/** Exposes database-backed catalog listing and part lookup routes. */
@RestController
@RequestMapping("/api/v1/parts", produces = [MediaType.APPLICATION_JSON_VALUE])
class CatalogPartController(
    private val repository: CatalogPartRepository,
    private val jdbc: JdbcTemplate,
    private val compatibilitySnapshots: CompatibilitySnapshotRepository,
) {
    /** Returns the global listed-price bounds used to scale the catalog range slider. */
    @GetMapping("/price-range")
    /** Handles get Price Range. */
    fun getPriceRange(): CatalogPriceRange = CatalogPriceRange(
        minPrice = repository.findMinimumPrice(),
        maxPrice = repository.findMaximumPrice(),
    )

    /** Returns the requested catalog part or reports a missing resource. */
    @GetMapping("/{id}")
    /** Handles get Part. */
    fun getPart(@PathVariable id: UUID): PartDetailResponse {
        val part = repository.findById(id).orElseThrow { ResourceNotFoundException() }
        val snapshot = compatibilitySnapshots.findForPart(id)
        return part.toDetailResponse(snapshot)
    }

    /** Adds a catalog part through an administrator-only route. */
    @PostMapping(consumes = [MediaType.APPLICATION_JSON_VALUE])
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    /** Handles create Part. */
    fun createPart(@RequestBody request: CatalogPartWriteRequest): PartResponse =
        repository.saveAndFlush(request.toEntity()).toResponse()

    /** Replaces editable catalog fields while retaining the stable ID and creation time. */
    @PutMapping("/{id}", consumes = [MediaType.APPLICATION_JSON_VALUE])
    @Transactional
    /** Handles update Part. */
    fun updatePart(@PathVariable id: UUID, @RequestBody request: CatalogPartWriteRequest): PartResponse {
        val part = repository.findById(id).orElseThrow { ResourceNotFoundException() }
        val validated = request.toEntity()
        if (part.category != validated.category && hasCategoryDetails(part.id)) {
            throw ResponseStatusException(
                HttpStatus.CONFLICT,
                "A part with category-specific details cannot be moved to another category.",
            )
        }
        part.category = validated.category
        part.name = validated.name
        part.price = validated.price
        return repository.saveAndFlush(part).toResponse()
    }

    /** Refuses to remove a part that is selected by a saved build. */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    /** Handles delete Part. */
    fun deletePart(@PathVariable id: UUID) {
        val part = repository.findByIdForUpdate(id) ?: throw ResourceNotFoundException()
        val references = jdbc.queryForObject(
            "SELECT count(*) FROM public.build_parts WHERE catalog_part_id = ?",
            Long::class.java,
            id,
        ) ?: 0L
        if (references > 0) {
            throw ResponseStatusException(HttpStatus.CONFLICT, "This part is selected by one or more saved builds.")
        }
        repository.delete(part)
    }

    /** Returns a bounded page of popular parts or filtered catalog results. */
    @GetMapping
    fun getParts(
        @RequestParam(defaultValue = "0") page: Int,
        @RequestParam(defaultValue = "10") size: Int,
        @RequestParam(required = false) q: String? = null,
        @RequestParam(required = false) category: String? = null,
        @RequestParam(required = false) minPrice: BigDecimal? = null,
        @RequestParam(required = false) maxPrice: BigDecimal? = null,
        @RequestParam(required = false) minCores: Int? = null,
        @RequestParam(required = false) maxTdp: Int? = null,
        @RequestParam(required = false) microarchitecture: String? = null,
        @RequestParam(required = false) socket: String? = null,
        @RequestParam(required = false) formFactor: String? = null,
        @RequestParam(required = false) minMemorySlots: Int? = null,
        @RequestParam(required = false) chipset: String? = null,
        @RequestParam(required = false) minMemory: BigDecimal? = null,
        @RequestParam(required = false) maxLength: BigDecimal? = null,
        @RequestParam(required = false) minWattage: Int? = null,
        @RequestParam(required = false) efficiency: String? = null,
        @RequestParam(required = false) modular: String? = null,
        @RequestParam(required = false) caseType: String? = null,
        @RequestParam(required = false) color: String? = null,
    ): CatalogPartPage {
        val pageable = directoryPage(page, size)
        validatePriceRange(minPrice, maxPrice)
        validateSpecFilters(minCores, maxTdp, minMemorySlots, minMemory, maxLength, minWattage)

        val normalizedQ = q?.trim()?.takeIf { it.isNotEmpty() }
        val selectedCategory = category?.trim()?.takeIf { it.isNotEmpty() }
        val normalizedMicroarch = microarchitecture?.trim()?.takeIf { it.isNotEmpty() }
        val normalizedSocket = socket?.trim()?.takeIf { it.isNotEmpty() }
        val normalizedFormFactor = formFactor?.trim()?.takeIf { it.isNotEmpty() }
        val normalizedChipset = chipset?.trim()?.takeIf { it.isNotEmpty() }
        val normalizedEfficiency = efficiency?.trim()?.takeIf { it.isNotEmpty() }
        val normalizedModular = modular?.trim()?.takeIf { it.isNotEmpty() }
        val normalizedCaseType = caseType?.trim()?.takeIf { it.isNotEmpty() }
        val normalizedColor = color?.trim()?.takeIf { it.isNotEmpty() }

        val hasSpecFilters = listOf<Any?>(
            minCores, maxTdp, normalizedMicroarch,
            normalizedSocket, normalizedFormFactor, minMemorySlots,
            normalizedChipset, minMemory, maxLength,
            minWattage, normalizedEfficiency, normalizedModular,
            normalizedCaseType, normalizedColor,
        ).any { it != null }

        val parts = if (hasSpecFilters) {
            val search = normalizedQ?.let(::directorySearchTerm)
            repository.findFilteredWithSpecs(
                searchPattern = search?.pattern,
                searchId = search?.id,
                category = selectedCategory,
                minPrice = minPrice,
                maxPrice = maxPrice,
                minCores = minCores,
                maxTdp = maxTdp,
                microarchitecture = normalizedMicroarch,
                socket = normalizedSocket,
                formFactor = normalizedFormFactor,
                minMemorySlots = minMemorySlots,
                chipset = normalizedChipset,
                minMemory = minMemory,
                maxLength = maxLength,
                minWattage = minWattage,
                efficiency = normalizedEfficiency,
                modular = normalizedModular,
                caseType = normalizedCaseType,
                color = normalizedColor,
                pageable = PageRequest.of(page, size),
            )
        } else {
            val search = normalizedQ?.let { directorySearch<CatalogPart>(it, "name", "category") }
            val categoryFilter = selectedCategory?.let { selected ->
                Specification<CatalogPart> { root, _, builder -> builder.equal(root.get<String>("category"), selected) }
            }
            val priceFilter = if (minPrice == null && maxPrice == null) null else Specification<CatalogPart> { root, _, builder ->
                val price = root.get<BigDecimal>("price")
                val predicates = mutableListOf<Predicate>(builder.isNotNull(price))
                minPrice?.let { predicates.add(builder.greaterThanOrEqualTo(price, it)) }
                maxPrice?.let { predicates.add(builder.lessThanOrEqualTo(price, it)) }
                builder.and(*predicates.toTypedArray())
            }
            val filters = listOfNotNull(search, categoryFilter, priceFilter)
            when {
                search == null && selectedCategory == null && priceFilter == null -> repository.findMostUsed(pageable)
                search == null && selectedCategory != null && priceFilter == null -> repository.findByCategory(selectedCategory, pageable)
                else -> repository.findAll(filters.reduce { current, next -> current.and(next) }, pageable)
            }
        }

        return CatalogPartPage(
            content = parts.content.map { it.toResponse() },
            page = page,
            size = size,
            totalElements = parts.totalElements,
            totalPages = parts.totalPages,
        )
    }

    /** Detects subtype data that would become inconsistent if the catalog category changed. */
    private fun hasCategoryDetails(id: UUID): Boolean = jdbc.queryForObject(
        """
            SELECT EXISTS (
                SELECT 1
                FROM (
                    SELECT part_id FROM public.case_accessory_details
                    UNION ALL SELECT part_id FROM public.case_details
                    UNION ALL SELECT part_id FROM public.case_fan_details
                    UNION ALL SELECT part_id FROM public.cpu_cooler_details
                    UNION ALL SELECT part_id FROM public.cpu_details
                    UNION ALL SELECT part_id FROM public.external_hard_drive_details
                    UNION ALL SELECT part_id FROM public.fan_controller_details
                    UNION ALL SELECT part_id FROM public.headphones_details
                    UNION ALL SELECT part_id FROM public.internal_hard_drive_details
                    UNION ALL SELECT part_id FROM public.keyboard_details
                    UNION ALL SELECT part_id FROM public.memory_details
                    UNION ALL SELECT part_id FROM public.monitor_details
                    UNION ALL SELECT part_id FROM public.motherboard_details
                    UNION ALL SELECT part_id FROM public.mouse_details
                    UNION ALL SELECT part_id FROM public.optical_drive_details
                    UNION ALL SELECT part_id FROM public.os_details
                    UNION ALL SELECT part_id FROM public.power_supply_details
                    UNION ALL SELECT part_id FROM public.sound_card_details
                    UNION ALL SELECT part_id FROM public.speakers_details
                    UNION ALL SELECT part_id FROM public.thermal_paste_details
                    UNION ALL SELECT part_id FROM public.ups_details
                    UNION ALL SELECT part_id FROM public.video_card_details
                    UNION ALL SELECT part_id FROM public.webcam_details
                    UNION ALL SELECT part_id FROM public.wired_network_card_details
                    UNION ALL SELECT part_id FROM public.wireless_network_card_details
                ) AS details
                WHERE details.part_id = ?
            )
        """.trimIndent(),
        Boolean::class.java,
        id,
    ) ?: false

    /** Handles to Entity. */
    private fun CatalogPartWriteRequest.toEntity(): CatalogPart {
        val normalizedCategory = category.trim()
        val normalizedName = name.trim()
        if (normalizedCategory !in CATEGORIES || normalizedName.isBlank() || normalizedName.length > 255 ||
            price?.let { it.scale() > 2 || it.signum() < 0 || it > MAX_PRICE } == true
        ) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Category, name, or price is invalid.")
        }
        return CatalogPart(category = normalizedCategory, name = normalizedName, price = price)
    }

    /** Rejects negative, over-precision, over-maximum, or inverted catalog price bounds. */
    private fun validatePriceRange(minPrice: BigDecimal?, maxPrice: BigDecimal?) {
        val invalid = listOfNotNull(minPrice, maxPrice).any {
            it.signum() < 0 || it.scale().coerceAtLeast(0) > 2 || it > MAX_PRICE
        } || minPrice != null && maxPrice != null && minPrice > maxPrice
        if (invalid) throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Price range is invalid.")
    }

    /** Rejects negative numeric spec filter bounds. */
    private fun validateSpecFilters(
        minCores: Int?,
        maxTdp: Int?,
        minMemorySlots: Int?,
        minMemory: BigDecimal?,
        maxLength: BigDecimal?,
        minWattage: Int?,
    ) {
        val hasNegativeInt = listOfNotNull(minCores, maxTdp, minMemorySlots, minWattage).any { it < 0 }
        val hasNegativeDecimal = listOfNotNull(minMemory, maxLength).any { it.signum() < 0 }
        if (hasNegativeInt || hasNegativeDecimal) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Spec filter bounds must be nonnegative.")
        }
    }

    private companion object {
        val CATEGORIES = setOf(
            "case-accessory", "case-fan", "case", "cpu-cooler", "cpu", "external-hard-drive",
            "fan-controller", "headphones", "internal-hard-drive", "keyboard", "memory", "monitor",
            "motherboard", "mouse", "optical-drive", "os", "power-supply", "sound-card", "speakers",
            "thermal-paste", "ups", "video-card", "webcam", "wired-network-card", "wireless-network-card",
        )
        val MAX_PRICE = BigDecimal("99999999.99")
    }
}

/** Explicit writable catalog fields; IDs and timestamps are controlled by the server. */
data class CatalogPartWriteRequest(val category: String, val name: String, val price: BigDecimal? = null)

/** Carries catalog results with page indexes and collection totals. */
data class CatalogPartPage(
    val content: List<PartResponse>,
    val page: Int,
    val size: Int,
    val totalElements: Long,
    val totalPages: Int,
)

/** Carries the lowest and highest non-null prices in the public catalog. */
data class CatalogPriceRange(
    @get:JsonProperty("min_price") val minPrice: BigDecimal?,
    @get:JsonProperty("max_price") val maxPrice: BigDecimal?,
)

/** Represents a catalog part using the field names defined by OpenAPI. */
data class PartResponse(
    @get:JsonProperty("part_id") val partId: UUID,
    val category: String,
    val name: String,
    val price: BigDecimal?,
    @get:JsonProperty("created_at") val createdAt: Instant,
)

/** A catalog part plus the verified inputs that the compatibility engine can use. */
data class PartDetailResponse(
    @get:JsonProperty("part_id") val partId: UUID,
    val category: String,
    val name: String,
    val price: BigDecimal?,
    @get:JsonProperty("created_at") val createdAt: Instant,
    @get:JsonProperty("specification_verified") val specificationVerified: Boolean,
    @get:JsonProperty("compatibility_specifications") val compatibilitySpecifications: List<PartCompatibilitySpecification>,
)

/** One human-readable catalog value that participates in the compatibility rules. */
data class PartCompatibilitySpecification(val label: String, val value: String)

/** Maps a persisted catalog part to its public API representation. */
private fun CatalogPart.toResponse() = PartResponse(id, category, name, price, createdAt)

/** Maps only rule inputs, rather than exposing implementation-specific database details. */
private fun CatalogPart.toDetailResponse(snapshot: CompatibilityPartSnapshot?): PartDetailResponse = PartDetailResponse(
    partId = id,
    category = category,
    name = name,
    price = price,
    createdAt = createdAt,
    specificationVerified = snapshot?.specificationVerified ?: false,
    compatibilitySpecifications = snapshot?.compatibilitySpecifications().orEmpty(),
)

/** Returns the category-specific fields consumed by compatibility checks. */
private fun CompatibilityPartSnapshot.compatibilitySpecifications(): List<PartCompatibilitySpecification> {
    fun text(label: String, value: String?): PartCompatibilitySpecification? =
        value?.trim()?.takeIf { it.isNotEmpty() }?.let { PartCompatibilitySpecification(label, it.replace(",", ", ")) }
    fun number(label: String, value: Int?, suffix: String = ""): PartCompatibilitySpecification? =
        value?.let { PartCompatibilitySpecification(label, "$it$suffix") }

    return when (category.lowercase()) {
        "cpu" -> listOfNotNull(text("CPU socket", cpuSocket), number("CPU power draw", cpuTdpWatts, " W"))
        "motherboard" -> listOfNotNull(
            text("Motherboard socket", motherboardSocket), text("Motherboard form factor", motherboardFormFactor),
            number("Memory slots", motherboardMemorySlots), number("Maximum memory", motherboardMaxMemoryGb, " GB"),
            text("Supported memory type", motherboardMemoryType), number("Minimum memory speed", motherboardMinMemorySpeedMtS, " MT/s"),
            number("Maximum memory speed", motherboardMaxMemorySpeedMtS, " MT/s"), number("Case fan headers", motherboardFanHeaders),
            number("M.2 slots", motherboardM2Slots), text("Supported M.2 sizes", motherboardM2SupportedSizes),
            text("Supported M.2 interfaces", motherboardM2SupportedInterfaces), number("SATA ports", motherboardSataPorts),
            number("Internal USB 2 headers", motherboardUsb2Headers), number("Internal USB 3 Type-A headers", motherboardUsb3Headers),
            number("Internal USB Type-C headers", motherboardUsbCHeaders),
        )
        "memory" -> listOfNotNull(
            text("Memory type", memoryType), number("Modules per kit", memoryModulesPerKit),
            number("Capacity per kit", memoryCapacityGbPerKit, " GB"), number("Rated speed", memoryRatedSpeedMtS, " MT/s"),
        )
        "internal-hard-drive" -> listOfNotNull(text("Storage interface", storageInterface), text("Storage form factor", storageFormFactor))
        "case-fan" -> listOfNotNull(number("Fan header requirement", fanHeaderRequirements))
        "power-supply" -> listOfNotNull(
            number("PSU wattage", psuWattage, " W"), text("PSU modularity", psuModularity), text("PSU form factor", psuFormFactor),
            number("EPS 8-pin connectors", psuEps8PinCount), number("PCIe 8-pin connectors", psuPcie8PinCount),
            number("12VHPWR connectors", psuPcie12VhpwrCount), number("12V-2x6 connectors", psuPcie12V2x6Count),
        )
        "video-card" -> listOfNotNull(
            number("GPU length", gpuLengthMm, " mm"), number("GPU power draw", gpuPowerDrawWatts, " W"),
            text("GPU power connectors", gpuPowerConnectors), number("Recommended PSU", gpuRecommendedPsuWatts, " W"),
        )
        "case" -> listOfNotNull(
            number("Maximum GPU length", caseMaxGpuLengthMm, " mm"), text("Supported motherboard form factors", caseSupportedMotherboardFormFactors),
            text("Supported PSU form factor", caseSupportedPsuFormFactors), number("Maximum CPU cooler height", caseMaxCpuCoolerHeightMm, " mm"),
            text("Supported radiator sizes", caseSupportedRadiatorSizesMm), number("Front USB 2 ports", caseFrontUsb2Ports),
            number("Front USB 3 Type-A ports", caseFrontUsb3TypeAPorts), number("Front USB Type-C ports", caseFrontUsbTypeCPorts),
        )
        "cpu-cooler" -> listOfNotNull(
            text("Supported CPU sockets", cpuCoolerSupportedSockets), text("Cooler type", cpuCoolerType),
            number("Cooler height", cpuCoolerHeightMm, " mm"), number("Radiator size", cpuCoolerRadiatorSizeMm, " mm"),
        )
        else -> emptyList()
    }
}
