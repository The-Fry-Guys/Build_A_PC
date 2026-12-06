package com.example.demo

import io.restassured.RestAssured.given
import io.restassured.http.ContentType
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.ActiveProfiles
import tools.jackson.databind.ObjectMapper
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Real HTTP preview checks use the catalog and never persist the draft selections. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import(PostgresTestConfiguration::class)
class CompatibilityPreviewHttpTests {
    @LocalServerPort private var port = 0
    @Autowired private lateinit var users: UserRepository
    @Autowired private lateinit var catalog: CatalogPartRepository
    @Autowired private lateinit var tokens: AppTokenService
    @Autowired private lateinit var jdbc: JdbcTemplate
    @Autowired private lateinit var json: ObjectMapper
    private lateinit var account: User
    private val board = UUID.randomUUID()
    private val drive = UUID.randomUUID()
    private val endpoint = "/api/v1/builds/compatibility/preview"

    @BeforeEach
    fun seed() {
        account = users.saveAndFlush(User(email = "preview-${UUID.randomUUID()}@example.test"))
        catalog.saveAllAndFlush(listOf(
            CatalogPart(id = board, category = "motherboard", name = "Two slot board"),
            CatalogPart(id = drive, category = "internal-hard-drive", name = "M2 drive"),
        ))
        jdbc.update("INSERT INTO public.motherboard_details (part_id, m2_slot_count, m2_supported_sizes, m2_supported_interfaces) VALUES (?, 2, ARRAY['2280'], ARRAY['NVME'])", board)
        jdbc.update("INSERT INTO public.internal_hard_drive_details (part_id, form_factor, interface) VALUES (?, 'M.2 2280', 'NVMe')", drive)
    }

    @AfterEach
    fun cleanup() {
        jdbc.update("DELETE FROM public.users WHERE id = ?", account.id)
        catalog.deleteAllById(listOf(board, drive))
    }

    private fun request() = given().baseUri("http://127.0.0.1").port(port)
        .header("Authorization", "Bearer ${tokens.issueFor(account)}").contentType(ContentType.JSON)
    private fun selections(quantity: Int) = listOf(mapOf("partId" to board, "quantity" to 1), mapOf("partId" to drive, "quantity" to quantity))
    private fun payload(quantity: Int) = json.writeValueAsString(mapOf("parts" to selections(quantity)))
    private fun preview(quantity: Int) = json.readTree(request().body(payload(quantity)).post(endpoint).then().statusCode(200).extract().asString())
    private fun storedBuilds() = jdbc.queryForObject("SELECT count(*) FROM public.pc_builds WHERE user_id = ?", Long::class.java, account.id)

    @Test
    fun `preview requires authentication`() {
        given().baseUri("http://127.0.0.1").port(port).contentType(ContentType.JSON).body(payload(3))
            .post(endpoint).then().statusCode(401).contentType("application/problem+json")
    }

    @Test
    fun `third M2 drive conflicts and removal clears conflict without saving`() {
        val before = storedBuilds()
        assertTrue(preview(2).path("checks").none { it.path("code").stringValue() == "M2_SLOTS_EXCEEDED" })
        val conflict = preview(3)
        assertEquals("RED", conflict.path("status").stringValue())
        assertTrue(conflict.path("checks").any { it.path("code").stringValue() == "M2_SLOTS_EXCEEDED" })
        assertTrue(preview(2).path("checks").none { it.path("code").stringValue() == "M2_SLOTS_EXCEEDED" })
        assertEquals(before, storedBuilds())
    }

    @Test
    fun `preview matches saved evaluation and unsaved edits do not modify saved parts`() {
        val saved = json.readTree(request().body(json.writeValueAsString(mapOf("name" to "Draft", "parts" to selections(2))))
            .post("/api/v1/builds").then().statusCode(201).extract().asString())
        val id = saved.path("id").stringValue()
        val evaluated = json.readTree(request().get("/api/v1/builds/$id/compatibility").then().statusCode(200).extract().asString())
        assertEquals(evaluated, preview(2))
        preview(3)
        val detail = json.readTree(request().get("/api/v1/builds/$id").then().statusCode(200).extract().asString())
        assertEquals(2, detail.path("parts").first { it.path("part_id").stringValue() == drive.toString() }.path("quantity").intValue())
    }

    @Test
    fun `a draft with confirmed conflicts can still be saved`() {
        val saved = json.readTree(request().body(json.writeValueAsString(mapOf("name" to "Unfinished draft", "parts" to selections(3))))
            .post("/api/v1/builds").then().statusCode(201).extract().asString())
        val id = saved.path("id").stringValue()
        val evaluated = json.readTree(request().get("/api/v1/builds/$id/compatibility").then().statusCode(200).extract().asString())
        assertEquals("RED", evaluated.path("status").stringValue())
    }

    @Test
    fun `missing slot data is unknown rather than a confirmed pass`() {
        jdbc.update("UPDATE public.motherboard_details SET m2_slot_count = NULL WHERE part_id = ?", board)
        val result = preview(3)
        assertEquals("YELLOW", result.path("status").stringValue())
        assertTrue(result.path("checks").any { it.path("code").stringValue() == "M2_SLOTS" && it.path("outcome").stringValue() == "UNKNOWN" })
    }

    @Test
    fun `invalid and unknown selections are rejected without creating builds`() {
        val before = storedBuilds()
        val invalid = listOf(
            "{}", "{", payload(0), payload(-1),
            json.writeValueAsString(mapOf("parts" to listOf(mapOf("partId" to drive, "quantity" to 1), mapOf("partId" to drive, "quantity" to 2)))),
            json.writeValueAsString(mapOf("parts" to listOf(mapOf("partId" to UUID.randomUUID(), "quantity" to 1)))),
            json.writeValueAsString(mapOf("parts" to listOf(mapOf("partId" to drive)))),
        )
        invalid.forEach { request().body(it).post(endpoint).then().statusCode(400).contentType("application/problem+json") }
        request().body("{\"parts\":[]}").post(endpoint).then().statusCode(200)
        assertEquals(before, storedBuilds())
    }
}
