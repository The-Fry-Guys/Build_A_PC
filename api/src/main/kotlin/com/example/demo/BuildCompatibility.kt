package com.example.demo

import com.fasterxml.jackson.annotation.JsonProperty
import org.springframework.stereotype.Component
import java.util.UUID
import kotlin.math.ceil

/** Overall build state is the most severe result among its individual checks. */
enum class CompatibilityStatus { GREEN, YELLOW, RED }

/** A check is always a confirmed pass, a confirmed conflict, or not verifiable from catalog data. */
enum class CompatibilityCheckOutcome { COMPATIBLE, INCOMPATIBLE, UNKNOWN }

/** Hard conflicts prevent assembly or operation; recommendations identify a non-blocking limitation or estimate. */
enum class CompatibilityImpact { HARD_CONFLICT, RECOMMENDATION }

/** States whether a result uses catalog values directly, derived catalog values, or an estimate. */
enum class CompatibilityBasis { VERIFIED_CATALOG, UNVERIFIED_CATALOG, INCOMPLETE_CATALOG, INFERRED, ESTIMATED }

/** JSON returned to a build owner after evaluating the selected catalog parts. */
data class BuildCompatibilityResponse(
    val status: CompatibilityStatus,
    val summary: String,
    val compatible: Boolean,
    val checks: List<CompatibilityCheck>,
    val facts: List<CompatibilityFact>,
)

/** One explainable compatibility comparison. Unknown is neither a pass nor a confirmed conflict. */
data class CompatibilityCheck(
    val outcome: CompatibilityCheckOutcome,
    val impact: CompatibilityImpact,
    val basis: CompatibilityBasis,
    val code: String,
    val message: String,
    @get:JsonProperty("part_ids") val partIds: List<UUID>,
    @get:JsonProperty("compared_specifications") val comparedSpecifications: List<CompatibilitySpecification> = emptyList(),
    @get:JsonProperty("missing_specifications") val missingSpecifications: List<MissingCompatibilitySpecification> = emptyList(),
    @get:JsonProperty("suggested_parts") val suggestedParts: List<CompatiblePartSuggestion> = emptyList(),
)

/** A selected catalog value used in a comparison. Aggregate values explicitly include selected quantity. */
data class CompatibilitySpecification(
    @get:JsonProperty("part_id") val partId: UUID,
    val specification: String,
    val value: String,
)

/** A required catalog value that prevents a check from reaching a confirmed result. */
data class MissingCompatibilitySpecification(
    @get:JsonProperty("part_id") val partId: UUID,
    val specification: String,
)

/** A replacement part returned only for a confirmed hard conflict. */
data class CompatiblePartSuggestion(
    @get:JsonProperty("part_id") val partId: UUID,
    val category: String,
    val name: String,
    @get:JsonProperty("satisfies_requirement") val satisfiesRequirement: String = "",
)

/** A non-problem selected-part property, intentionally separate from compatibility checks. */
data class CompatibilityFact(
    @get:JsonProperty("part_id") val partId: UUID,
    val label: String,
    val value: String,
)

/** Null fields are missing catalog values, never zero. */
data class CompatibilityPartSnapshot(
    val partId: UUID,
    val category: String,
    val name: String,
    val quantity: Int,
    val specificationVerified: Boolean = true,
    val cpuSocket: String? = null,
    val cpuTdpWatts: Int? = null,
    val motherboardSocket: String? = null,
    val motherboardFormFactor: String? = null,
    val motherboardMemorySlots: Int? = null,
    val motherboardMaxMemoryGb: Int? = null,
    val motherboardMemoryType: String? = null,
    val motherboardMinMemorySpeedMtS: Int? = null,
    val motherboardMaxMemorySpeedMtS: Int? = null,
    val motherboardFanHeaders: Int? = null,
    val memoryType: String? = null,
    val memoryModulesPerKit: Int? = null,
    val memoryCapacityGbPerKit: Int? = null,
    val motherboardM2Slots: Int? = null,
    val motherboardM2SupportedSizes: String? = null,
    val motherboardM2SupportedInterfaces: String? = null,
    val motherboardSataPorts: Int? = null,
    val motherboardUsb2Headers: Int? = null,
    val motherboardUsb3Headers: Int? = null,
    val motherboardUsbCHeaders: Int? = null,
    val memoryRatedSpeedMtS: Int? = null,
    val storageInterface: String? = null,
    val storageFormFactor: String? = null,
    val fanHeaderRequirements: Int? = null,
    val psuWattage: Int? = null,
    val psuModularity: String? = null,
    val psuFormFactor: String? = null,
    val psuEps8PinCount: Int? = null,
    val psuPcie8PinCount: Int? = null,
    val psuPcie12VhpwrCount: Int? = null,
    val psuPcie12V2x6Count: Int? = null,
    val gpuLengthMm: Int? = null,
    val gpuPowerDrawWatts: Int? = null,
    val gpuPowerConnectors: String? = null,
    val gpuRecommendedPsuWatts: Int? = null,
    val caseMaxGpuLengthMm: Int? = null,
    val caseSupportedMotherboardFormFactors: String? = null,
    val caseSupportedPsuFormFactors: String? = null,
    val caseMaxCpuCoolerHeightMm: Int? = null,
    val caseSupportedRadiatorSizesMm: String? = null,
    val caseFrontUsb2Ports: Int? = null,
    val caseFrontUsb3TypeAPorts: Int? = null,
    val caseFrontUsbTypeCPorts: Int? = null,
    val cpuCoolerSupportedSockets: String? = null,
    val cpuCoolerType: String? = null,
    val cpuCoolerHeightMm: Int? = null,
    val cpuCoolerRadiatorSizeMm: Int? = null,
)

/** Pure rule evaluator. Database lookup and catalog suggestions stay outside this class. */
@Component
class CompatibilityEvaluator {
    /** Evaluates all applicable rules and orders conflicts before unknown and compatible checks. */
    fun evaluate(parts: List<CompatibilityPartSnapshot>): List<CompatibilityCheck> {
        val checks = mutableListOf<CompatibilityCheck>()
        checks += singletonComponentChecks(parts)
        checks += cpuMotherboardChecks(parts)
        checks += memoryChecks(parts)
        checks += storageChecks(parts)
        checks += caseChecks(parts)
        checks += cpuCoolerChecks(parts)
        checks += frontIoChecks(parts)
        checks += fanHeaderChecks(parts)
        checks += psuFormFactorChecks(parts)
        checks += gpuPowerConnectorChecks(parts)
        checks += powerChecks(parts)
        return checks.sortedWith(compareBy<CompatibilityCheck>({ it.outcome.rank() }, { it.impact.rank() }, { it.code }))
    }

