package com.example.demo

import io.restassured.RestAssured.given
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.context.annotation.Import
import org.springframework.test.annotation.DirtiesContext
import org.springframework.test.context.ActiveProfiles
import org.testcontainers.postgresql.PostgreSQLContainer
import java.sql.DriverManager
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Rehearses actual database connection loss and recovery on a disposable database only. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = [
    "spring.datasource.hikari.maximum-pool-size=1",
    "spring.datasource.hikari.connection-timeout=1000",
])
@ActiveProfiles("test")
@Import(PostgresTestConfiguration::class)
@DirtiesContext
class DatabaseOutageHttpTests {
    @LocalServerPort private var port = 0
    @Autowired private lateinit var postgres: PostgreSQLContainer

    private fun request() = given().baseUri("http://127.0.0.1").port(port)

    @Test
    fun `database loss returns a user-safe error and unhealthy status then recovers`() {
        request().get("/api/v1/parts?size=1").then().statusCode(200)
        DriverManager.getConnection(postgres.jdbcUrl, postgres.username, postgres.password).use { operator ->
            assertEquals("buildapc", postgres.username)
            try {
                operator.createStatement().use { sql ->
                    sql.execute("ALTER ROLE buildapc NOLOGIN")
                    sql.execute("SELECT pg_terminate_backend(pid) FROM pg_stat_activity WHERE datname=current_database() AND usename=current_user AND pid<>pg_backend_pid()")
                }
                request().get("/api/v1/parts?size=1").then().statusCode(500)
                    .contentType("application/problem+json")
                    .body("detail", org.hamcrest.Matchers.equalTo("An unexpected error occurred."))
                request().get("/actuator/health").then().statusCode(503)
                    .body("status", org.hamcrest.Matchers.equalTo("DOWN"))
            } finally {
                operator.createStatement().use { it.execute("ALTER ROLE buildapc LOGIN") }
            }
        }
        val deadline = System.nanoTime() + 30_000_000_000L
        var healthy = false
        while (System.nanoTime() < deadline && !healthy) {
            healthy = request().get("/actuator/health").statusCode == 200
            if (!healthy) Thread.sleep(100)
        }
        assertTrue(healthy, "Database health must recover after restoring the API login.")
        request().get("/api/v1/parts?size=1").then().statusCode(200)
    }
}
