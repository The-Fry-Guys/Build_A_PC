package com.example.demo

import com.fasterxml.jackson.annotation.JsonProperty
import org.springframework.stereotype.Component
import java.util.UUID
import kotlin.math.ceil

/** Overall compatibility state. A warning does not prevent a computer from starting. */
enum class CompatibilityStatus {
    GREEN,
    YELLOW,
    RED,
}

/** The severity of one compatibility finding. */
enum class CompatibilitySeverity {
    WARNING,
    ERROR,
}

/** JSON returned to a build owner after evaluating the selected catalog parts. */
data class BuildCompatibilityResponse(
    val status: CompatibilityStatus,
    val summary: String,
    val compatible: Boolean,
    val issues: List<CompatibilityIssue>,
    val facts: List<CompatibilityFact>,
)

/** A human-actionable compatibility result and any catalog replacements the API found. */
data class CompatibilityIssue(
    val severity: CompatibilitySeverity,
    val code: String,
    val message: String,
    @get:JsonProperty("part_ids") val partIds: List<UUID>,
    @get:JsonProperty("suggested_parts") val suggestedParts: List<CompatiblePartSuggestion> = emptyList(),
)

/** A compatible catalog alternative for a specific problem. */
data class CompatiblePartSuggestion(
    @get:JsonProperty("part_id") val partId: UUID,
    val category: String,
    val name: String,
)

/** A non-problem compatibility fact that the client can display alongside the result. */
data class CompatibilityFact(
    @get:JsonProperty("part_id") val partId: UUID,
    val label: String,
    val value: String,
)

/**
 * Compatibility data assembled from a selected catalog part and its category/detail rows.
 * Null means that the catalog has not supplied a value, never that a value is zero.
 */
data class CompatibilityPartSnapshot(
    val partId: UUID,
    val category: String,
    val name: String,
    val quantity: Int,
    val cpuSocket: String? = null,
    val cpuTdpWatts: Int? = null,
    val motherboardSocket: String? = null,
    val motherboardFormFactor: String? = null,
    val motherboardMemorySlots: Int? = null,
    val motherboardMaxMemoryGb: Int? = null,
    val memoryType: String? = null,
    val memoryModulesPerKit: Int? = null,
    val memoryCapacityGbPerKit: Int? = null,
    val motherboardM2Slots: Int? = null,
    val motherboardSataPorts: Int? = null,
    val motherboardUsb3Headers: Int? = null,
    val motherboardUsbCHeaders: Int? = null,
    val storageInterface: String? = null,
    val storageFormFactor: String? = null,
    val psuWattage: Int? = null,
    val psuModularity: String? = null,
    val gpuLengthMm: Int? = null,
    val gpuPowerDrawWatts: Int? = null,
    val caseMaxGpuLengthMm: Int? = null,
    val caseSupportedMotherboardFormFactors: String? = null,
    val caseUsb3HeaderRequirements: Int? = null,
    val caseUsbCHeaderRequirements: Int? = null,
)

/** Pure rule evaluator. Data lookup and compatible-part suggestions stay outside this class. */
@Component
class CompatibilityEvaluator {
    /** Evaluates every rule whose selected components make it applicable. */
    fun evaluate(parts: List<CompatibilityPartSnapshot>): List<CompatibilityIssue> {
        val issues = mutableListOf<CompatibilityIssue>()
        issues += singletonComponentIssues(parts)
        issues += cpuMotherboardIssues(parts)
        issues += memoryIssues(parts)
        issues += storageIssues(parts)
        issues += caseIssues(parts)
        issues += frontIoIssues(parts)
        issues += powerIssues(parts)
        return issues.sortedWith(
            compareBy<CompatibilityIssue>({ if (it.severity == CompatibilitySeverity.ERROR) 0 else 1 }, { it.code }, { it.message }),
        )
    }

