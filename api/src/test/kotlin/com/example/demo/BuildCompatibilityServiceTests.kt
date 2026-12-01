package com.example.demo

import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BuildCompatibilityServiceTests {
    private val evaluator = CompatibilityEvaluator()

    @Test
    fun `socket mismatch is a red error with compatible replacement suggestions`() {
        val cpu = part("cpu", "AMD CPU", cpuSocket = "AM5")
        val motherboard = part("motherboard", "Intel board", motherboardSocket = "LGA1700")
        val suggestedCpu = CompatiblePartSuggestion(UUID.randomUUID(), "cpu", "Alternative AMD CPU")
        val suggestedBoard = CompatiblePartSuggestion(UUID.randomUUID(), "motherboard", "Alternative AM5 board")
        val snapshots = mock(CompatibilitySnapshotRepository::class.java)
        val buildId = UUID.randomUUID()
        `when`(snapshots.findForBuild(buildId)).thenReturn(listOf(cpu, motherboard))
        `when`(snapshots.findCpuSuggestions("LGA1700")).thenReturn(listOf(suggestedCpu))
        `when`(snapshots.findMotherboardSuggestions("AM5")).thenReturn(listOf(suggestedBoard))

        val result = BuildCompatibilityService(snapshots, evaluator).evaluate(buildId)

        assertEquals(CompatibilityStatus.RED, result.status)
        assertEquals("Error", result.summary)
        assertFalse(result.compatible)
        assertEquals("CPU_SOCKET_MISMATCH", result.issues.single().code)
        assertEquals(setOf(suggestedCpu.partId, suggestedBoard.partId), result.issues.single().suggestedParts.map { it.partId }.toSet())
    }

    @Test
    fun `front io shortfall and unknown catalog values are yellow warnings`() {
        val motherboard = part(
            "motherboard",
            "Micro ATX board",
            motherboardSocket = "AM5",
            motherboardMemorySlots = 2,
            motherboardMaxMemoryGb = 64,
            memoryType = "DDR5",
            motherboardM2Slots = 1,
            motherboardSataPorts = 4,
            motherboardUsb3Headers = 0,
            motherboardUsbCHeaders = 1,
            motherboardFormFactor = "Micro ATX",
        )
        val casePart = part(
            "case",
            "Compact case",
            caseSupportedMotherboardFormFactors = "ATX, Micro ATX",
            caseMaxGpuLengthMm = 300,
            caseUsb3HeaderRequirements = 1,
            caseUsbCHeaderRequirements = 0,
        )
        val snapshots = mock(CompatibilitySnapshotRepository::class.java)
        val buildId = UUID.randomUUID()
        `when`(snapshots.findForBuild(buildId)).thenReturn(listOf(motherboard, casePart))

        val result = BuildCompatibilityService(snapshots, evaluator).evaluate(buildId)

        assertEquals(CompatibilityStatus.YELLOW, result.status)
        assertTrue(result.compatible)
        assertEquals("Warning", result.summary)
        assertTrue(result.issues.any { it.code == "USB3_HEADERS_INSUFFICIENT" })
        assertTrue(result.issues.none { it.severity == CompatibilitySeverity.ERROR })
    }

    @Test
    fun `slot and capacity limits plus insufficient power are red errors and PSU modularity is a fact`() {
        val cpu = part("cpu", "CPU", cpuSocket = "AM5", cpuTdpWatts = 120)
        val motherboard = part(
            "motherboard",
            "Board",
            motherboardSocket = "AM5",
            motherboardMemorySlots = 2,
            motherboardMaxMemoryGb = 32,
            memoryType = "DDR5",
            motherboardM2Slots = 1,
            motherboardSataPorts = 1,
        )
        val memory = part(
            "memory",
            "Four DIMM kit",
            memoryType = "DDR5",
            memoryModulesPerKit = 4,
            memoryCapacityGbPerKit = 64,
        )
        val drive = part("internal-hard-drive", "Second NVMe", quantity = 2, storageInterface = "NVMe")
        val gpu = part("video-card", "GPU", gpuPowerDrawWatts = 250)
        val psu = part("power-supply", "PSU", psuWattage = 400, psuModularity = "Semi-modular")
        val snapshots = mock(CompatibilitySnapshotRepository::class.java)
        val buildId = UUID.randomUUID()
        `when`(snapshots.findForBuild(buildId)).thenReturn(listOf(cpu, motherboard, memory, drive, gpu, psu))

        val result = BuildCompatibilityService(snapshots, evaluator).evaluate(buildId)

        assertEquals(CompatibilityStatus.RED, result.status)
        assertEquals(
            setOf("MEMORY_SLOTS_EXCEEDED", "MEMORY_CAPACITY_EXCEEDED", "M2_SLOTS_EXCEEDED", "PSU_WATTAGE_INSUFFICIENT"),
            result.issues.filter { it.severity == CompatibilitySeverity.ERROR }.map { it.code }.toSet(),
        )
        assertEquals("Partially modular", result.facts.single().value)
    }

    @Test
    fun `complete compatible selection is green with no issues`() {
        val cpu = part("cpu", "CPU", cpuSocket = "AM5", cpuTdpWatts = 100)
        val motherboard = part(
            "motherboard",
            "Board",
            motherboardSocket = "AM5",
            motherboardMemorySlots = 4,
            motherboardMaxMemoryGb = 128,
            memoryType = "DDR5",
            motherboardM2Slots = 2,
            motherboardSataPorts = 4,
            motherboardUsb3Headers = 1,
            motherboardUsbCHeaders = 1,
            motherboardFormFactor = "ATX",
        )
        val memory = part("memory", "RAM", memoryType = "DDR5", memoryModulesPerKit = 2, memoryCapacityGbPerKit = 32)
        val drive = part("internal-hard-drive", "NVMe", storageFormFactor = "M.2 2280")
        val gpu = part("video-card", "GPU", gpuLengthMm = 280, gpuPowerDrawWatts = 200)
        val psu = part("power-supply", "PSU", psuWattage = 500, psuModularity = "Full")
        val casePart = part(
            "case",
            "Case",
            caseMaxGpuLengthMm = 300,
            caseSupportedMotherboardFormFactors = "ATX,Micro ATX",
            caseUsb3HeaderRequirements = 1,
            caseUsbCHeaderRequirements = 1,
        )
        val snapshots = mock(CompatibilitySnapshotRepository::class.java)
        val buildId = UUID.randomUUID()
        `when`(snapshots.findForBuild(buildId)).thenReturn(listOf(cpu, motherboard, memory, drive, gpu, psu, casePart))

        val result = BuildCompatibilityService(snapshots, evaluator).evaluate(buildId)

        assertEquals(CompatibilityStatus.GREEN, result.status)
        assertEquals("No issues", result.summary)
        assertTrue(result.compatible)
        assertTrue(result.issues.isEmpty())
    }

    @Suppress("LongParameterList")
    private fun part(
        category: String,
        name: String,
        quantity: Int = 1,
        cpuSocket: String? = null,
        cpuTdpWatts: Int? = null,
        motherboardSocket: String? = null,
        motherboardFormFactor: String? = null,
        motherboardMemorySlots: Int? = null,
        motherboardMaxMemoryGb: Int? = null,
        memoryType: String? = null,
        memoryModulesPerKit: Int? = null,
        memoryCapacityGbPerKit: Int? = null,
        motherboardM2Slots: Int? = null,
        motherboardSataPorts: Int? = null,
        motherboardUsb3Headers: Int? = null,
        motherboardUsbCHeaders: Int? = null,
        storageInterface: String? = null,
        storageFormFactor: String? = null,
        psuWattage: Int? = null,
        psuModularity: String? = null,
        gpuLengthMm: Int? = null,
        gpuPowerDrawWatts: Int? = null,
        caseMaxGpuLengthMm: Int? = null,
        caseSupportedMotherboardFormFactors: String? = null,
        caseUsb3HeaderRequirements: Int? = null,
        caseUsbCHeaderRequirements: Int? = null,
    ): CompatibilityPartSnapshot =
        CompatibilityPartSnapshot(
            partId = UUID.randomUUID(),
            category = category,
            name = name,
            quantity = quantity,
            cpuSocket = cpuSocket,
            cpuTdpWatts = cpuTdpWatts,
            motherboardSocket = motherboardSocket,
            motherboardFormFactor = motherboardFormFactor,
            motherboardMemorySlots = motherboardMemorySlots,
            motherboardMaxMemoryGb = motherboardMaxMemoryGb,
            memoryType = memoryType,
            memoryModulesPerKit = memoryModulesPerKit,
            memoryCapacityGbPerKit = memoryCapacityGbPerKit,
            motherboardM2Slots = motherboardM2Slots,
            motherboardSataPorts = motherboardSataPorts,
            motherboardUsb3Headers = motherboardUsb3Headers,
            motherboardUsbCHeaders = motherboardUsbCHeaders,
            storageInterface = storageInterface,
            storageFormFactor = storageFormFactor,
            psuWattage = psuWattage,
            psuModularity = psuModularity,
            gpuLengthMm = gpuLengthMm,
            gpuPowerDrawWatts = gpuPowerDrawWatts,
            caseMaxGpuLengthMm = caseMaxGpuLengthMm,
            caseSupportedMotherboardFormFactors = caseSupportedMotherboardFormFactors,
            caseUsb3HeaderRequirements = caseUsb3HeaderRequirements,
            caseUsbCHeaderRequirements = caseUsbCHeaderRequirements,
        )
}