    /** Confirms that each selected singleton desktop component has quantity one. */
    private fun singletonComponentChecks(parts: List<CompatibilityPartSnapshot>): List<CompatibilityCheck> =
        listOf("cpu" to "CPU", "motherboard" to "motherboard", "power-supply" to "power supply", "case" to "case")
            .mapNotNull { (category, label) ->
                val selected = parts.inCategory(category)
                if (selected.isEmpty()) return@mapNotNull null
                val quantity = selected.sumOf { it.quantity }
                val specs = selected.map { it.spec("Selected $label quantity", it.quantity.toString()) }
                if (quantity == 1) compatible("${category.code()}_COUNT", "One $label is selected.", selected, specs)
                else incompatible("TOO_MANY_${category.code()}", CompatibilityImpact.HARD_CONFLICT, "This build selects $quantity $label components. A standard desktop build supports one $label.", selected, specs)
            }

    /** Compares the selected CPU and motherboard socket specifications. */
    private fun cpuMotherboardChecks(parts: List<CompatibilityPartSnapshot>): List<CompatibilityCheck> {
        val cpu = parts.singleSelected("cpu") ?: return emptyList()
        val motherboard = parts.singleSelected("motherboard") ?: return emptyList()
        val cpuSocket = cpu.cpuSocket.normalized()
        val motherboardSocket = motherboard.motherboardSocket.normalized()
        val specs = listOfNotNull(cpuSocket?.let { cpu.spec("CPU socket", cpu.cpuSocket!!) }, motherboardSocket?.let { motherboard.spec("Motherboard socket", motherboard.motherboardSocket!!) })
        val missing = listOfNotNull(if (cpuSocket == null) cpu.missing("CPU socket") else null, if (motherboardSocket == null) motherboard.missing("Motherboard socket") else null)
        return listOf(when {
            missing.isNotEmpty() -> unknown("CPU_SOCKET", CompatibilityImpact.HARD_CONFLICT, "Cannot verify CPU socket compatibility because ${missing.describe()} is missing from the catalog.", listOf(cpu, motherboard), specs, missing)
            cpuSocket != motherboardSocket -> incompatible("CPU_SOCKET_MISMATCH", CompatibilityImpact.HARD_CONFLICT, "${cpu.name} requires socket ${cpu.cpuSocket}, but ${motherboard.name} uses socket ${motherboard.motherboardSocket}.", listOf(cpu, motherboard), specs)
            else -> compatible("CPU_SOCKET", "${cpu.name} and ${motherboard.name} both use socket ${cpu.cpuSocket}.", listOf(cpu, motherboard), specs)
        })
    }

    /** Evaluates RAM type, total module count, and total capacity against the motherboard. */
    private fun memoryChecks(parts: List<CompatibilityPartSnapshot>): List<CompatibilityCheck> {
        val motherboard = parts.singleSelected("motherboard") ?: return emptyList()
        val memory = parts.inCategory("memory")
        if (memory.isEmpty()) return emptyList()
        return listOf(memoryTypeCheck(memory, motherboard), memorySpeedCheck(memory, motherboard), memorySlotCheck(memory, motherboard), memoryCapacityCheck(memory, motherboard))
    }

    /** Compares every selected RAM kit's generation with motherboard support. */
    private fun memoryTypeCheck(memory: List<CompatibilityPartSnapshot>, motherboard: CompatibilityPartSnapshot): CompatibilityCheck {
        val specs = listOfNotNull(motherboard.motherboardMemoryType.normalized()?.let { motherboard.spec("Supported RAM type", motherboard.motherboardMemoryType!!) }) + memory.mapNotNull { it.memoryType.normalized()?.let { _ -> it.spec("RAM type", it.memoryType!!) } }
        val missing = listOfNotNull(if (motherboard.motherboardMemoryType.normalized() == null) motherboard.missing("Supported RAM type") else null) + memory.filter { it.memoryType.normalized() == null }.map { it.missing("RAM type") }
        if (missing.isNotEmpty()) return unknown("MEMORY_TYPE", CompatibilityImpact.HARD_CONFLICT, "Cannot verify RAM generation because ${missing.describe()} is missing from the catalog.", memory + motherboard, specs, missing)
        val unsupported = memory.filter { it.memoryType.normalized() != motherboard.motherboardMemoryType.normalized() }
        return if (unsupported.isNotEmpty()) incompatible("MEMORY_TYPE_MISMATCH", CompatibilityImpact.HARD_CONFLICT, "${partNames(unsupported)} does not match ${motherboard.name}'s supported ${motherboard.motherboardMemoryType} memory.", memory + motherboard, specs)
        else compatible("MEMORY_TYPE", "Selected RAM matches ${motherboard.name}'s ${motherboard.motherboardMemoryType} memory support.", memory + motherboard, specs)
    }

    /** Checks whether each RAM kit's rated speed falls within the board's advertised range. */
    private fun memorySpeedCheck(memory: List<CompatibilityPartSnapshot>, motherboard: CompatibilityPartSnapshot): CompatibilityCheck {
        val specs = memory.mapNotNull { it.memoryRatedSpeedMtS?.let { speed -> it.spec("RAM rated speed", "$speed MT/s") } } +
            listOfNotNull(motherboard.motherboardMinMemorySpeedMtS?.let { motherboard.spec("Motherboard minimum RAM speed", "$it MT/s") }, motherboard.motherboardMaxMemorySpeedMtS?.let { motherboard.spec("Motherboard maximum RAM speed", "$it MT/s") })
        val missing = memory.filter { it.memoryRatedSpeedMtS == null }.map { it.missing("RAM rated speed") } +
            listOfNotNull(if (motherboard.motherboardMinMemorySpeedMtS == null) motherboard.missing("Motherboard minimum RAM speed") else null, if (motherboard.motherboardMaxMemorySpeedMtS == null) motherboard.missing("Motherboard maximum RAM speed") else null)
        if (missing.isNotEmpty()) return unknown("MEMORY_SPEED", CompatibilityImpact.RECOMMENDATION, "Cannot assess RAM speed because ${missing.describe()} is missing from the catalog.", memory + motherboard, specs, missing)
        val unsupported = memory.filter { it.memoryRatedSpeedMtS!! !in motherboard.motherboardMinMemorySpeedMtS!!..motherboard.motherboardMaxMemorySpeedMtS!! }
        return if (unsupported.isNotEmpty()) incompatible("MEMORY_SPEED_OUTSIDE_RANGE", CompatibilityImpact.RECOMMENDATION, "${partNames(unsupported)} is rated outside ${motherboard.name}'s advertised ${motherboard.motherboardMinMemorySpeedMtS}-${motherboard.motherboardMaxMemorySpeedMtS} MT/s range; it may run at a lower supported speed.", memory + motherboard, specs)
        else compatible("MEMORY_SPEED", "Selected RAM rated speeds are within ${motherboard.name}'s advertised range.", memory + motherboard, specs, impact = CompatibilityImpact.RECOMMENDATION)
    }