    /** A conventional desktop build cannot use more than one of these core components. */
    private fun singletonComponentIssues(parts: List<CompatibilityPartSnapshot>): List<CompatibilityIssue> =
        listOf("cpu" to "CPU", "motherboard" to "motherboard", "power-supply" to "power supply", "case" to "case")
            .mapNotNull { (category, label) ->
                val selected = parts.inCategory(category)
                val quantity = selected.sumOf { it.quantity }
                if (quantity <= 1) null else error(
                    "TOO_MANY_${category.replace('-', '_').uppercase()}",
                    "This build selects $quantity $label components. A standard desktop build supports one $label.",
                    selected,
                )
            }

    /** CPU socket mismatch prevents the CPU from being installed in the selected motherboard. */
    private fun cpuMotherboardIssues(parts: List<CompatibilityPartSnapshot>): List<CompatibilityIssue> {
        val cpu = parts.inCategory("cpu").singleOrNull() ?: return emptyList()
        val motherboard = parts.inCategory("motherboard").singleOrNull() ?: return emptyList()
        val cpuSocket = cpu.cpuSocket.normalized()
        val motherboardSocket = motherboard.motherboardSocket.normalized()
        return when {
            cpuSocket == null -> listOf(warning(
                "CPU_SOCKET_UNKNOWN",
                "Cannot verify CPU socket compatibility because ${cpu.name} has no socket specification.",
                listOf(cpu),
            ))
            motherboardSocket == null -> listOf(warning(
                "MOTHERBOARD_SOCKET_UNKNOWN",
                "Cannot verify CPU socket compatibility because ${motherboard.name} has no socket specification.",
                listOf(motherboard),
            ))
            cpuSocket != motherboardSocket -> listOf(error(
                "CPU_SOCKET_MISMATCH",
                "${cpu.name} requires socket ${cpu.cpuSocket}, but ${motherboard.name} uses socket ${motherboard.motherboardSocket}.",
                listOf(cpu, motherboard),
            ))
            else -> emptyList()
        }
    }

    /** Memory needs a supported generation, enough physical slots, and enough addressable capacity. */
    private fun memoryIssues(parts: List<CompatibilityPartSnapshot>): List<CompatibilityIssue> {
        val motherboard = parts.inCategory("motherboard").singleOrNull() ?: return emptyList()
        val memory = parts.inCategory("memory")
        if (memory.isEmpty()) return emptyList()
        val issues = mutableListOf<CompatibilityIssue>()
        val motherboardMemoryType = motherboard.memoryType.normalized()
        val unknownMemoryType = memory.filter { it.memoryType.normalized() == null }
        if (motherboardMemoryType == null) {
            issues += warning(
                "MOTHERBOARD_MEMORY_TYPE_UNKNOWN",
                "Cannot verify RAM generation because ${motherboard.name} has no supported memory type.",
                listOf(motherboard),
            )
        }
        unknownMemoryType.forEach { part ->
            issues += warning(
                "MEMORY_TYPE_UNKNOWN",
                "Cannot verify RAM generation because ${part.name} has no memory type.",
                listOf(part),
            )
        }
        if (motherboardMemoryType != null) {
            memory.filter { it.memoryType.normalized() != null && it.memoryType.normalized() != motherboardMemoryType }
                .forEach { part ->
                    issues += error(
                        "MEMORY_TYPE_MISMATCH",
                        "${part.name} is ${part.memoryType}, but ${motherboard.name} supports ${motherboard.memoryType} memory.",
                        listOf(part, motherboard),
                    )
                }
        }

        val modulesUnknown = memory.filter { it.memoryModulesPerKit == null }
        if (modulesUnknown.isNotEmpty()) {
            issues += warning(
                "MEMORY_MODULE_COUNT_UNKNOWN",
                "Cannot verify RAM slot usage because ${partNames(modulesUnknown)} has no module-count specification.",
                modulesUnknown,
            )
        } else if (motherboard.motherboardMemorySlots == null) {
            issues += warning(
                "MOTHERBOARD_MEMORY_SLOTS_UNKNOWN",
                "Cannot verify RAM slot usage because ${motherboard.name} has no memory-slot count.",
                listOf(motherboard),
            )
        } else {
            val requiredSlots = memory.sumOf { it.memoryModulesPerKit!! * it.quantity }
            if (requiredSlots > motherboard.motherboardMemorySlots) {
                issues += error(
                    "MEMORY_SLOTS_EXCEEDED",
                    "The selected RAM needs $requiredSlots memory slots, but ${motherboard.name} has ${motherboard.motherboardMemorySlots}.",
                    memory + motherboard,
                )
            }
        }

        val capacityUnknown = memory.filter { it.memoryCapacityGbPerKit == null }
        if (capacityUnknown.isNotEmpty()) {
            issues += warning(
                "MEMORY_CAPACITY_UNKNOWN",
                "Cannot verify total RAM capacity because ${partNames(capacityUnknown)} has no capacity specification.",
                capacityUnknown,
            )
        } else if (motherboard.motherboardMaxMemoryGb == null) {
            issues += warning(
                "MOTHERBOARD_MEMORY_LIMIT_UNKNOWN",
                "Cannot verify total RAM capacity because ${motherboard.name} has no maximum-memory specification.",
                listOf(motherboard),
            )
        } else {
            val totalCapacity = memory.sumOf { it.memoryCapacityGbPerKit!! * it.quantity }
            if (totalCapacity > motherboard.motherboardMaxMemoryGb) {
                issues += error(
                    "MEMORY_CAPACITY_EXCEEDED",
                    "The selected RAM totals ${totalCapacity}GB, but ${motherboard.name} supports up to ${motherboard.motherboardMaxMemoryGb}GB.",
                    memory + motherboard,
                )
            }
        }
        return issues
    }

