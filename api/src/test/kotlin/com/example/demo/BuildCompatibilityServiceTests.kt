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

    /** Confirms a socket conflict is hard, red, evidenced, and eligible for explained suggestions. */
    @Test
    /** Verifies socket mismatch is a red hard conflict with explained replacement suggestions. */
    fun `socket mismatch is a red hard conflict with explained replacement suggestions`() {
        val cpu = part("cpu", "AMD CPU", cpuSocket = "AM5")
        val motherboard = part("motherboard", "Intel board", motherboardSocket = "LGA1700")
        val suggestedCpu = CompatiblePartSuggestion(UUID.randomUUID(), "cpu", "Alternative CPU")
        val snapshots = mock(CompatibilitySnapshotRepository::class.java)
        val buildId = UUID.randomUUID()
        `when`(snapshots.findForBuild(buildId)).thenReturn(listOf(cpu, motherboard))
        `when`(snapshots.findCpuSuggestions("LGA1700")).thenReturn(listOf(suggestedCpu))

        val result = BuildCompatibilityService(snapshots, evaluator).evaluate(buildId)
        val check = result.checks.single { it.code == "CPU_SOCKET_MISMATCH" }

        assertEquals(CompatibilityStatus.RED, result.status)
        assertFalse(result.compatible)
        assertEquals(CompatibilityCheckOutcome.INCOMPATIBLE, check.outcome)
        assertEquals(CompatibilityImpact.HARD_CONFLICT, check.impact)
        assertEquals(CompatibilityBasis.VERIFIED_CATALOG, check.basis)
        assertEquals(2, check.comparedSpecifications.size)
        assertTrue(check.suggestedParts.single().satisfiesRequirement.contains("socket"))
    }

    /** Confirms missing catalog values produce unknown checks and a yellow, non-passing result. */
    @Test
    /** Verifies missing RAM specifications are unknown rather than compatible or incompatible. */
    fun `missing RAM specifications are unknown rather than compatible or incompatible`() {
        val motherboard = part("motherboard", "Board", motherboardMemorySlots = 4, motherboardMaxMemoryGb = 64)
        val memory = part("memory", "Unspecified RAM", memoryModulesPerKit = 2, memoryCapacityGbPerKit = 16)
        val result = evaluate(listOf(motherboard, memory))
        val check = result.checks.single { it.code == "MEMORY_TYPE" }

        assertEquals(CompatibilityStatus.YELLOW, result.status)
        assertTrue(result.compatible)
        assertEquals(CompatibilityCheckOutcome.UNKNOWN, check.outcome)
        assertEquals(CompatibilityImpact.HARD_CONFLICT, check.impact)
        assertEquals(CompatibilityBasis.INCOMPLETE_CATALOG, check.basis)
        assertEquals(2, check.missingSpecifications.size)
        assertTrue(check.comparedSpecifications.isEmpty())
    }

    /** Confirms RAM, drive, and fan totals honor selected quantities rather than part-row counts. */
    @Test
    /** Verifies quantity aware checks total RAM drives and fans across the build. */
    fun `quantity-aware checks total RAM drives and fans across the build`() {
        val motherboard = part(
            "motherboard", "Board", motherboardMemorySlots = 2, motherboardMaxMemoryGb = 64,
            motherboardMemoryType = "DDR5", motherboardM2Slots = 1, motherboardFanHeaders = 2,
        )
        val memory = part("memory", "Two-DIMM kit", quantity = 2, memoryType = "DDR5", memoryModulesPerKit = 2, memoryCapacityGbPerKit = 16)
        val drive = part("internal-hard-drive", "NVMe", quantity = 2, storageInterface = "NVMe")
        val fan = part("case-fan", "Fan", quantity = 3, fanHeaderRequirements = 1)
        val result = evaluate(listOf(motherboard, memory, drive, fan))

        assertEquals(CompatibilityStatus.RED, result.status)
        assertEquals(CompatibilityCheckOutcome.INCOMPATIBLE, result.checks.single { it.code == "MEMORY_SLOTS_EXCEEDED" }.outcome)
        assertEquals(CompatibilityCheckOutcome.INCOMPATIBLE, result.checks.single { it.code == "M2_SLOTS_EXCEEDED" }.outcome)
        val fans = result.checks.single { it.code == "FAN_HEADERS_INSUFFICIENT" }
        assertEquals(CompatibilityImpact.RECOMMENDATION, fans.impact)
        assertTrue(fans.comparedSpecifications.any { it.value.contains("quantity 3 = 3") })
    }

    /** Confirms PSU headroom is a yellow estimate while connectors remain a separate verified check. */
    @Test
    /** Verifies PSU headroom is an estimated recommendation separate from connector compatibility. */
    fun `PSU headroom is an estimated recommendation separate from connector compatibility`() {
        val cpu = part("cpu", "CPU", cpuTdpWatts = 100)
        val gpu = part("video-card", "GPU", gpuPowerDrawWatts = 300, gpuPowerConnectors = "8-pin")
        val psu = part("power-supply", "400W PSU", psuWattage = 400, psuPcie8PinCount = 2)
        val result = evaluate(listOf(cpu, gpu, psu))
        val estimate = result.checks.single { it.code == "PSU_HEADROOM_ESTIMATE" }
        val connectors = result.checks.single { it.code == "GPU_POWER_CONNECTORS" }

        assertEquals(CompatibilityStatus.YELLOW, result.status)
        assertEquals(CompatibilityCheckOutcome.INCOMPATIBLE, estimate.outcome)
        assertEquals(CompatibilityImpact.RECOMMENDATION, estimate.impact)
        assertEquals(CompatibilityBasis.ESTIMATED, estimate.basis)
        assertEquals(CompatibilityCheckOutcome.COMPATIBLE, connectors.outcome)
        assertEquals(CompatibilityImpact.HARD_CONFLICT, connectors.impact)
    }

    /** Confirms an insufficient PCIe connector count is a verified red hard conflict, not a wattage estimate. */
    @Test
    /** Verifies insufficient GPU PCIe connectors are a confirmed hard conflict. */
    fun `insufficient GPU PCIe connectors are a confirmed hard conflict`() {
        val gpu = part("video-card", "GPU", quantity = 2, gpuPowerConnectors = "8-pin")
        val psu = part("power-supply", "PSU", psuPcie8PinCount = 1)
        val result = evaluate(listOf(gpu, psu))
        val connectors = result.checks.single { it.code == "GPU_POWER_CONNECTORS_INSUFFICIENT" }

        assertEquals(CompatibilityStatus.RED, result.status)
        assertEquals(CompatibilityCheckOutcome.INCOMPATIBLE, connectors.outcome)
        assertEquals(CompatibilityImpact.HARD_CONFLICT, connectors.impact)
        assertEquals(CompatibilityBasis.VERIFIED_CATALOG, connectors.basis)
        assertTrue(connectors.comparedSpecifications.any { it.value.contains("quantity 2") })
    }

    /** Confirms a fully specified compatible build is green and keeps modularity as a descriptive fact. */
    @Test
    /** Verifies fully specified compatible selection is green and PSU modularity remains a fact. */
    fun `fully specified compatible selection is green and PSU modularity remains a fact`() {
        val cpu = part("cpu", "CPU", cpuSocket = "AM5", cpuTdpWatts = 100)
        val motherboard = part("motherboard", "Board", motherboardSocket = "AM5", motherboardMemorySlots = 4, motherboardMaxMemoryGb = 128, motherboardMemoryType = "DDR5", motherboardMinMemorySpeedMtS = 4800, motherboardMaxMemorySpeedMtS = 6400, motherboardM2Slots = 2, motherboardM2SupportedSizes = "2280", motherboardM2SupportedInterfaces = "NVMe", motherboardUsb3Headers = 1, motherboardUsbCHeaders = 1, motherboardFormFactor = "ATX")
        val memory = part("memory", "RAM", memoryType = "DDR5", memoryRatedSpeedMtS = 6000, memoryModulesPerKit = 2, memoryCapacityGbPerKit = 32)
        val drive = part("internal-hard-drive", "NVMe", storageInterface = "NVMe", storageFormFactor = "M.2 2280")
        val gpu = part("video-card", "GPU", gpuLengthMm = 280, gpuPowerDrawWatts = 200, gpuPowerConnectors = "8-pin")
        val psu = part("power-supply", "PSU", psuWattage = 500, psuModularity = "Full", psuFormFactor = "ATX", psuPcie8PinCount = 2)
        val casePart = part("case", "Case", caseMaxGpuLengthMm = 300, caseSupportedMotherboardFormFactors = "ATX,Micro ATX", caseSupportedPsuFormFactors = "ATX", caseFrontUsb2Ports = 0, caseFrontUsb3TypeAPorts = 2, caseFrontUsbTypeCPorts = 1)
        val result = evaluate(listOf(cpu, motherboard, memory, drive, gpu, psu, casePart))

        assertEquals(CompatibilityStatus.GREEN, result.status)
        assertTrue(result.compatible)
        assertTrue(result.checks.all { it.outcome == CompatibilityCheckOutcome.COMPATIBLE })
        assertEquals("Fully modular", result.facts.single().value)
    }

    /** Uses the full interface labels present in catalog exports rather than synthetic NVMe-only labels. */
    @Test
    fun `catalog PCIe generation and lane labels match NVMe motherboard support`() {
        val motherboard = part("motherboard", "Board", motherboardM2Slots = 2, motherboardM2SupportedSizes = "2280", motherboardM2SupportedInterfaces = "NVMe,SATA")
        for (label in listOf("M.2 PCIe 3.0 X4", "M.2 PCIe 4.0 X4", "M.2 PCIe 5.0 X4", "PCI-E 3.0 X2", "M.2 NVMe", "NVMe")) {
            val drive = part("internal-hard-drive", "SSD", quantity = 2, storageInterface = label, storageFormFactor = "M.2-2280")
            val result = evaluate(listOf(motherboard, drive))
            assertEquals(CompatibilityStatus.GREEN, result.status, label)
            assertEquals(CompatibilityCheckOutcome.COMPATIBLE, result.checks.single { it.code == "M2_INTERFACE" }.outcome, label)
            val overCapacity = evaluate(listOf(motherboard, drive.copy(quantity = 3)))
            assertEquals(CompatibilityStatus.RED, overCapacity.status, label)
            assertTrue(overCapacity.checks.any { it.code == "M2_SLOTS_EXCEEDED" }, label)
        }
        val unsupported = part("internal-hard-drive", "Unknown SSD", storageInterface = "M.2 proprietary", storageFormFactor = "M.2-2280")
        assertTrue(evaluate(listOf(motherboard, unsupported)).checks.any { it.code == "M2_INTERFACE_MISMATCH" })
    }

    /** Verifies M.2 physical/interface conflicts and cooler clearance are confirmed hard failures. */
    @Test
    fun `M2 and CPU cooler conflicts are hard compatibility failures`() {
        val motherboard = part("motherboard", "Board", motherboardM2Slots = 2, motherboardM2SupportedSizes = "2280", motherboardM2SupportedInterfaces = "NVMe")
        val drive = part("internal-hard-drive", "SATA M.2", storageInterface = "M.2 SATA", storageFormFactor = "M.2 2230")
        val cpu = part("cpu", "CPU", cpuSocket = "AM5")
        val cooler = part("cpu-cooler", "Tall air cooler", cpuCoolerSupportedSockets = "AM5", cpuCoolerType = "air", cpuCoolerHeightMm = 170)
        val casePart = part("case", "Case", caseMaxCpuCoolerHeightMm = 160)
        val result = evaluate(listOf(motherboard, drive, cpu, cooler, casePart))

        assertEquals(CompatibilityStatus.RED, result.status)
        assertEquals(CompatibilityCheckOutcome.INCOMPATIBLE, result.checks.single { it.code == "M2_SIZE_MISMATCH" }.outcome)
        assertEquals(CompatibilityCheckOutcome.INCOMPATIBLE, result.checks.single { it.code == "M2_INTERFACE_MISMATCH" }.outcome)
        assertEquals(CompatibilityCheckOutcome.INCOMPATIBLE, result.checks.single { it.code == "CPU_COOLER_HEIGHT_EXCEEDED" }.outcome)
    }

    /** Verifies front USB capacity uses an explicitly labeled inferred header-to-port conversion. */
    @Test
    fun `front USB port shortage is an inferred recommendation`() {
        val motherboard = part("motherboard", "Board", motherboardUsb3Headers = 1)
        val casePart = part("case", "Case", caseFrontUsb2Ports = 0, caseFrontUsb3TypeAPorts = 4, caseFrontUsbTypeCPorts = 0)
        val result = evaluate(listOf(motherboard, casePart))
        val check = result.checks.single { it.code == "USB3_HEADERS_INSUFFICIENT" }

        assertEquals(CompatibilityStatus.YELLOW, result.status)
        assertEquals(CompatibilityImpact.RECOMMENDATION, check.impact)
        assertEquals(CompatibilityBasis.INFERRED, check.basis)
        assertTrue(check.message.contains("some front I/O ports will be unavailable"))
    }

    /** Verifies present but unverified catalog data is not reported as verified catalog evidence. */
    @Test
    fun `unverified catalog specifications are labeled separately`() {
        val cpu = part("cpu", "CPU", cpuSocket = "AM5", specificationVerified = false)
        val motherboard = part("motherboard", "Board", motherboardSocket = "AM5")
        val result = evaluate(listOf(cpu, motherboard))

        assertEquals(CompatibilityBasis.UNVERIFIED_CATALOG, result.checks.single { it.code == "CPU_SOCKET" }.basis)
    }

    /** Evaluates snapshots through the same service path used by the controller. */
    private fun evaluate(parts: List<CompatibilityPartSnapshot>): BuildCompatibilityResponse {
        val snapshots = mock(CompatibilitySnapshotRepository::class.java)
        val buildId = UUID.randomUUID()
        `when`(snapshots.findForBuild(buildId)).thenReturn(parts)
        return BuildCompatibilityService(snapshots, evaluator).evaluate(buildId)
    }

    /** Creates a catalog snapshot with only the specifications needed by one test. */
    @Suppress("LongParameterList")
    private fun part(
        category: String, name: String, quantity: Int = 1, specificationVerified: Boolean = true, cpuSocket: String? = null, cpuTdpWatts: Int? = null,
        motherboardSocket: String? = null, motherboardFormFactor: String? = null, motherboardMemorySlots: Int? = null,
        motherboardMaxMemoryGb: Int? = null, motherboardMemoryType: String? = null, motherboardMinMemorySpeedMtS: Int? = null,
        motherboardMaxMemorySpeedMtS: Int? = null, motherboardFanHeaders: Int? = null, memoryType: String? = null,
        memoryModulesPerKit: Int? = null, memoryCapacityGbPerKit: Int? = null, motherboardM2Slots: Int? = null,
        motherboardM2SupportedSizes: String? = null, motherboardM2SupportedInterfaces: String? = null, motherboardUsb2Headers: Int? = null,
        motherboardUsb3Headers: Int? = null, motherboardUsbCHeaders: Int? = null, memoryRatedSpeedMtS: Int? = null, storageInterface: String? = null,
        storageFormFactor: String? = null,
        fanHeaderRequirements: Int? = null, psuWattage: Int? = null, psuModularity: String? = null,
        psuFormFactor: String? = null, psuPcie8PinCount: Int? = null, psuPcie12VhpwrCount: Int? = null, psuPcie12V2x6Count: Int? = null,
        gpuLengthMm: Int? = null, gpuPowerDrawWatts: Int? = null, gpuPowerConnectors: String? = null, caseMaxGpuLengthMm: Int? = null,
        caseSupportedMotherboardFormFactors: String? = null, caseSupportedPsuFormFactors: String? = null,
        caseFrontUsb2Ports: Int? = null, caseFrontUsb3TypeAPorts: Int? = null, caseFrontUsbTypeCPorts: Int? = null,
        cpuCoolerSupportedSockets: String? = null, cpuCoolerType: String? = null, cpuCoolerHeightMm: Int? = null,
        cpuCoolerRadiatorSizeMm: Int? = null, caseMaxCpuCoolerHeightMm: Int? = null, caseSupportedRadiatorSizesMm: String? = null,
    ) = CompatibilityPartSnapshot(
        partId = UUID.randomUUID(), category = category, name = name, quantity = quantity, specificationVerified = specificationVerified,
        cpuSocket = cpuSocket, cpuTdpWatts = cpuTdpWatts, motherboardSocket = motherboardSocket,
        motherboardFormFactor = motherboardFormFactor, motherboardMemorySlots = motherboardMemorySlots,
        motherboardMaxMemoryGb = motherboardMaxMemoryGb, motherboardMemoryType = motherboardMemoryType,
        motherboardMinMemorySpeedMtS = motherboardMinMemorySpeedMtS, motherboardMaxMemorySpeedMtS = motherboardMaxMemorySpeedMtS,
        motherboardFanHeaders = motherboardFanHeaders, memoryType = memoryType, memoryModulesPerKit = memoryModulesPerKit,
        memoryCapacityGbPerKit = memoryCapacityGbPerKit, motherboardM2Slots = motherboardM2Slots,
        motherboardM2SupportedSizes = motherboardM2SupportedSizes, motherboardM2SupportedInterfaces = motherboardM2SupportedInterfaces,
        motherboardUsb2Headers = motherboardUsb2Headers, motherboardUsb3Headers = motherboardUsb3Headers,
        motherboardUsbCHeaders = motherboardUsbCHeaders, memoryRatedSpeedMtS = memoryRatedSpeedMtS,
        storageInterface = storageInterface, storageFormFactor = storageFormFactor, fanHeaderRequirements = fanHeaderRequirements,
        psuWattage = psuWattage, psuModularity = psuModularity, psuFormFactor = psuFormFactor,
        psuPcie8PinCount = psuPcie8PinCount, psuPcie12VhpwrCount = psuPcie12VhpwrCount,
        psuPcie12V2x6Count = psuPcie12V2x6Count, gpuLengthMm = gpuLengthMm,
        gpuPowerDrawWatts = gpuPowerDrawWatts, gpuPowerConnectors = gpuPowerConnectors,
        caseMaxGpuLengthMm = caseMaxGpuLengthMm, caseSupportedMotherboardFormFactors = caseSupportedMotherboardFormFactors,
        caseSupportedPsuFormFactors = caseSupportedPsuFormFactors, caseFrontUsb2Ports = caseFrontUsb2Ports,
        caseFrontUsb3TypeAPorts = caseFrontUsb3TypeAPorts, caseFrontUsbTypeCPorts = caseFrontUsbTypeCPorts,
        cpuCoolerSupportedSockets = cpuCoolerSupportedSockets, cpuCoolerType = cpuCoolerType,
        cpuCoolerHeightMm = cpuCoolerHeightMm, cpuCoolerRadiatorSizeMm = cpuCoolerRadiatorSizeMm,
        caseMaxCpuCoolerHeightMm = caseMaxCpuCoolerHeightMm, caseSupportedRadiatorSizesMm = caseSupportedRadiatorSizesMm,
    )
}
