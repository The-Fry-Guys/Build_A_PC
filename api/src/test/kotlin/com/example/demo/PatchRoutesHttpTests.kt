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
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import java.util.UUID
import kotlin.test.assertEquals

/** Real HTTP PATCH checks exercise JWT authorization, transactions, and PostgreSQL persistence. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import(PostgresTestConfiguration::class)
class PatchRoutesHttpTests {
    @LocalServerPort private var port = 0
    @Autowired private lateinit var users: UserRepository
    @Autowired private lateinit var catalog: CatalogPartRepository
    @Autowired private lateinit var tokens: AppTokenService
    @Autowired private lateinit var jdbc: JdbcTemplate
    @Autowired private lateinit var json: ObjectMapper
    private lateinit var owner: User
    private lateinit var other: User
    private val buildId = UUID.randomUUID()
    private val partId = UUID.randomUUID()
    private val buildPath get() = "/api/v1/builds/$buildId"

    @BeforeEach
    fun seed() {
        owner = users.saveAndFlush(User(email = "patch-${UUID.randomUUID()}@example.test", displayName = "Original owner"))
        other = users.saveAndFlush(User(email = "patch-${UUID.randomUUID()}@example.test", displayName = "Other user"))
        catalog.saveAndFlush(CatalogPart(id = partId, category = "memory", name = "Patch test RAM"))
        jdbc.update("INSERT INTO public.pc_builds(id,user_id,name,budget) VALUES (?,?,'Original build',100)", buildId, owner.id)
        jdbc.update("INSERT INTO public.build_parts(build_id,catalog_part_id,quantity) VALUES (?,?,2)", buildId, partId)
    }

    @AfterEach
    fun cleanup() {
        jdbc.update("DELETE FROM public.users WHERE id IN (?,?)", owner.id, other.id)
        catalog.deleteById(partId)
    }

    private fun request(user: User = owner) = given().baseUri("http://127.0.0.1").port(port)
        .contentType(ContentType.JSON).header("Authorization", "Bearer ${tokens.issueFor(user)}")
    private fun detail(): JsonNode = json.readTree(request().get(buildPath).then().statusCode(200).extract().asString())
    private fun budget() = detail().path("budget").decimalValue()

    @Test
    fun `profile PATCH changes only the signed-in display name and PUT remains supported`() {
        val body = """{"displayName":"New name","email":"do-not-change@example.test","role":"ADMIN","id":"${other.id}"}"""
        val response = json.readTree(request().body(body).patch("/api/v1/me").then().statusCode(200).extract().asString())
        assertEquals("New name", response.path("display_name").stringValue())
        assertEquals(owner.email, response.path("email").stringValue())
        assertEquals("USER", response.path("role").stringValue())
        assertEquals("Other user", users.findById(other.id!!).orElseThrow().displayName)
        assertEquals("New name", users.findById(owner.id!!).orElseThrow().displayName)
        request().body("""{"displayName":"Legacy PUT"}""").put("/api/v1/me").then().statusCode(200)
        assertEquals("Legacy PUT", users.findById(owner.id!!).orElseThrow().displayName)
    }

    @Test
    fun `invalid profile payloads return 400 without changing the account`() {
        for (body in listOf("{}", "{", "null", "[]", """{"displayName":null}""")) {
            request().body(body).patch("/api/v1/me").then().statusCode(400).contentType("application/problem+json")
        }
        assertEquals("Original owner", users.findById(owner.id!!).orElseThrow().displayName)
    }

    @Test
    fun `budget PATCH persists without replacing name parts quantities or creation time`() {
        val before = detail()
        request().body("""{"budget":500,"name":"Do not replace","parts":[]}""").patch(buildPath)
            .then().statusCode(200)
        val after = detail()
        for (field in listOf("id", "name", "parts", "createdAt")) assertEquals(before.path(field), after.path(field), field)
        assertEquals(0, 500.toBigDecimal().compareTo(budget()))
    }

    @Test
    fun `budget PATCH supports zero upper precision boundary and explicit null to clear`() {
        for (value in listOf("0", "99999999.99", "null")) {
            request().body("""{"budget":$value}""").patch(buildPath).then().statusCode(200)
            if (value == "null") assertEquals(true, detail().path("budget").isNull)
            else assertEquals(0, value.toBigDecimal().compareTo(budget()))
        }
    }

    @Test
    fun `invalid budget payloads return 400 without mutating the build`() {
        val before = detail()
        for (body in listOf("{}", "{", "null", "[]", """{"budget":"not money"}""",
            """{"budget":-1}""", """{"budget":1.001}""", """{"budget":100000000}""", """{"budget":1e9}""")) {
            request().body(body).patch(buildPath).then().statusCode(400).contentType("application/problem+json")
            assertEquals(before, detail(), body)
        }
    }

    @Test
    fun `both PATCH routes reject missing and malformed tokens and unsupported content types`() {
        for ((path, body) in listOf("/api/v1/me" to """{"displayName":"New"}""", buildPath to """{"budget":500}""")) {
            given().baseUri("http://127.0.0.1").port(port).contentType(ContentType.JSON).body(body)
                .patch(path).then().statusCode(401).contentType("application/problem+json")
            given().baseUri("http://127.0.0.1").port(port).contentType(ContentType.JSON)
                .header("Authorization", "Bearer invalid").body(body).patch(path).then().statusCode(401)
            request().contentType(ContentType.TEXT).body(body).patch(path).then().statusCode(415)
        }
        assertEquals(0, 100.toBigDecimal().compareTo(budget()))
    }

    @Test
    fun `budget PATCH enforces ownership and reports missing and malformed build IDs`() {
        request(other).body("""{"budget":500}""").patch(buildPath).then().statusCode(403).contentType("application/problem+json")
        request().body("""{"budget":500}""").patch("/api/v1/builds/${UUID.randomUUID()}").then().statusCode(404)
        request().body("""{"budget":500}""").patch("/api/v1/builds/not-a-uuid").then().statusCode(400)
        assertEquals(0, 100.toBigDecimal().compareTo(budget()))
    }

    @Test
    fun `profile PATCH rejects a token whose account has been deleted`() {
        val token = tokens.issueFor(other)
        users.deleteById(other.id!!)
        given().baseUri("http://127.0.0.1").port(port).contentType(ContentType.JSON)
            .header("Authorization", "Bearer $token").body("""{"displayName":"New"}""")
            .patch("/api/v1/me").then().statusCode(401)
    }
}