    /** Counts M.2 and SATA internal drives against independently reported motherboard ports. */
    private fun storageIssues(parts: List<CompatibilityPartSnapshot>): List<CompatibilityIssue> {
        val motherboard = parts.inCategory("motherboard").singleOrNull() ?: return emptyList()
        val drives = parts.inCategory("internal-hard-drive")
        if (drives.isEmpty()) return emptyList()
        val issues = mutableListOf<CompatibilityIssue>()
        val grouped = drives.groupBy { it.storageConnection() }
        val unknown = grouped[null].orEmpty()
        if (unknown.isNotEmpty()) {
            issues += warning(
                "STORAGE_INTERFACE_UNKNOWN",
                "Cannot verify storage slots because ${partNames(unknown)} has no recognizable M.2 or SATA interface.",
                unknown,
            )
        }
        issues += storageSlotIssue(
            drives = grouped[StorageConnection.M2].orEmpty(),
            available = motherboard.motherboardM2Slots,
            label = "M.2",
            codePrefix = "M2",
            motherboard = motherboard,
        )
        issues += storageSlotIssue(
            drives = grouped[StorageConnection.SATA].orEmpty(),
            available = motherboard.motherboardSataPorts,
            label = "SATA",
            codePrefix = "SATA",
            motherboard = motherboard,
        )
        return issues
    }

    private fun storageSlotIssue(
        drives: List<CompatibilityPartSnapshot>,
        available: Int?,
        label: String,
        codePrefix: String,
        motherboard: CompatibilityPartSnapshot,
    ): List<CompatibilityIssue> {
        if (drives.isEmpty()) return emptyList()
        if (available == null) return listOf(warning(
            "${codePrefix}_SLOT_COUNT_UNKNOWN",
            "Cannot verify $label storage capacity because ${motherboard.name} has no $label slot or port count.",
            listOf(motherboard),
        ))
        val required = drives.sumOf { it.quantity }
        return if (required > available) listOf(error(
            "${codePrefix}_SLOTS_EXCEEDED",
            "The selected drives need $required $label slot${if (required == 1) "" else "s"}, but ${motherboard.name} has $available.",
            drives + motherboard,
        )) else emptyList()
    }