    /** Totals RAM modules across selected quantities and compares them with available slots. */
    private fun memorySlotCheck(memory: List<CompatibilityPartSnapshot>, motherboard: CompatibilityPartSnapshot): CompatibilityCheck {
        val specs = memory.mapNotNull { it.memoryModulesPerKit?.let { count -> it.spec("RAM modules selected", "$count modules per kit × quantity ${it.quantity} = ${count * it.quantity}") } } + listOfNotNull(motherboard.motherboardMemorySlots?.let { motherboard.spec("Motherboard RAM slots", it.toString()) })
        val missing = memory.filter { it.memoryModulesPerKit == null }.map { it.missing("RAM modules per kit") } + listOfNotNull(if (motherboard.motherboardMemorySlots == null) motherboard.missing("Motherboard RAM slots") else null)
        if (missing.isNotEmpty()) return unknown("MEMORY_SLOTS", CompatibilityImpact.HARD_CONFLICT, "Cannot verify total RAM module usage because ${missing.describe()} is missing from the catalog.", memory + motherboard, specs, missing)
        val required = memory.sumOf { it.memoryModulesPerKit!! * it.quantity }
        return if (required > motherboard.motherboardMemorySlots!!) incompatible("MEMORY_SLOTS_EXCEEDED", CompatibilityImpact.HARD_CONFLICT, "Selected RAM needs $required slots, but ${motherboard.name} has ${motherboard.motherboardMemorySlots}.", memory + motherboard, specs)
        else compatible("MEMORY_SLOTS", "Selected RAM uses $required of ${motherboard.motherboardMemorySlots} available slots.", memory + motherboard, specs)
    }

    /** Totals RAM capacity across selected quantities and compares it with the supported maximum. */
    private fun memoryCapacityCheck(memory: List<CompatibilityPartSnapshot>, motherboard: CompatibilityPartSnapshot): CompatibilityCheck {
        val specs = memory.mapNotNull { it.memoryCapacityGbPerKit?.let { capacity -> it.spec("RAM capacity selected", "$capacity GB per kit × quantity ${it.quantity} = ${capacity * it.quantity} GB") } } + listOfNotNull(motherboard.motherboardMaxMemoryGb?.let { motherboard.spec("Motherboard maximum RAM", "$it GB") })
        val missing = memory.filter { it.memoryCapacityGbPerKit == null }.map { it.missing("RAM capacity per kit") } + listOfNotNull(if (motherboard.motherboardMaxMemoryGb == null) motherboard.missing("Motherboard maximum RAM") else null)
        if (missing.isNotEmpty()) return unknown("MEMORY_CAPACITY", CompatibilityImpact.HARD_CONFLICT, "Cannot verify total RAM capacity because ${missing.describe()} is missing from the catalog.", memory + motherboard, specs, missing)
        val total = memory.sumOf { it.memoryCapacityGbPerKit!! * it.quantity }
        return if (total > motherboard.motherboardMaxMemoryGb!!) incompatible("MEMORY_CAPACITY_EXCEEDED", CompatibilityImpact.HARD_CONFLICT, "Selected RAM totals ${total}GB, but ${motherboard.name} supports up to ${motherboard.motherboardMaxMemoryGb}GB.", memory + motherboard, specs)
        else compatible("MEMORY_CAPACITY", "Selected RAM totals ${total}GB within ${motherboard.name}'s ${motherboard.motherboardMaxMemoryGb}GB limit.", memory + motherboard, specs)
    }

    /** Classifies selected drives and checks their total M.2 and SATA port usage. */
    private fun storageChecks(parts: List<CompatibilityPartSnapshot>): List<CompatibilityCheck> {
        val motherboard = parts.singleSelected("motherboard") ?: return emptyList()
        val drives = parts.inCategory("internal-hard-drive")
        if (drives.isEmpty()) return emptyList()
        val classified = drives.associateWith { it.storageConnection() }
        val checks = mutableListOf<CompatibilityCheck>()
        val unknownDrives = classified.filterValues { it == null }.keys.toList()
        if (unknownDrives.isNotEmpty()) checks += unknown("STORAGE_INTERFACE", CompatibilityImpact.HARD_CONFLICT, "Cannot verify storage port usage because ${partNames(unknownDrives)} has no recognizable M.2 or SATA interface.", unknownDrives, emptyList(), unknownDrives.map { it.missing("Storage interface or form factor") })
        StorageConnection.entries.forEach { connection ->
            val selected = classified.filterValues { it?.connection == connection }.keys.toList()
            if (selected.isNotEmpty()) checks += storagePortCheck(selected, motherboard, connection)
        }
        val m2Drives = classified.filterValues { it?.connection == StorageConnection.M2 }.keys.toList()
        if (m2Drives.isNotEmpty()) checks += m2CapabilityChecks(m2Drives, motherboard)
        return checks
    }

    /** Verifies declared M.2 drive sizes and interfaces against the motherboard's supported lists. */
    private fun m2CapabilityChecks(drives: List<CompatibilityPartSnapshot>, motherboard: CompatibilityPartSnapshot): List<CompatibilityCheck> =
        listOf(m2SizeCheck(drives, motherboard), m2InterfaceCheck(drives, motherboard))

    /** Compares M.2 form-factor sizes when catalog entries identify a four-digit module size. */
    private fun m2SizeCheck(drives: List<CompatibilityPartSnapshot>, motherboard: CompatibilityPartSnapshot): CompatibilityCheck {
        val supported = motherboard.motherboardM2SupportedSizes.tokenSet()
        val driveSizes = drives.associateWith { it.storageFormFactor.m2Size() }
        val specs = drives.mapNotNull { driveSizes[it]?.let { size -> it.spec("M.2 drive size", size) } } + listOfNotNull(supported?.let { motherboard.spec("Supported M.2 sizes", motherboard.motherboardM2SupportedSizes!!) })
        val missing = drives.filter { driveSizes[it] == null }.map { it.missing("M.2 drive size") } + listOfNotNull(if (supported == null) motherboard.missing("Supported M.2 sizes") else null)
        if (missing.isNotEmpty()) return unknown("M2_SIZE", CompatibilityImpact.HARD_CONFLICT, "Cannot verify M.2 physical size because ${missing.describe()} is missing from the catalog.", drives + motherboard, specs, missing)
        val unsupported = drives.filter { driveSizes[it] !in supported!! }
        return if (unsupported.isNotEmpty()) incompatible("M2_SIZE_MISMATCH", CompatibilityImpact.HARD_CONFLICT, "${partNames(unsupported)} uses an M.2 size not supported by ${motherboard.name}.", drives + motherboard, specs)
        else compatible("M2_SIZE", "Selected M.2 drive sizes are supported by ${motherboard.name}.", drives + motherboard, specs)
    }

