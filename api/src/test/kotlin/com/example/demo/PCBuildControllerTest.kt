package com.example.demo
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt
import org.springframework.security.oauth2.jwt.JwtDecoder
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import tools.jackson.databind.ObjectMapper
import java.util.Optional
import java.util.UUID

@MockitoBean(types = [UserRepository::class, JwtDecoder::class])
@WebMvcTest(PCBuildController::class)
@Import(SecurityConfig::class)
class PCBuildControllerTest @Autowired constructor(
    private val mvc: MockMvc,
    private val objectMapper: ObjectMapper
) {
    private val userId = UUID.fromString("11111111-1111-1111-1111-111111111111")
    private val otherUserId = UUID.fromString("22222222-2222-2222-2222-222222222222")

    @MockitoBean
    private lateinit var buildRepository: PCBuildRepository

    @MockitoBean
    private lateinit var partRepository: CatalogPartRepository

    /** Verifies that creating a build with any nonexistent catalog part ID fails with 400 Bad Request. */
    @MockitoBean
    private lateinit var compatibilityService: BuildCompatibilityService

    @Test
    /** Verifies create Build returns 400 Bad Request when one or more part IDs do not exist in catalog. */
    fun `createBuild returns 400 Bad Request when one or more part IDs do not exist in catalog`() {
        val foundPart = CatalogPart(category = "CPU", name = "Test CPU")
        val validPartId = foundPart.id
        val invalidPartId = UUID.randomUUID()

        val request = CreateBuildRequest("My Build", listOf(validPartId, invalidPartId))

        `when`(partRepository.findAllById(listOf(validPartId, invalidPartId))).thenReturn(listOf(foundPart))

        mvc.perform(
            post("/api/v1/builds")
                .with(jwt().jwt { it.subject(userId.toString()) })
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request))
        ).andExpect(status().isBadRequest)
    }

    /** Verifies that a valid build request persists the build and returns 201 Created with its parts. */
    @Test
    /** Verifies create Build successfully saves and returns 201 Created. */
    fun `createBuild successfully saves and returns 201 Created`() {
        val foundPart = CatalogPart(category = "GPU", name = "Test GPU")
        val request = CreateBuildRequest("Dream PC", listOf(foundPart.id))

        `when`(partRepository.findAllById(listOf(foundPart.id))).thenReturn(listOf(foundPart))
        `when`(buildRepository.save(any(PCBuild::class.java))).thenAnswer { invocation ->
            invocation.arguments[0] as PCBuild
        }

        mvc.perform(
            post("/api/v1/builds")
                .with(jwt().jwt { it.subject(userId.toString()) })
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request))
        )
            .andExpect(status().isCreated)
            .andExpect(jsonPath("$.name").value("Dream PC"))
            .andExpect(jsonPath("$.parts[0].name").value("Test GPU"))

        verify(buildRepository).save(any(PCBuild::class.java))
    }

    /** Verifies that deleting a nonexistent build returns 404 Not Found. */
    @Test
    /** Verifies delete Build returns 404 Not Found when build does not exist. */
    fun `deleteBuild returns 404 Not Found when build does not exist`() {
        val buildId = UUID.randomUUID()
        `when`(buildRepository.findById(buildId)).thenReturn(Optional.empty())

        mvc.perform(
            delete("/api/v1/builds/$buildId")
                .with(jwt().jwt { it.subject(userId.toString()) })
        ).andExpect(status().isNotFound)
    }

    /** Verifies that attempting to delete another user's build returns 403 Forbidden without deleting it. */
    @Test
    /** Verifies delete Build returns 403 Forbidden when user attempts to delete a build they do not own. */
    fun `deleteBuild returns 403 Forbidden when user attempts to delete a build they do not own`() {
        val buildId = UUID.randomUUID()
        val existingBuild = PCBuild(id = buildId, userId = otherUserId, name = "Target's Build")

        `when`(buildRepository.findById(buildId)).thenReturn(Optional.of(existingBuild))

        mvc.perform(
            delete("/api/v1/builds/$buildId")
                .with(jwt().jwt { it.subject(userId.toString()) })
        ).andExpect(status().isForbidden)

        verify(buildRepository, never()).delete(any(PCBuild::class.java))
    }

    /** Verifies that the build owner can delete their build and receive 204 No Content. */
    @Test
    /** Verifies delete Build returns 204 No Content when user owns the build. */
    fun `deleteBuild returns 204 No Content when user owns the build`() {
        val buildId = UUID.randomUUID()
        val existingBuild = PCBuild(id = buildId, userId = userId, name = "My Build")

        `when`(buildRepository.findById(buildId)).thenReturn(Optional.of(existingBuild))

        mvc.perform(
            delete("/api/v1/builds/$buildId")
                .with(jwt().jwt { it.subject(userId.toString()) })
        ).andExpect(status().isNoContent)

        verify(buildRepository).delete(existingBuild)
    }

    @Test
    /** Verifies compatibility route returns the API tier and actionable issue. */
    fun `compatibility route returns the API tier and actionable issue`() {
        val buildId = UUID.randomUUID()
        val build = PCBuild(id = buildId, userId = userId, name = "Socket mismatch")
        val cpuId = UUID.randomUUID()
        val motherboardId = UUID.randomUUID()
        `when`(buildRepository.findById(buildId)).thenReturn(Optional.of(build))
        `when`(compatibilityService.evaluate(buildId)).thenReturn(
            BuildCompatibilityResponse(
                status = CompatibilityStatus.RED,
                summary = "Error",
                compatible = false,
                checks = listOf(
                    CompatibilityCheck(
                        CompatibilityCheckOutcome.INCOMPATIBLE,
                        CompatibilityImpact.HARD_CONFLICT,
                        CompatibilityBasis.VERIFIED_CATALOG,
                        "CPU_SOCKET_MISMATCH",
                        "CPU socket mismatch.",
                        listOf(cpuId, motherboardId),
                    ),
                ),
                facts = emptyList(),
            ),
        )

        mvc.perform(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/builds/$buildId/compatibility")
                .with(jwt().jwt { it.subject(userId.toString()) }),
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.status").value("RED"))
            .andExpect(jsonPath("$.summary").value("Error"))
            .andExpect(jsonPath("$.compatible").value(false))
            .andExpect(jsonPath("$.checks[0].outcome").value("INCOMPATIBLE"))
            .andExpect(jsonPath("$.checks[0].impact").value("HARD_CONFLICT"))
            .andExpect(jsonPath("$.checks[0].part_ids[0]").value(cpuId.toString()))
    }
}