    /** Checks physical motherboard and graphics-card fit within a selected case. */
    private fun caseIssues(parts: List<CompatibilityPartSnapshot>): List<CompatibilityIssue> {
        val casePart = parts.inCategory("case").singleOrNull() ?: return emptyList()
        val issues = mutableListOf<CompatibilityIssue>()
        val motherboard = parts.inCategory("motherboard").singleOrNull()
        if (motherboard != null) {
            val supported = casePart.caseSupportedMotherboardFormFactors.formFactors()
            val motherboardFormFactor = motherboard.motherboardFormFactor.normalizedFormFactor()
            when {
                supported == null -> issues += warning(
                    "CASE_MOTHERBOARD_FORM_FACTORS_UNKNOWN",
                    "Cannot verify motherboard fit because ${casePart.name} has no supported form-factor list.",
                    listOf(casePart),
                )
                motherboardFormFactor == null -> issues += warning(
                    "MOTHERBOARD_FORM_FACTOR_UNKNOWN",
                    "Cannot verify motherboard fit because ${motherboard.name} has no form factor.",
                    listOf(motherboard),
                )
                motherboardFormFactor !in supported -> issues += error(
                    "MOTHERBOARD_FORM_FACTOR_MISMATCH",
                    "${motherboard.name} is ${motherboard.motherboardFormFactor}, which ${casePart.name} does not support.",
                    listOf(motherboard, casePart),
                )
            }
        }
        parts.inCategory("video-card").forEach { gpu ->
            when {
                gpu.gpuLengthMm == null -> issues += warning(
                    "GPU_LENGTH_UNKNOWN",
                    "Cannot verify graphics-card clearance because ${gpu.name} has no length specification.",
                    listOf(gpu),
                )
                casePart.caseMaxGpuLengthMm == null -> issues += warning(
                    "CASE_GPU_CLEARANCE_UNKNOWN",
                    "Cannot verify graphics-card clearance because ${casePart.name} has no maximum GPU length.",
                    listOf(casePart),
                )
                gpu.gpuLengthMm > casePart.caseMaxGpuLengthMm -> issues += error(
                    "GPU_CLEARANCE_EXCEEDED",
                    "${gpu.name} is ${gpu.gpuLengthMm}mm long, but ${casePart.name} allows up to ${casePart.caseMaxGpuLengthMm}mm.",
                    listOf(gpu, casePart),
                )
            }
        }
        return issues
    }

    /** Missing front-panel USB remains usable, but the affected front ports will not work. */
    private fun frontIoIssues(parts: List<CompatibilityPartSnapshot>): List<CompatibilityIssue> {
        val casePart = parts.inCategory("case").singleOrNull() ?: return emptyList()
        val motherboard = parts.inCategory("motherboard").singleOrNull() ?: return emptyList()
        return listOfNotNull(
            frontIoIssue(
                "USB 3", casePart.caseUsb3HeaderRequirements, motherboard.motherboardUsb3Headers,
                "USB3", casePart, motherboard,
            ),
            frontIoIssue(
                "USB-C", casePart.caseUsbCHeaderRequirements, motherboard.motherboardUsbCHeaders,
                "USB_C", casePart, motherboard,
            ),
        )
    }

    private fun frontIoIssue(
        label: String,
        required: Int?,
        available: Int?,
        codePrefix: String,
        casePart: CompatibilityPartSnapshot,
        motherboard: CompatibilityPartSnapshot,
    ): CompatibilityIssue? = when {
        required == null -> warning(
            "${codePrefix}_HEADER_REQUIREMENT_UNKNOWN",
            "Cannot verify front $label ports because ${casePart.name} has no front-header requirement.",
            listOf(casePart),
        )
        required == 0 -> null
        available == null -> warning(
            "${codePrefix}_HEADER_COUNT_UNKNOWN",
            "Cannot verify front $label ports because ${motherboard.name} has no compatible-header count.",
            listOf(motherboard),
        )
        available < required -> warning(
            "${codePrefix}_HEADERS_INSUFFICIENT",
            "${casePart.name} needs $required front $label header${if (required == 1) "" else "s"}, but ${motherboard.name} has $available. The PC can run, but some front I/O ports will be unavailable.",
            listOf(casePart, motherboard),
        )
        else -> null
    }