    /** Compares declared M.2 interfaces such as NVMe or SATA with motherboard support. */
    private fun m2InterfaceCheck(drives: List<CompatibilityPartSnapshot>, motherboard: CompatibilityPartSnapshot): CompatibilityCheck {
        val supported = motherboard.motherboardM2SupportedInterfaces.tokenSet()
        val driveInterfaces = drives.associateWith { it.storageInterface.m2Interface() }
        val specs = drives.mapNotNull { driveInterfaces[it]?.let { value -> it.spec("M.2 drive interface", value) } } + listOfNotNull(supported?.let { motherboard.spec("Supported M.2 interfaces", motherboard.motherboardM2SupportedInterfaces!!) })
        val missing = drives.filter { driveInterfaces[it] == null }.map { it.missing("M.2 drive interface") } + listOfNotNull(if (supported == null) motherboard.missing("Supported M.2 interfaces") else null)
        if (missing.isNotEmpty()) return unknown("M2_INTERFACE", CompatibilityImpact.HARD_CONFLICT, "Cannot verify M.2 interface support because ${missing.describe()} is missing from the catalog.", drives + motherboard, specs, missing)
        val unsupported = drives.filter { driveInterfaces[it] !in supported!! }
        return if (unsupported.isNotEmpty()) incompatible("M2_INTERFACE_MISMATCH", CompatibilityImpact.HARD_CONFLICT, "${partNames(unsupported)} uses an M.2 interface not supported by ${motherboard.name}.", drives + motherboard, specs)
        else compatible("M2_INTERFACE", "Selected M.2 drive interfaces are supported by ${motherboard.name}.", drives + motherboard, specs)
    }

    /** Compares the quantity of one drive connection type with its motherboard capacity. */
    private fun storagePortCheck(drives: List<CompatibilityPartSnapshot>, motherboard: CompatibilityPartSnapshot, connection: StorageConnection): CompatibilityCheck {
        val available = if (connection == StorageConnection.M2) motherboard.motherboardM2Slots else motherboard.motherboardSataPorts
        val label = if (connection == StorageConnection.M2) "M.2" else "SATA"
        val code = if (connection == StorageConnection.M2) "M2" else "SATA"
        val basis = if (drives.all { it.storageConnection()?.basis == CompatibilityBasis.VERIFIED_CATALOG }) (drives + motherboard).catalogBasis() else CompatibilityBasis.INFERRED
        val specs = drives.map { it.spec("$label drives selected", "quantity ${it.quantity}") } + listOfNotNull(available?.let { motherboard.spec("Motherboard $label ports", it.toString()) })
        if (available == null) return unknown("${code}_SLOTS", CompatibilityImpact.HARD_CONFLICT, "Cannot verify $label storage capacity because ${motherboard.name}'s $label port count is missing from the catalog.", drives + motherboard, specs, listOf(motherboard.missing("Motherboard $label ports")), basis)
        val required = drives.sumOf { it.quantity }
        return if (required > available) incompatible("${code}_SLOTS_EXCEEDED", CompatibilityImpact.HARD_CONFLICT, "Selected drives need $required $label ports, but ${motherboard.name} has $available.", drives + motherboard, specs, basis)
        else compatible("${code}_SLOTS", "Selected drives use $required of ${motherboard.name}'s $available $label ports.", drives + motherboard, specs, basis)
    }

    /** Checks selected motherboard and GPU physical fit against the selected case. */
    private fun caseChecks(parts: List<CompatibilityPartSnapshot>): List<CompatibilityCheck> {
        val casePart = parts.singleSelected("case") ?: return emptyList()
        val checks = mutableListOf<CompatibilityCheck>()
        parts.singleSelected("motherboard")?.let { checks += motherboardCaseCheck(it, casePart) }
        parts.inCategory("video-card").forEach { checks += gpuClearanceCheck(it, casePart) }
        return checks
    }

    /** Compares motherboard form factor with the case's supported form factors. */
    private fun motherboardCaseCheck(motherboard: CompatibilityPartSnapshot, casePart: CompatibilityPartSnapshot): CompatibilityCheck {
        val supported = casePart.caseSupportedMotherboardFormFactors.formFactors()
        val formFactor = motherboard.motherboardFormFactor.normalizedFormFactor()
        val specs = listOfNotNull(formFactor?.let { motherboard.spec("Motherboard form factor", motherboard.motherboardFormFactor!!) }, supported?.let { casePart.spec("Supported motherboard form factors", casePart.caseSupportedMotherboardFormFactors!!) })
        val missing = listOfNotNull(if (formFactor == null) motherboard.missing("Motherboard form factor") else null, if (supported == null) casePart.missing("Supported motherboard form factors") else null)
        return when {
            missing.isNotEmpty() -> unknown("MOTHERBOARD_CASE_FORM_FACTOR", CompatibilityImpact.HARD_CONFLICT, "Cannot verify motherboard fit because ${missing.describe()} is missing from the catalog.", listOf(motherboard, casePart), specs, missing)
            formFactor !in supported!! -> incompatible("MOTHERBOARD_FORM_FACTOR_MISMATCH", CompatibilityImpact.HARD_CONFLICT, "${motherboard.name} is ${motherboard.motherboardFormFactor}, which ${casePart.name} does not support.", listOf(motherboard, casePart), specs)
            else -> compatible("MOTHERBOARD_CASE_FORM_FACTOR", "${casePart.name} supports ${motherboard.name}'s ${motherboard.motherboardFormFactor} form factor.", listOf(motherboard, casePart), specs)
        }
    }

    /** Compares one selected GPU length with the case's maximum clearance. */
    private fun gpuClearanceCheck(gpu: CompatibilityPartSnapshot, casePart: CompatibilityPartSnapshot): CompatibilityCheck {
        val specs = listOfNotNull(gpu.gpuLengthMm?.let { gpu.spec("GPU length", "$it mm") }, casePart.caseMaxGpuLengthMm?.let { casePart.spec("Case maximum GPU length", "$it mm") })
        val missing = listOfNotNull(if (gpu.gpuLengthMm == null) gpu.missing("GPU length") else null, if (casePart.caseMaxGpuLengthMm == null) casePart.missing("Case maximum GPU length") else null)
        return when {
            missing.isNotEmpty() -> unknown("GPU_CLEARANCE", CompatibilityImpact.HARD_CONFLICT, "Cannot verify graphics-card clearance because ${missing.describe()} is missing from the catalog.", listOf(gpu, casePart), specs, missing)
            gpu.gpuLengthMm!! > casePart.caseMaxGpuLengthMm!! -> incompatible("GPU_CLEARANCE_EXCEEDED", CompatibilityImpact.HARD_CONFLICT, "${gpu.name} is ${gpu.gpuLengthMm}mm long, but ${casePart.name} allows up to ${casePart.caseMaxGpuLengthMm}mm.", listOf(gpu, casePart), specs)
            else -> compatible("GPU_CLEARANCE", "${gpu.name} fits within ${casePart.name}'s ${casePart.caseMaxGpuLengthMm}mm GPU clearance.", listOf(gpu, casePart), specs)
        }
    }

