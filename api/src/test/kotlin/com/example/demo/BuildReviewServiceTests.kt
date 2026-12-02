package com.example.demo
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.springframework.http.HttpStatus
import org.springframework.web.server.ResponseStatusException
import java.util.Optional
import java.util.UUID

class BuildReviewServiceTests {
    private val buildReviewRepository = mock(BuildReviewRepository::class.java)
    private val pcBuildRepository = mock(PCBuildRepository::class.java)
    private val userRepository = mock(UserRepository::class.java)

    private val service = BuildReviewService(
        buildReviewRepository = buildReviewRepository,
        pcBuildRepository = pcBuildRepository,
        userRepository = userRepository,
    )

    /** Verifies that valid review comments are trimmed before saving and mapped to the response DTO. */
    @Test
    fun `createReview trims comment and saves valid review`() {
        val buildId = UUID.randomUUID()
        val userId = UUID.randomUUID()
        val reviewId = UUID.randomUUID()

        val user = mock(User::class.java)
        `when`(user.id).thenReturn(userId)
        `when`(user.displayName).thenReturn("Alex")

        val build = mock(PCBuild::class.java)
        `when`(build.id).thenReturn(buildId)

        `when`(userRepository.findById(userId)).thenReturn(Optional.of(user))
        `when`(pcBuildRepository.findById(buildId)).thenReturn(Optional.of(build))
        `when`(buildReviewRepository.save(any(BuildReview::class.java))).thenAnswer { invocation ->
            val saved = invocation.getArgument<BuildReview>(0)
            saved.id = reviewId
            saved
        }

        val result = service.createReview(
            buildId = buildId,
            userId = userId,
            request = CreateBuildReviewRequest(rating = 9, comment = "  Great airflow!  "),
        )

        assertEquals(reviewId, result.id)
        assertEquals(buildId, result.buildId)
        assertEquals(userId, result.userId)
        assertEquals("Alex", result.authorDisplayName)
        assertEquals(9, result.rating)
        assertEquals("Great airflow!", result.comment)
    }

    /** Verifies that ratings outside the 1–10 range fail with 400 Bad Request without touching the repository. */
    @Test
    fun `createReview rejects rating outside 1 to 10`() {
        val ex = assertThrows(ResponseStatusException::class.java) {
            service.createReview(
                buildId = UUID.randomUUID(),
                userId = UUID.randomUUID(),
                request = CreateBuildReviewRequest(rating = 11, comment = "Too high"),
            )
        }

        assertEquals(HttpStatus.BAD_REQUEST, ex.statusCode)
        verify(buildReviewRepository, never()).save(any(BuildReview::class.java))
    }

    /** Verifies that a non-admin user cannot delete another user's review and receives 403 Forbidden. */
    @Test
    fun `deleteReview throws 403 when non-admin user tries to delete another users review`() {
        val buildId = UUID.randomUUID()
        val reviewId = UUID.randomUUID()
        val ownerId = UUID.randomUUID()
        val callerId = UUID.randomUUID()

        val caller = mock(User::class.java)
        `when`(caller.id).thenReturn(callerId)
        `when`(caller.role).thenReturn(UserRole.USER)

        val owner = mock(User::class.java)
        `when`(owner.id).thenReturn(ownerId)

        val build = mock(PCBuild::class.java)
        `when`(build.id).thenReturn(buildId)

        val review = BuildReview(
            build = build,
            user = owner,
            rating = 7,
            comment = "Solid budget rig",
            id = reviewId,
        )

        `when`(userRepository.findById(callerId)).thenReturn(Optional.of(caller))
        `when`(buildReviewRepository.findById(reviewId)).thenReturn(Optional.of(review))

        val ex = assertThrows(ResponseStatusException::class.java) {
            service.deleteReview(buildId, reviewId, callerId)
        }

        assertEquals(HttpStatus.FORBIDDEN, ex.statusCode)
        verify(buildReviewRepository, never()).delete(any(BuildReview::class.java))
    }
}