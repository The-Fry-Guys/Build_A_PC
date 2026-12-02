package com.example.demo
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.springframework.http.HttpStatus
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.web.server.ResponseStatusException
import java.time.Instant
import java.util.UUID

class BuildReviewControllerTests {
    private val buildReviewService = mock(BuildReviewService::class.java)
    private val controller = BuildReviewController(buildReviewService)

    /** Verifies that submitting a valid review returns 201 Created with the created review payload. */
    @Test
    fun `createReview returns 201 Created with created review body`() {
        val buildId = UUID.randomUUID()
        val userId = UUID.randomUUID()
        val reviewId = UUID.randomUUID()
        val request = CreateBuildReviewRequest(rating = 8, comment = "Clean cable management")

        val jwt = mock(Jwt::class.java)
        `when`(jwt.subject).thenReturn(userId.toString())

        val expected = BuildReviewResponse(
            id = reviewId,
            buildId = buildId,
            userId = userId,
            authorDisplayName = "Alex",
            rating = 8,
            comment = "Clean cable management",
            createdAt = Instant.now(),
        )
        `when`(buildReviewService.createReview(buildId, userId, request)).thenReturn(expected)

        val response = controller.createReview(buildId, jwt, request)

        assertEquals(HttpStatus.CREATED, response.statusCode)
        assertEquals(expected, response.body)
        verify(buildReviewService).createReview(buildId, userId, request)
    }

    /** Verifies that a malformed (non-UUID) JWT subject is rejected with 401 Unauthorized. */
    @Test
    fun `createReview throws 401 Unauthorized when jwt subject is invalid`() {
        val jwt = mock(Jwt::class.java)
        `when`(jwt.subject).thenReturn("not-a-uuid")

        val ex = assertThrows(ResponseStatusException::class.java) {
            controller.createReview(
                id = UUID.randomUUID(),
                jwt = jwt,
                request = CreateBuildReviewRequest(rating = 5, comment = "Average"),
            )
        }

        assertEquals(HttpStatus.UNAUTHORIZED, ex.statusCode)
    }

    /** Verifies that deleting a review delegates to the service and returns 204 No Content. */
    @Test
    fun `deleteReview returns 204 No Content and delegates to service`() {
        val buildId = UUID.randomUUID()
        val reviewId = UUID.randomUUID()
        val userId = UUID.randomUUID()

        val jwt = mock(Jwt::class.java)
        `when`(jwt.subject).thenReturn(userId.toString())

        val response = controller.deleteReview(buildId, reviewId, jwt)

        assertEquals(HttpStatus.NO_CONTENT, response.statusCode)
        verify(buildReviewService).deleteReview(buildId, reviewId, userId)
    }
}