    /** Checks CPU-cooler socket support and applicable case clearances. */
    private fun cpuCoolerChecks(parts: List<CompatibilityPartSnapshot>): List<CompatibilityCheck> {
        val cooler = parts.singleSelected("cpu-cooler") ?: return emptyList()
        val checks = mutableListOf<CompatibilityCheck>()
        parts.singleSelected("cpu")?.let { checks += coolerSocketCheck(cooler, it) }
        parts.singleSelected("case")?.let { casePart ->
            if (cooler.cpuCoolerType.coolerKind() == CoolerKind.AIR) checks += coolerHeightCheck(cooler, casePart)
            if (cooler.cpuCoolerType.coolerKind() == CoolerKind.LIQUID) checks += radiatorCheck(cooler, casePart)
        }
        return checks
    }

    /** Compares the CPU socket with the cooler's declared supported socket list. */
    private fun coolerSocketCheck(cooler: CompatibilityPartSnapshot, cpu: CompatibilityPartSnapshot): CompatibilityCheck {
        val sockets = cooler.cpuCoolerSupportedSockets.tokenSet()
        val socket = cpu.cpuSocket.normalized()
        val specs = listOfNotNull(socket?.let { cpu.spec("CPU socket", cpu.cpuSocket!!) }, sockets?.let { cooler.spec("Cooler supported sockets", cooler.cpuCoolerSupportedSockets!!) })
        val missing = listOfNotNull(if (socket == null) cpu.missing("CPU socket") else null, if (sockets == null) cooler.missing("Cooler supported sockets") else null)
        return when {
            missing.isNotEmpty() -> unknown("CPU_COOLER_SOCKET", CompatibilityImpact.HARD_CONFLICT, "Cannot verify CPU-cooler socket support because ${missing.describe()} is missing from the catalog.", listOf(cpu, cooler), specs, missing)
            socket !in sockets!! -> incompatible("CPU_COOLER_SOCKET_MISMATCH", CompatibilityImpact.HARD_CONFLICT, "${cooler.name} does not list ${cpu.cpuSocket} as a supported socket for ${cpu.name}.", listOf(cpu, cooler), specs)
            else -> compatible("CPU_COOLER_SOCKET", "${cooler.name} supports ${cpu.cpuSocket}.", listOf(cpu, cooler), specs)
        }
    }

    /** Compares an air cooler's height with the selected case clearance. */
    private fun coolerHeightCheck(cooler: CompatibilityPartSnapshot, casePart: CompatibilityPartSnapshot): CompatibilityCheck {
        val specs = listOfNotNull(cooler.cpuCoolerHeightMm?.let { cooler.spec("CPU cooler height", "$it mm") }, casePart.caseMaxCpuCoolerHeightMm?.let { casePart.spec("Case maximum CPU-cooler height", "$it mm") })
        val missing = listOfNotNull(if (cooler.cpuCoolerHeightMm == null) cooler.missing("CPU cooler height") else null, if (casePart.caseMaxCpuCoolerHeightMm == null) casePart.missing("Case maximum CPU-cooler height") else null)
        return when {
            missing.isNotEmpty() -> unknown("CPU_COOLER_HEIGHT", CompatibilityImpact.HARD_CONFLICT, "Cannot verify CPU-cooler height because ${missing.describe()} is missing from the catalog.", listOf(cooler, casePart), specs, missing)
            cooler.cpuCoolerHeightMm!! > casePart.caseMaxCpuCoolerHeightMm!! -> incompatible("CPU_COOLER_HEIGHT_EXCEEDED", CompatibilityImpact.HARD_CONFLICT, "${cooler.name} is ${cooler.cpuCoolerHeightMm}mm tall, but ${casePart.name} allows up to ${casePart.caseMaxCpuCoolerHeightMm}mm.", listOf(cooler, casePart), specs)
            else -> compatible("CPU_COOLER_HEIGHT", "${cooler.name} fits within ${casePart.name}'s CPU-cooler height clearance.", listOf(cooler, casePart), specs)
        }
    }

    /** Compares a liquid cooler's radiator size with the case's supported radiator sizes. */
    private fun radiatorCheck(cooler: CompatibilityPartSnapshot, casePart: CompatibilityPartSnapshot): CompatibilityCheck {
        val supported = casePart.caseSupportedRadiatorSizesMm.intTokenSet()
        val specs = listOfNotNull(cooler.cpuCoolerRadiatorSizeMm?.let { cooler.spec("Radiator size", "$it mm") }, supported?.let { casePart.spec("Supported radiator sizes", casePart.caseSupportedRadiatorSizesMm!!) })
        val missing = listOfNotNull(if (cooler.cpuCoolerRadiatorSizeMm == null) cooler.missing("Radiator size") else null, if (supported == null) casePart.missing("Supported radiator sizes") else null)
        return when {
            missing.isNotEmpty() -> unknown("RADIATOR_SIZE", CompatibilityImpact.HARD_CONFLICT, "Cannot verify radiator fit because ${missing.describe()} is missing from the catalog.", listOf(cooler, casePart), specs, missing)
            cooler.cpuCoolerRadiatorSizeMm !in supported!! -> incompatible("RADIATOR_SIZE_MISMATCH", CompatibilityImpact.HARD_CONFLICT, "${casePart.name} does not list ${cooler.cpuCoolerRadiatorSizeMm}mm radiator support for ${cooler.name}.", listOf(cooler, casePart), specs)
            else -> compatible("RADIATOR_SIZE", "${casePart.name} supports ${cooler.name}'s ${cooler.cpuCoolerRadiatorSizeMm}mm radiator.", listOf(cooler, casePart), specs)
        }
    }

    /** Checks whether the selected case's front USB headers can be connected. */
    private fun frontIoChecks(parts: List<CompatibilityPartSnapshot>): List<CompatibilityCheck> {
        val casePart = parts.singleSelected("case") ?: return emptyList()
        val motherboard = parts.singleSelected("motherboard") ?: return emptyList()
        return listOf(
            frontIoCheck("USB 2", casePart.caseFrontUsb2Ports, motherboard.motherboardUsb2Headers, USB_2_PORTS_PER_HEADER, "USB2", casePart, motherboard),
            frontIoCheck("USB 3 Type-A", casePart.caseFrontUsb3TypeAPorts, motherboard.motherboardUsb3Headers, USB_3_PORTS_PER_HEADER, "USB3", casePart, motherboard),
            frontIoCheck("USB Type-C", casePart.caseFrontUsbTypeCPorts, motherboard.motherboardUsbCHeaders, USB_C_PORTS_PER_HEADER, "USB_C", casePart, motherboard),
        )
    }

