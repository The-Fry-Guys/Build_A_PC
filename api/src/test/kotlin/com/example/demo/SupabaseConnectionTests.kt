package com.example.demo

import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.data.domain.PageRequest
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.ConnectionCallback
import org.springframework.transaction.annotation.Transactional
import tools.jackson.databind.ObjectMapper
import java.net.URI
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Run explicitly with ./gradlew supabaseTest; uses credentials already supplied to Spring. */
@Tag("supabase")
@SpringBootTest(properties = [
    "spring.jpa.hibernate.ddl-auto=none",
    "spring.sql.init.mode=never",
    "spring.datasource.hikari.maximum-pool-size=1",
    "spring.datasource.hikari.minimum-idle=0",
    // Public test fixture; this read-only test does not issue application tokens.
    "app.jwt.secret-base64=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
])
@AutoConfigureMockMvc
@Transactional(readOnly = true)
class SupabaseConnectionTests @Autowired constructor(
    private val jdbcTemplate: JdbcTemplate,
    private val repository: CatalogPartRepository,
    private val compatibilitySnapshots: CompatibilitySnapshotRepository,
    private val mvc: MockMvc,
    private val objectMapper: ObjectMapper,
) {
    /** Verifies the Supabase host, PostgreSQL driver, connection validity, and a SQL query. */
    @Test
    /** Verifies datasource connects to Supabase Postgre SQL and executes a query. */
    fun `datasource connects to Supabase PostgreSQL and executes a query`() {
        // Reuse the transaction's connection instead of borrowing a second pool slot.
        jdbcTemplate.execute(ConnectionCallback { connection ->
            val metadata = connection.metaData
            assertEquals("PostgreSQL", metadata.databaseProductName)
            val host = URI(metadata.url.removePrefix("jdbc:")).host.orEmpty()
            assertTrue(host.endsWith(".supabase.com") || host.endsWith(".supabase.co"),
                "The integration test must connect to a Supabase host")
            assertTrue(connection.isValid(5), "Supabase connection should be valid")
        })
        assertEquals(1, jdbcTemplate.queryForObject("SELECT 1", Int::class.java))
    }

    /** Verifies that the remote catalog schema supports a bounded JPA query without writes. */
    @Test
    /** Verifies catalog schema supports the actual repository query. */
    fun `catalog schema supports the actual repository query`() {
        // Works with an empty catalog and checks mapped columns without changing remote data.
        val page = repository.findAll(PageRequest.of(0, 1))
        assertTrue(page.content.size <= 1)
        assertTrue(page.totalElements >= 0)
    }

    /** Verifies that the HTTP catalog route returns the same records queried from Supabase. */
    @Test
    /** Verifies parts endpoint returns the live Supabase page. */
    fun `parts endpoint returns the live Supabase page`() {
        val expected = repository.findMostUsed(PageRequest.of(0, 10))
        val response = mvc.get("/api/v1/parts?page=0&size=10")
            .andExpect {
                status { isOk() }
                content { contentTypeCompatibleWith("application/json") }
            }
            .andReturn()
        val actual = objectMapper.readTree(response.response.contentAsString)

        assertEquals(0, actual["page"].intValue())
        assertEquals(10, actual["size"].intValue())
        assertEquals(expected.totalElements, actual["totalElements"].longValue())
        assertEquals(expected.totalPages, actual["totalPages"].intValue())
        assertEquals(expected.content.size, actual["content"].size())
        expected.content.forEachIndexed { index, part ->
            val actualPart = actual["content"][index]
            assertEquals(part.id.toString(), actualPart["part_id"].stringValue())
            assertEquals(part.category, actualPart["category"].stringValue())
            assertEquals(part.name, actualPart["name"].stringValue())
            val expectedPrice = part.price
            if (expectedPrice == null) {
                assertTrue(actualPart["price"].isNull())
            } else {
                assertEquals(0, expectedPrice.compareTo(actualPart["price"].decimalValue()))
            }
        }
    }

    /** Verifies the compatibility import populated the expected fields in the demo catalog. */
    @Test
    fun `compatibility CSV field coverage matches the imported demo catalog`() {
        val coverage = jdbcTemplate.queryForList(
            """
                SELECT 'CPU' AS dataset, count(*) AS total,
                       count(*) FILTER (WHERE socket IS NOT NULL AND power_draw_w IS NOT NULL) AS populated
                FROM public.cpu_details
                UNION ALL
                SELECT 'Memory', count(*),
                       count(*) FILTER (WHERE memory_type IS NOT NULL AND rated_speed_mt_s IS NOT NULL
                                        AND module_count IS NOT NULL AND module_capacity_gb IS NOT NULL)
                FROM public.memory_details
                UNION ALL
                SELECT 'Motherboard memory/M.2 specs', count(*),
                       count(*) FILTER (WHERE memory_type IS NOT NULL AND min_memory_speed_mt_s IS NOT NULL
                                        AND max_memory_speed_mt_s IS NOT NULL AND m2_supported_sizes IS NOT NULL
                                        AND m2_supported_interfaces IS NOT NULL)
                FROM public.motherboard_details
                UNION ALL
                SELECT 'Case fan header counts', count(*),
                       count(*) FILTER (WHERE header_count IS NOT NULL)
                FROM public.case_fan_details
                UNION ALL
                SELECT 'Cooler type/socket data', count(*),
                       count(*) FILTER (WHERE cooler_type IS NOT NULL AND supported_sockets IS NOT NULL)
                FROM public.cpu_cooler_details
                UNION ALL
                SELECT 'Case motherboard form factors', count(*),
                       count(*) FILTER (WHERE supported_motherboard_form_factors IS NOT NULL)
                FROM public.case_details
                UNION ALL
                SELECT 'GPU connector data', count(*),
                       count(*) FILTER (WHERE power_connectors IS NOT NULL)
                FROM public.video_card_details
                UNION ALL
                SELECT 'Specification provenance', count(*),
                       count(*) FILTER (WHERE specification_source_url IS NOT NULL
                                        AND specification_verified_at IS NOT NULL)
                FROM public.catalog_parts
            """.trimIndent(),
        ).associate { row ->
            val dataset = row["dataset"] as String
            dataset to ((row["total"] as Number).toLong() to (row["populated"] as Number).toLong())
        }

        val expected = mapOf(
            "CPU" to (1_413L to 1_413L),
            "Memory" to (13_553L to 13_553L),
            "Motherboard memory/M.2 specs" to (4_973L to 1_985L),
            "Case fan header counts" to (2_744L to 2_100L),
            "Cooler type/socket data" to (2_851L to 2_851L),
            "Case motherboard form factors" to (6_626L to 5_863L),
            "GPU connector data" to (6_636L to 6_636L),
            "Specification provenance" to (66_778L to 25_937L),
        )
        assertEquals(expected, coverage)
    }

    /** Verifies the compatibility projection query is valid for the migrated Supabase schema. */
    @Test
    fun `compatibility snapshot query reads the migrated schema`() {
        // A nonexistent build keeps this probe read-only while PostgreSQL validates the full query.
        assertTrue(compatibilitySnapshots.findForBuild(java.util.UUID.randomUUID()).isEmpty())
    }
}