    /** A PSU below the CPU/GPU draw plus a 20% headroom margin can prevent reliable operation. */
    private fun powerIssues(parts: List<CompatibilityPartSnapshot>): List<CompatibilityIssue> {
        val psu = parts.inCategory("power-supply").singleOrNull() ?: return emptyList()
        val cpu = parts.inCategory("cpu").singleOrNull()
        val gpus = parts.inCategory("video-card")
        if (cpu == null && gpus.isEmpty()) return emptyList()
        val consumers = listOfNotNull(cpu) + gpus
        val unknown = consumers.filter {
            if (it.category.normalized() == "CPU") it.cpuTdpWatts == null else it.gpuPowerDrawWatts == null
        }
        if (unknown.isNotEmpty()) return listOf(warning(
            "POWER_DRAW_UNKNOWN",
            "Cannot verify PSU capacity because ${partNames(unknown)} has no power-draw specification.",
            unknown,
        ))
        if (psu.psuWattage == null) return listOf(warning(
            "PSU_WATTAGE_UNKNOWN",
            "Cannot verify PSU capacity because ${psu.name} has no wattage specification.",
            listOf(psu),
        ))
        val estimatedDraw = consumers.sumOf {
            (if (it.category.normalized() == "CPU") it.cpuTdpWatts!! else it.gpuPowerDrawWatts!!) * it.quantity
        }
        val recommended = ceil(estimatedDraw * POWER_HEADROOM).toInt()
        return if (psu.psuWattage < recommended) listOf(error(
            "PSU_WATTAGE_INSUFFICIENT",
            "${psu.name} provides ${psu.psuWattage}W, but the selected CPU/GPU need about ${recommended}W with 20% headroom.",
            consumers + psu,
        )) else emptyList()
    }

    private fun warning(code: String, message: String, parts: List<CompatibilityPartSnapshot>) =
        CompatibilityIssue(CompatibilitySeverity.WARNING, code, message, parts.map { it.partId }.distinct())

    private fun error(code: String, message: String, parts: List<CompatibilityPartSnapshot>) =
        CompatibilityIssue(CompatibilitySeverity.ERROR, code, message, parts.map { it.partId }.distinct())

    private fun List<CompatibilityPartSnapshot>.inCategory(category: String) = filter { it.category.normalized() == category.normalized() }

    private fun String?.normalized() = this?.trim()?.takeIf { it.isNotEmpty() }?.uppercase()

    private fun String?.normalizedFormFactor() = normalized()?.replace(Regex("[ _-]"), "")

    private fun String?.formFactors(): Set<String>? = this?.split(',')
        ?.mapNotNull { it.normalizedFormFactor() }
        ?.toSet()
        ?.takeIf { it.isNotEmpty() }

    private fun CompatibilityPartSnapshot.storageConnection(): StorageConnection? {
        val details = listOfNotNull(storageInterface, storageFormFactor).joinToString(" ").normalized() ?: return null
        return when {
            "M.2" in details || "NVME" in details || "PCIE" in details || "PCI-E" in details -> StorageConnection.M2
            "SATA" in details -> StorageConnection.SATA
            else -> null
        }
    }

    private fun partNames(parts: List<CompatibilityPartSnapshot>) = parts.map { it.name }.distinct().joinToString(", ")

    private enum class StorageConnection { M2, SATA }

    private companion object {
        const val POWER_HEADROOM = 1.2
    }
}
