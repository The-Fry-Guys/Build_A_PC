package com.example.demo
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.eq
import org.mockito.Mockito.`when`
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.context.annotation.Import
import org.springframework.data.domain.PageImpl
import org.springframework.data.domain.Pageable
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.oauth2.jwt.JwtDecoder
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID
import java.util.Optional

@WebMvcTest(CatalogPartController::class)
@Import(SecurityConfig::class)
class CatalogPartControllerTest @Autowired constructor(private val mvc: MockMvc) {
    @MockitoBean
    private lateinit var jdbcTemplate: JdbcTemplate

    @MockitoBean
    private lateinit var jwtDecoder: JwtDecoder

    @MockitoBean
    private lateinit var userRepository: UserRepository

    @MockitoBean
    private lateinit var repository: CatalogPartRepository

    @MockitoBean
    private lateinit var compatibilitySnapshots: CompatibilitySnapshotRepository

    /** Verifies the single-part response includes the rule inputs shown in the catalog dialog. */
    @Test
    fun `getPart returns compatibility specifications`() {
        val id = UUID.randomUUID()
        val part = CatalogPart(id, "cpu", "Test CPU", BigDecimal("199.99"), Instant.now())
        `when`(repository.findById(id)).thenReturn(Optional.of(part))
        `when`(compatibilitySnapshots.findForPart(id)).thenReturn(
            CompatibilityPartSnapshot(partId = id, category = "cpu", name = "Test CPU", quantity = 1, cpuSocket = "AM5", cpuTdpWatts = 105),
        )

        mvc.perform(get("/api/v1/parts/$id").accept(MediaType.APPLICATION_JSON))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.specification_verified").value(true))
            .andExpect(jsonPath("$.compatibility_specifications[0].label").value("CPU socket"))
            .andExpect(jsonPath("$.compatibility_specifications[0].value").value("AM5"))
            .andExpect(jsonPath("$.compatibility_specifications[1].value").value("105 W"))
    }

    /** Verifies that providing a category query parameter returns matching catalog parts. */
    @Test
    /** Verifies get Parts filters by category when category param is provided. */
    fun `getParts filters by category when category param is provided`() {
        val cpuPart = CatalogPart(
            id = UUID.randomUUID(),
            category = "CPU",
            name = "Test CPU",
            price = BigDecimal("199.99"),
            createdAt = Instant.now()
        )
        val page = PageImpl(listOf(cpuPart))

        `when`(repository.findByCategory(
            eq("CPU") ?: "CPU",
            any(Pageable::class.java) ?: Pageable.unpaged()
        )).thenReturn(page)

        mvc.perform(get("/api/v1/parts?category=CPU")
            .accept(MediaType.APPLICATION_JSON))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.content[0].category").value("CPU"))
            .andExpect(jsonPath("$.content[0].name").value("Test CPU"))
    }

    /** Verifies that querying a category with no matching parts returns 200 OK with an empty content list. */
    @Test
    /** Verifies get Parts returns empty list when category has no matches. */
    fun `getParts returns empty list when category has no matches`() {
        val emptyPage = PageImpl<CatalogPart>(emptyList())

        `when`(repository.findByCategory(
            eq("UNKNOWN") ?: "UNKNOWN",
            any(Pageable::class.java) ?: Pageable.unpaged()
        )).thenReturn(emptyPage)

        mvc.perform(get("/api/v1/parts?category=UNKNOWN")
            .accept(MediaType.APPLICATION_JSON))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.content.size()").value(0))
    }
}