    /** Infers front-port capacity from standard header capacities and compares it with the case. */
    private fun frontIoCheck(label: String, required: Int?, headers: Int?, portsPerHeader: Int, code: String, casePart: CompatibilityPartSnapshot, motherboard: CompatibilityPartSnapshot): CompatibilityCheck {
        val available = headers?.times(portsPerHeader)
        val specs = listOfNotNull(required?.let { casePart.spec("Front $label ports required", "$it × case quantity ${casePart.quantity} = ${it * casePart.quantity}") }, headers?.let { motherboard.spec("Motherboard $label headers", "$it × $portsPerHeader ports = ${it * portsPerHeader}") })
        val missing = listOfNotNull(if (required == null) casePart.missing("Front $label ports") else null, if (required != 0 && headers == null) motherboard.missing("Motherboard $label headers") else null)
        if (missing.isNotEmpty()) return unknown("${code}_HEADERS", CompatibilityImpact.RECOMMENDATION, "Cannot verify front $label ports because ${missing.describe()} is missing from the catalog.", listOf(casePart, motherboard), specs, missing, CompatibilityBasis.INFERRED)
        val totalRequired = required!! * casePart.quantity
        if (totalRequired == 0) return compatible("${code}_HEADERS", "${casePart.name} does not require front $label ports.", listOf(casePart, motherboard), specs, CompatibilityBasis.INFERRED, CompatibilityImpact.RECOMMENDATION)
        return if (totalRequired > available!!) incompatible("${code}_HEADERS_INSUFFICIENT", CompatibilityImpact.RECOMMENDATION, "${casePart.name} needs $totalRequired front $label port(s), but ${motherboard.name}'s headers provide an estimated $available. The PC can run, but some front I/O ports will be unavailable.", listOf(casePart, motherboard), specs, CompatibilityBasis.INFERRED)
        else compatible("${code}_HEADERS", "${motherboard.name}'s headers provide an estimated $available front $label ports for ${casePart.name}.", listOf(casePart, motherboard), specs, CompatibilityBasis.INFERRED, CompatibilityImpact.RECOMMENDATION)
    }

    /** Totals selected case-fan header requirements and compares them with motherboard headers. */
    private fun fanHeaderChecks(parts: List<CompatibilityPartSnapshot>): List<CompatibilityCheck> {
        val motherboard = parts.singleSelected("motherboard") ?: return emptyList()
        val fans = parts.inCategory("case-fan")
        if (fans.isEmpty()) return emptyList()
        val specs = fans.mapNotNull { it.fanHeaderRequirements?.let { count -> it.spec("Fan headers required", "$count per fan × quantity ${it.quantity} = ${count * it.quantity}") } } + listOfNotNull(motherboard.motherboardFanHeaders?.let { motherboard.spec("Motherboard case-fan headers", it.toString()) })
        val missing = fans.filter { it.fanHeaderRequirements == null }.map { it.missing("Fan headers required") } + listOfNotNull(if (motherboard.motherboardFanHeaders == null) motherboard.missing("Motherboard case-fan headers") else null)
        if (missing.isNotEmpty()) return listOf(unknown("FAN_HEADERS", CompatibilityImpact.RECOMMENDATION, "Cannot verify total case-fan header usage because ${missing.describe()} is missing from the catalog.", fans + motherboard, specs, missing))
        val required = fans.sumOf { it.fanHeaderRequirements!! * it.quantity }
        return listOf(if (required > motherboard.motherboardFanHeaders!!) incompatible("FAN_HEADERS_INSUFFICIENT", CompatibilityImpact.RECOMMENDATION, "Selected fans need $required motherboard headers, but ${motherboard.name} has ${motherboard.motherboardFanHeaders}. A hub or splitter may be needed.", fans + motherboard, specs)
        else compatible("FAN_HEADERS", "Selected fans use $required of ${motherboard.motherboardFanHeaders} motherboard fan headers.", fans + motherboard, specs, impact = CompatibilityImpact.RECOMMENDATION))
    }

    /** Compares PSU form factor with the selected case's supported PSU formats. */
    private fun psuFormFactorChecks(parts: List<CompatibilityPartSnapshot>): List<CompatibilityCheck> {
        val psu = parts.singleSelected("power-supply") ?: return emptyList()
        val casePart = parts.singleSelected("case") ?: return emptyList()
        val supported = casePart.caseSupportedPsuFormFactors.formFactors()
        val formFactor = psu.psuFormFactor.normalizedFormFactor()
        val specs = listOfNotNull(formFactor?.let { psu.spec("PSU form factor", psu.psuFormFactor!!) }, supported?.let { casePart.spec("Supported PSU form factors", casePart.caseSupportedPsuFormFactors!!) })
        val missing = listOfNotNull(if (formFactor == null) psu.missing("PSU form factor") else null, if (supported == null) casePart.missing("Supported PSU form factors") else null)
        return listOf(when {
            missing.isNotEmpty() -> unknown("PSU_CASE_FORM_FACTOR", CompatibilityImpact.HARD_CONFLICT, "Cannot verify PSU fit because ${missing.describe()} is missing from the catalog.", listOf(psu, casePart), specs, missing)
            formFactor !in supported!! -> incompatible("PSU_CASE_FORM_FACTOR_MISMATCH", CompatibilityImpact.HARD_CONFLICT, "${psu.name} is ${psu.psuFormFactor}, which ${casePart.name} does not support.", listOf(psu, casePart), specs)
            else -> compatible("PSU_CASE_FORM_FACTOR", "${casePart.name} supports ${psu.name}'s ${psu.psuFormFactor} form factor.", listOf(psu, casePart), specs)
        })
    }

