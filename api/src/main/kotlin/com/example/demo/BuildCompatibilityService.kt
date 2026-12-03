package com.example.demo

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID
import org.springframework.http.HttpStatus
import org.springframework.web.server.ResponseStatusException

/** Owns database lookup, rule evaluation, and catalog suggestions for build compatibility. */
@Service
class BuildCompatibilityService(
    private val snapshots: CompatibilitySnapshotRepository,
    private val evaluator: CompatibilityEvaluator,
) {
    /** Evaluates one saved build without mutating the build or its selected catalog parts. */
    @Transactional(readOnly = true)
    /** Handles evaluate. */
    fun evaluate(buildId: UUID): BuildCompatibilityResponse {
        return evaluateParts(snapshots.findForBuild(buildId))
    }

    /** Evaluates catalog selections without creating or modifying a saved build. */
    @Transactional(readOnly = true)
    fun preview(parts: List<BuildPartWriteRequest>): BuildCompatibilityResponse {
        if (parts.map { it.partId }.distinct().size != parts.size || parts.any { it.quantity == null || it.quantity < 1 }) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Part IDs must be unique and quantities must be positive.")
        }
        val snapshots = snapshots.findForSelections(parts)
        if (snapshots.size != parts.size) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "One or more parts were not found.")
        }
        return evaluateParts(snapshots)
    }

    private fun evaluateParts(parts: List<CompatibilityPartSnapshot>): BuildCompatibilityResponse {
        val checks = evaluator.evaluate(parts).map { check -> check.copy(suggestedParts = suggestionsFor(check, parts)) }
        val status = when {
            checks.any { it.outcome == CompatibilityCheckOutcome.INCOMPATIBLE && it.impact == CompatibilityImpact.HARD_CONFLICT } -> CompatibilityStatus.RED
            checks.any { it.outcome != CompatibilityCheckOutcome.COMPATIBLE } -> CompatibilityStatus.YELLOW
            else -> CompatibilityStatus.GREEN
        }
        return BuildCompatibilityResponse(
            status = status,
            summary = when (status) {
                CompatibilityStatus.GREEN -> "No issues"
                CompatibilityStatus.YELLOW -> "Warning"
                CompatibilityStatus.RED -> "Error"
            },
            compatible = status != CompatibilityStatus.RED,
            checks = checks,
            facts = parts.mapNotNull { it.psuModularityFact() },
        )
    }

    /** Finds alternatives only when the problem has enough information for a reliable query. */
    private fun suggestionsFor(
        check: CompatibilityCheck,
        parts: List<CompatibilityPartSnapshot>,
    ): List<CompatiblePartSuggestion> {
        val cpu = parts.singleOrNull { it.category.equals("cpu", ignoreCase = true) }
        val motherboard = parts.singleOrNull { it.category.equals("motherboard", ignoreCase = true) }
        if (check.outcome != CompatibilityCheckOutcome.INCOMPATIBLE || check.impact != CompatibilityImpact.HARD_CONFLICT) return emptyList()
        return when (check.code) {
            "CPU_SOCKET_MISMATCH" -> listOfNotNull(
                motherboard?.motherboardSocket?.takeIf { it.isNotBlank() }?.let { snapshots.findCpuSuggestions(it) },
                cpu?.cpuSocket?.takeIf { it.isNotBlank() }?.let { snapshots.findMotherboardSuggestions(it) },
            ).flatten().distinctBy { it.partId }.take(MAX_SUGGESTIONS).map { suggestion ->
                suggestion.copy(satisfiesRequirement = "Matches the selected CPU/motherboard socket.")
            }
            "MEMORY_TYPE_MISMATCH" -> motherboard?.motherboardMemoryType?.takeIf { it.isNotBlank() }
                ?.let { snapshots.findMemorySuggestions(it, motherboard.motherboardMemorySlots) }
                ?.take(MAX_SUGGESTIONS)
                ?.map { suggestion -> suggestion.copy(satisfiesRequirement = "Uses the motherboard's supported ${motherboard.motherboardMemoryType} memory type.") }
                .orEmpty()
            else -> emptyList()
        }
    }

    /** The catalog stores PSU modularity as a property, not a compatibility problem. */
    private fun CompatibilityPartSnapshot.psuModularityFact(): CompatibilityFact? {
        if (!category.equals("power-supply", ignoreCase = true)) return null
        val value = psuModularity?.trim()?.takeIf { it.isNotEmpty() } ?: return CompatibilityFact(partId, "PSU modularity", "Unspecified")
        val normalized = value.lowercase()
        val display = when {
            "full" in normalized -> "Fully modular"
            "semi" in normalized || "partial" in normalized -> "Partially modular"
            "non" in normalized || "none" in normalized -> "Non-modular"
            else -> value
        }
        return CompatibilityFact(partId, "PSU modularity", display)
    }

    private companion object {
        const val MAX_SUGGESTIONS = 3
    }
}
