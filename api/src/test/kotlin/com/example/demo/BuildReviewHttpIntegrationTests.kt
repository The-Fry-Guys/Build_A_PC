package com.example.demo

import io.restassured.RestAssured.given
import io.restassured.http.ContentType
import io.restassured.specification.RequestSpecification
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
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
import kotlin.test.assertTrue

/** Exercises social routes over real HTTP with signed JWTs and disposable PostgreSQL. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import(PostgresTestConfiguration::class)
class BuildReviewHttpIntegrationTests {
    @LocalServerPort
    private var port = 0

    @Autowired private lateinit var users: UserRepository
    @Autowired private lateinit var builds: PCBuildRepository
    @Autowired private lateinit var tokens: AppTokenService
    @Autowired private lateinit var jdbc: JdbcTemplate
    @Autowired private lateinit var json: ObjectMapper

    private val fixtureIds = mutableListOf<UUID>()
    private val runId = UUID.randomUUID().toString()
    private lateinit var owner: User
    private lateinit var reviewer: User
    private lateinit var other: User
    private lateinit var admin: User
    private lateinit var build: PCBuild
    private lateinit var otherBuild: PCBuild

    @BeforeEach
    fun seedAccountsAndBuilds() {
        fun account(label: String, role: UserRole = UserRole.USER): User =
            users.saveAndFlush(User(email = "$label-$runId@example.test", displayName = "$label-$runId", role = role))
                .also { fixtureIds.add(requireNotNull(it.id)) }
        owner = account("owner")
        reviewer = account("reviewer")
        other = account("other")
        admin = account("admin", UserRole.ADMIN)
        build = builds.saveAndFlush(PCBuild(userId = requireNotNull(owner.id), name = "Primary-$runId"))
        otherBuild = builds.saveAndFlush(PCBuild(userId = requireNotNull(owner.id), name = "Secondary-$runId"))
    }

    // HTTP handlers commit on server threads; remove only this test's rows via FK cascades.
    @AfterEach
    fun removeFixtures() {
        fixtureIds.forEach { jdbc.update("DELETE FROM public.users WHERE id = ?", it) }
    }

    private fun request(user: User? = null): RequestSpecification {
        val request = given().baseUri("http://127.0.0.1").port(port).accept(ContentType.JSON)
        if (user != null) request.header("Authorization", "Bearer ${tokens.issueFor(user)}")
        return request
    }

    private fun reviewsPath(id: UUID = build.id) = "/api/v1/builds/$id/reviews"

    private fun reviewCount(): Long = requireNotNull(jdbc.queryForObject(
        "SELECT count(*) FROM public.build_reviews WHERE build_id IN (?, ?)",
        Long::class.java, build.id, otherBuild.id,
    ))

    private fun postReview(user: User = reviewer, rating: Int = 8, comment: String = "Great build"): JsonNode {
        val body = request(user).contentType(ContentType.JSON)
            .body(json.writeValueAsString(mapOf("rating" to rating, "comment" to comment)))
            .post(reviewsPath()).then().statusCode(201).extract().asString()
        return json.readTree(body)
    }

    private fun assertProblem(status: Int, method: String, path: String, user: User? = null, body: String? = null) {
        val spec = request(user)
        if (body != null) spec.contentType(ContentType.JSON).body(body)
        val response = spec.request(method, path).then().statusCode(status)
            .contentType("application/problem+json").extract().asString()
        val problem = json.readTree(response)
        assertEquals(status, problem.path("status").intValue())
        assertTrue(problem.path("title").stringValue().isNotBlank())
    }

    @Test
    fun `all social routes reject anonymous requests without changing reviews`() {
        assertProblem(401, "GET", "/api/v1/builds/community")
        assertProblem(401, "GET", reviewsPath())
        assertProblem(401, "POST", reviewsPath(), body = """{"rating":8,"comment":"Nice"}""")
        assertProblem(401, "DELETE", "${reviewsPath()}/${UUID.randomUUID()}")
        assertEquals(0L, reviewCount())
    }

    @Test
    fun `posting persists trimmed text under the authenticated author and lists it`() {
        val created = postReview(comment = "  Great build  ")
        val id = UUID.fromString(created.path("id").stringValue())
        assertEquals(build.id.toString(), created.path("build_id").stringValue())
        assertEquals(reviewer.id.toString(), created.path("user_id").stringValue())
        assertEquals("Great build", jdbc.queryForObject("SELECT comment FROM public.build_reviews WHERE id = ?", String::class.java, id))
        assertEquals(reviewer.id, jdbc.queryForObject("SELECT user_id FROM public.build_reviews WHERE id = ?", UUID::class.java, id))
        val page = json.readTree(request(other).get(reviewsPath()).then().statusCode(200).extract().asString())
        assertEquals(id.toString(), page.path("content").get(0).path("id").stringValue())
        assertEquals(1, page.path("totalElements").intValue())
    }

    @ParameterizedTest
    @ValueSource(ints = [0, 11])
    fun `invalid ratings return 400 and do not persist`(rating: Int) {
        assertProblem(400, "POST", reviewsPath(), reviewer, """{"rating":$rating,"comment":"Nice"}""")
        assertEquals(0L, reviewCount())
    }

    @Test
    fun `blank and oversized comments return 400 without persistence`() {
        listOf("", "   ", "x".repeat(1001)).forEach { comment ->
            assertProblem(400, "POST", reviewsPath(), reviewer,
                json.writeValueAsString(mapOf("rating" to 8, "comment" to comment)))
        }
        assertEquals(0L, reviewCount())
    }

    @ParameterizedTest
    @ValueSource(strings = ["{", "{}", "{\"rating\":\"invalid\",\"comment\":\"Nice\"}"])
    fun `malformed request payloads return Problem Details`(body: String) {
        assertProblem(400, "POST", reviewsPath(), reviewer, body)
        assertEquals(0L, reviewCount())
    }

    @ParameterizedTest
    @ValueSource(strings = ["page=-1", "size=0", "size=101", "page=invalid"])
    fun `invalid pagination is rejected on both listing routes`(query: String) {
        assertProblem(400, "GET", "${reviewsPath()}?$query", reviewer)
        assertProblem(400, "GET", "/api/v1/builds/community?$query", reviewer)
    }

    @Test
    fun `missing builds and reviews return 404`() {
        val missing = reviewsPath(UUID.randomUUID())
        assertProblem(404, "GET", missing, reviewer)
        assertProblem(404, "POST", missing, reviewer, """{"rating":8,"comment":"Nice"}""")
        assertProblem(404, "DELETE", "${reviewsPath()}/${UUID.randomUUID()}", reviewer)
        assertEquals(0L, reviewCount())
    }

    @Test
    fun `another user and the build owner cannot delete someone elses review`() {
        val reviewId = postReview().path("id").stringValue()
        listOf(other, owner).forEach { caller ->
            assertProblem(403, "DELETE", "${reviewsPath()}/$reviewId", caller)
            assertEquals(1L, reviewCount())
        }
    }

    @Test
    fun `review author can delete their own review`() {
        val reviewId = postReview().path("id").stringValue()
        request(reviewer).delete("${reviewsPath()}/$reviewId").then().statusCode(204)
        assertEquals(0L, reviewCount())
    }

    @Test
    fun `database administrator can delete another users review`() {
        val reviewId = postReview().path("id").stringValue()
        request(admin).delete("${reviewsPath()}/$reviewId").then().statusCode(204)
        assertEquals(0L, reviewCount())
    }

    @Test
    fun `revoked admin role cannot delete with an old administrator JWT`() {
        val reviewId = postReview().path("id").stringValue()
        val oldToken = tokens.issueFor(admin)
        jdbc.update("UPDATE public.users SET role = 'USER' WHERE id = ?", admin.id)
        request().header("Authorization", "Bearer $oldToken").delete("${reviewsPath()}/$reviewId")
            .then().statusCode(403).contentType("application/problem+json")
        assertEquals(1L, reviewCount())
    }

    @Test
    fun `review cannot be deleted under a different build id`() {
        val reviewId = postReview().path("id").stringValue()
        assertProblem(404, "DELETE", "${reviewsPath(otherBuild.id)}/$reviewId", reviewer)
        assertEquals(1L, reviewCount())
    }

    @Test
    fun `review pages are scoped to the build and newest first`() {
        val olderId = UUID.fromString(postReview(comment = "Older review").path("id").stringValue())
        jdbc.update("UPDATE public.build_reviews SET created_at = '2020-01-01T00:00:00Z' WHERE id = ?", olderId)
        postReview(user = other, comment = "Newer review")
        val page = json.readTree(request(owner).get("${reviewsPath()}?page=1&size=1")
            .then().statusCode(200).extract().asString())
        assertEquals(2, page.path("totalElements").intValue())
        assertEquals(2, page.path("totalPages").intValue())
        assertEquals(olderId.toString(), page.path("content").get(0).path("id").stringValue())
        val empty = json.readTree(request(owner).get(reviewsPath(otherBuild.id))
            .then().statusCode(200).extract().asString())
        assertEquals(0, empty.path("totalElements").intValue())
    }

    @Test
    fun `community search returns persisted builds with ratings and pagination`() {
        postReview(rating = 8)
        postReview(user = other, rating = 6)
        val page = json.readTree(request(reviewer).queryParam("q", build.name.uppercase())
            .get("/api/v1/builds/community").then().statusCode(200).extract().asString())
        assertEquals(1, page.path("totalElements").intValue())
        val summary = page.path("content").get(0)
        assertEquals(build.id.toString(), summary.path("build_id").stringValue())
        assertEquals(2, summary.path("review_count").intValue())
        assertEquals(7.0, summary.path("average_rating").doubleValue())
        val byAuthor = json.readTree(request(reviewer).queryParam("q", owner.displayName).queryParam("size", 1)
            .get("/api/v1/builds/community").then().statusCode(200).extract().asString())
        assertEquals(2, byAuthor.path("totalElements").intValue())
        assertEquals(2, byAuthor.path("totalPages").intValue())
    }

    @Test
    fun `deleting reviewer account removes their reviews but preserves someone elses build`() {
        postReview()
        request(reviewer).delete("/api/v1/me").then().statusCode(204)
        assertEquals(0L, reviewCount())
        assertTrue(builds.existsById(build.id))
    }
}