    /** Totals GPU PCIe connector needs and compares them with confirmed PSU connectors. */
    private fun gpuPowerConnectorChecks(parts: List<CompatibilityPartSnapshot>): List<CompatibilityCheck> {
        val psu = parts.singleSelected("power-supply") ?: return emptyList()
        val gpus = parts.inCategory("video-card")
        if (gpus.isEmpty()) return emptyList()
        val requirements = gpus.associateWith { it.gpuPowerConnectors.connectorCounts() }
        val available = psu.pcieConnectorCounts()
        val specs = gpus.mapNotNull { requirements[it]?.let { values -> it.spec("GPU power connectors required", "${values.describeConnectorCounts()} × quantity ${it.quantity}") } } + available.mapNotNull { (type, count) -> count?.let { psu.spec("PSU $type connectors", it.toString()) } }
        val missing = gpus.filter { requirements[it] == null }.map { it.missing("GPU power connectors") } + ConnectorType.entries.filter { type -> requirements.values.filterNotNull().any { it[type].orZero() > 0 } && available[type] == null }.map { psu.missing("PSU $it connector count") }
        if (missing.isNotEmpty()) return listOf(unknown("GPU_POWER_CONNECTORS", CompatibilityImpact.HARD_CONFLICT, "Cannot verify GPU power connectors because ${missing.describe()} is missing from the catalog.", gpus + psu, specs, missing))
        val required = ConnectorType.entries.associateWith { type -> gpus.sumOf { requirements[it]!![type].orZero() * it.quantity } }
        val insufficient = required.filter { (type, count) -> count > available[type].orZero() }
        return listOf(if (insufficient.isNotEmpty()) incompatible("GPU_POWER_CONNECTORS_INSUFFICIENT", CompatibilityImpact.HARD_CONFLICT, "Selected GPUs require ${required.describeConnectorCounts()}, but ${psu.name} provides ${available.describeKnownConnectorCounts()}.", gpus + psu, specs)
        else compatible("GPU_POWER_CONNECTORS", "${psu.name} provides the required connector types and counts for the selected GPUs.", gpus + psu, specs))
    }

    /** Produces a clearly labeled CPU/GPU-only PSU headroom estimate. */
    private fun powerChecks(parts: List<CompatibilityPartSnapshot>): List<CompatibilityCheck> {
        val psu = parts.singleSelected("power-supply") ?: return emptyList()
        val consumers = listOfNotNull(parts.singleSelected("cpu")) + parts.inCategory("video-card")
        if (consumers.isEmpty()) return emptyList()
        val specs = consumers.mapNotNull { part -> part.powerDraw()?.let { draw -> part.spec("Estimated ${part.category} draw", "$draw W × quantity ${part.quantity} = ${draw * part.quantity} W") } } + listOfNotNull(psu.psuWattage?.let { psu.spec("PSU rated output", "$it W") })
        val missing = consumers.filter { it.powerDraw() == null }.map { it.missing("${it.category} power draw") } + listOfNotNull(if (psu.psuWattage == null) psu.missing("PSU rated output") else null)
        if (missing.isNotEmpty()) return listOf(unknown("PSU_HEADROOM_ESTIMATE", CompatibilityImpact.RECOMMENDATION, "Cannot estimate PSU headroom because ${missing.describe()} is missing from the catalog. This estimate excludes other components and is not a connector check.", consumers + psu, specs, missing, CompatibilityBasis.ESTIMATED))
        val draw = consumers.sumOf { it.powerDraw()!! * it.quantity }
        val recommended = ceil(draw * POWER_HEADROOM).toInt()
        val message = "Estimated CPU/GPU draw is ${draw}W; applying a 20% headroom multiplier recommends ${recommended}W. This is an estimate, not proof of connector compatibility."
        return listOf(if (psu.psuWattage!! < recommended) incompatible("PSU_HEADROOM_ESTIMATE", CompatibilityImpact.RECOMMENDATION, "${psu.name} provides ${psu.psuWattage}W. $message", consumers + psu, specs, CompatibilityBasis.ESTIMATED)
        else compatible("PSU_HEADROOM_ESTIMATE", "$message ${psu.name} is rated for ${psu.psuWattage}W.", consumers + psu, specs, CompatibilityBasis.ESTIMATED, CompatibilityImpact.RECOMMENDATION))
    }

    /** Creates a compatible check with its hard-conflict or recommendation classification. */
    private fun compatible(code: String, message: String, parts: List<CompatibilityPartSnapshot>, specs: List<CompatibilitySpecification>, basis: CompatibilityBasis = parts.catalogBasis(), impact: CompatibilityImpact = CompatibilityImpact.HARD_CONFLICT) = CompatibilityCheck(CompatibilityCheckOutcome.COMPATIBLE, impact, basis, code, message, parts.ids(), specs)
    /** Creates a confirmed incompatible check with its impact classification. */
    private fun incompatible(code: String, impact: CompatibilityImpact, message: String, parts: List<CompatibilityPartSnapshot>, specs: List<CompatibilitySpecification>, basis: CompatibilityBasis = parts.catalogBasis()) = CompatibilityCheck(CompatibilityCheckOutcome.INCOMPATIBLE, impact, basis, code, message, parts.ids(), specs)
    /** Creates an unknown check with the catalog specifications required to verify it. */
    private fun unknown(code: String, impact: CompatibilityImpact, message: String, parts: List<CompatibilityPartSnapshot>, specs: List<CompatibilitySpecification>, missing: List<MissingCompatibilitySpecification>, basis: CompatibilityBasis = CompatibilityBasis.INCOMPLETE_CATALOG) = CompatibilityCheck(CompatibilityCheckOutcome.UNKNOWN, impact, basis, code, message, parts.ids(), specs, missing)
    /** Formats one selected catalog value for API evidence. */
    private fun CompatibilityPartSnapshot.spec(specification: String, value: String) = CompatibilitySpecification(partId, specification, value)
    /** Identifies one absent catalog value that prevents verification. */
    private fun CompatibilityPartSnapshot.missing(specification: String) = MissingCompatibilitySpecification(partId, specification)
    /** Produces unique selected-part IDs for one check. */
    private fun List<CompatibilityPartSnapshot>.ids() = map { it.partId }.distinct()
    /** Marks a direct comparison unverified until every participating catalog row has source verification. */
    private fun List<CompatibilityPartSnapshot>.catalogBasis() = if (all { it.specificationVerified }) CompatibilityBasis.VERIFIED_CATALOG else CompatibilityBasis.UNVERIFIED_CATALOG
    /** Formats missing-field names for the user-facing explanation. */
    private fun List<MissingCompatibilitySpecification>.describe() = joinToString(", ") { it.specification }
    /** Filters selected snapshots by normalized catalog category. */
    private fun List<CompatibilityPartSnapshot>.inCategory(category: String) = filter { it.category.normalized() == category.normalized() }
    /** Returns exactly one selected singleton part, excluding invalid quantities. */
    private fun List<CompatibilityPartSnapshot>.singleSelected(category: String): CompatibilityPartSnapshot? = inCategory(category).singleOrNull()?.takeIf { it.quantity == 1 }
    /** Normalizes a catalog text value for case-insensitive comparison. */
    private fun String?.normalized() = this?.trim()?.takeIf { it.isNotEmpty() }?.uppercase()
    /** Normalizes form-factor labels that differ only by separators. */
    private fun String?.normalizedFormFactor() = normalized()?.replace(Regex("[ _-]"), "")
    /** Splits a comma-separated form-factor allowlist into normalized values. */
    private fun String?.formFactors(): Set<String>? = this?.split(',')?.mapNotNull { it.normalizedFormFactor() }?.toSet()?.takeIf { it.isNotEmpty() }
    /** Splits a comma-separated catalog list into normalized specification values. */
    private fun String?.tokenSet(): Set<String>? = this?.split(',')?.mapNotNull { it.normalized() }?.toSet()?.takeIf { it.isNotEmpty() }
    /** Splits a comma-separated catalog list into positive integer specifications. */
    private fun String?.intTokenSet(): Set<Int>? = this?.split(',')?.mapNotNull { it.trim().toIntOrNull() }?.toSet()?.takeIf { it.isNotEmpty() }
    /** Converts a category name into a stable uppercase check-code component. */
    private fun String.code() = replace('-', '_').uppercase()
    /** Returns the catalog power draw relevant to this CPU or graphics card. */
    private fun CompatibilityPartSnapshot.powerDraw() = when (category.normalized()) { "CPU" -> cpuTdpWatts; "VIDEO-CARD" -> gpuPowerDrawWatts; else -> null }
    /** Classifies a drive connection using direct interface data or an inferred M.2 form factor. */
    private fun CompatibilityPartSnapshot.storageConnection(): StorageClassification? {
        val interfaceValue = storageInterface.normalized()
        if (interfaceValue != null) when {
            "M.2" in interfaceValue || "NVME" in interfaceValue || "PCIE" in interfaceValue || "PCI-E" in interfaceValue -> return StorageClassification(StorageConnection.M2, CompatibilityBasis.VERIFIED_CATALOG)
            "SATA" in interfaceValue -> return StorageClassification(StorageConnection.SATA, CompatibilityBasis.VERIFIED_CATALOG)
        }
        val formFactor = storageFormFactor.normalized() ?: return null
        return if ("M.2" in formFactor) StorageClassification(StorageConnection.M2, CompatibilityBasis.INFERRED) else null
    }
    /** Extracts an M.2 size such as 2280 from the drive's catalog form-factor text. */
    private fun String?.m2Size(): String? = Regex("\\b\\d{4}\\b").find(this.orEmpty())?.value?.normalized()
    /** Normalizes a declared M.2 interface to a catalog-comparable token. */
    private fun String?.m2Interface(): String? = when (val value = normalized()) {
        null -> null
        "SATA", "M.2 SATA" -> "SATA"
        else -> if (Regex("^(?:M\\.2\\s+)?(?:NVME|PCI-?E)(?:\\s+\\d+(?:\\.\\d+)?)?(?:\\s+X\\d+)?$").matches(value)) "NVME" else value
    }
    /** Parses connector labels into their standardized GPU/PSU connector counts. */
    private fun String?.connectorCounts(): Map<ConnectorType, Int>? {
        if (this == null) return null
        val counts = ConnectorType.entries.associateWith { 0 }.toMutableMap()
        val tokens = split(',').mapNotNull { it.normalized() }
        if (tokens.any { ConnectorType.fromToken(it) == null }) return null
        tokens.forEach { token -> ConnectorType.fromToken(token)?.let { counts[it] = counts.getValue(it) + 1 } }
        return counts
    }
    /** Returns typed PSU PCIe connector counts, retaining null when a field is unknown. */
    private fun CompatibilityPartSnapshot.pcieConnectorCounts(): Map<ConnectorType, Int?> = mapOf(
        ConnectorType.PCIE_8_PIN to psuPcie8PinCount,
        ConnectorType.PCIE_12VHPWR to psuPcie12VhpwrCount,
        ConnectorType.PCIE_12V2X6 to psuPcie12V2x6Count,
    )
    /** Formats non-zero connector quantities for check evidence and explanations. */
    private fun Map<ConnectorType, Int>.describeConnectorCounts(): String = entries.filter { it.value > 0 }.joinToString(", ") { "${it.value} ${it.key}" }.ifBlank { "no external GPU power connectors" }
    /** Formats known PSU connector quantities for a check explanation. */
    private fun Map<ConnectorType, Int?>.describeKnownConnectorCounts(): String = entries.filter { it.value != null }.joinToString(", ") { "${it.value} ${it.key}" }.ifBlank { "no declared connector counts" }
    /** Treats a nullable count as zero only after a missing-data check has already run. */
    private fun Int?.orZero(): Int = this ?: 0
    /** Identifies the cooling construction used to select applicable physical-fit checks. */
    private fun String?.coolerKind(): CoolerKind = when {
        normalized()?.contains("LIQUID") == true || normalized()?.contains("AIO") == true || normalized()?.contains("WATER") == true -> CoolerKind.LIQUID
        normalized()?.contains("AIR") == true -> CoolerKind.AIR
        else -> CoolerKind.UNKNOWN
    }
    /** Sorts outcomes so conflicts and uncertainty appear before confirmed passes. */
    private fun CompatibilityCheckOutcome.rank() = when (this) { CompatibilityCheckOutcome.INCOMPATIBLE -> 0; CompatibilityCheckOutcome.UNKNOWN -> 1; CompatibilityCheckOutcome.COMPATIBLE -> 2 }
    /** Sorts hard conflicts before recommendations within the same outcome. */
    private fun CompatibilityImpact.rank() = if (this == CompatibilityImpact.HARD_CONFLICT) 0 else 1
    /** Formats distinct selected-part names for an explanatory message. */
    private fun partNames(parts: List<CompatibilityPartSnapshot>) = parts.map { it.name }.distinct().joinToString(", ")
    private data class StorageClassification(val connection: StorageConnection, val basis: CompatibilityBasis)
    private enum class StorageConnection { M2, SATA }
    /** Standardized external GPU power connector labels stored in catalog arrays. */
    private enum class ConnectorType {
        PCIE_8_PIN, PCIE_12VHPWR, PCIE_12V2X6;

        companion object {
            /** Maps accepted catalog aliases to one canonical connector type. */
            fun fromToken(token: String?): ConnectorType? = when (token?.replace(" ", "")?.replace("-", "")) {
                "8PIN", "PCIE8PIN", "PCIE8" -> PCIE_8_PIN
                "12VHPWR" -> PCIE_12VHPWR
                "12V2X6" -> PCIE_12V2X6
                else -> null
            }
        }
    }
    /** Identifies whether cooler dimensions should be checked as air or liquid cooling. */
    private enum class CoolerKind { AIR, LIQUID, UNKNOWN }
    private companion object {
        const val POWER_HEADROOM = 1.2
        const val USB_2_PORTS_PER_HEADER = 2
        const val USB_3_PORTS_PER_HEADER = 2
        const val USB_C_PORTS_PER_HEADER = 1
    }
}
