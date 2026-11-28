package com.example.demo
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException
import java.util.UUID

/** REST endpoints for browsing community builds and managing build reviews. */
@RestController
@SecurityRequirement(name = "bearerAuth")
@RequestMapping(
    "/api/v1/builds",
    produces = [MediaType.APPLICATION_JSON_VALUE],
)
class BuildReviewController(private val buildReviewService: BuildReviewService,) {
    /** Returns a paginated list of reviews for a specific PC build. */
    @GetMapping("/{id}/reviews")
    fun listReviews(
        @PathVariable id: UUID,
        @RequestParam(defaultValue = "0") page: Int,
        @RequestParam(defaultValue = "10") size: Int,
    ): ResponseEntity<BuildReviewPageResponse> {
        val result = buildReviewService.listReviews(id, page, size)
        return ResponseEntity.ok(result)
    }

    /** Returns a paginated list of community builds, optionally filtered by name or author. */
    @GetMapping("/community")
    fun listCommunityBuilds(
        @RequestParam(required = false) q: String?,
        @RequestParam(defaultValue = "0") page: Int,
        @RequestParam(defaultValue = "10") size: Int,
    ): ResponseEntity<CommunityBuildPageResponse> {
        val result = buildReviewService.listCommunityBuilds(q, page, size)
        return ResponseEntity.ok(result)
    }

    /** Creates a new review and rating for the specified PC build as the signed-in user. */
    @PostMapping("/{id}/reviews", consumes = [MediaType.APPLICATION_JSON_VALUE])
    fun createReview(
        @PathVariable id: UUID,
        @Parameter(hidden = true)
        @AuthenticationPrincipal jwt: Jwt,
        @RequestBody request: CreateBuildReviewRequest,
    ): ResponseEntity<BuildReviewResponse> {
        val userId = authenticatedUserId(jwt)
        val created = buildReviewService.createReview(id, userId, request)
        return ResponseEntity.status(HttpStatus.CREATED).body(created)
    }

    /** Deletes a review if the caller is the review's author or an admin. */
    @DeleteMapping("/{id}/reviews/{reviewId}")
    fun deleteReview(
        @PathVariable id: UUID,
        @PathVariable reviewId: UUID,
        @Parameter(hidden = true)
        @AuthenticationPrincipal jwt: Jwt,
    ): ResponseEntity<Void> {
        val userId = authenticatedUserId(jwt)
        buildReviewService.deleteReview(id, reviewId, userId)
        return ResponseEntity.noContent().build()
    }

    /** Extracts and parses the authenticated user's UUID from the JWT subject claim. */
    private fun authenticatedUserId(jwt: Jwt): UUID {
        val subject = jwt.subject ?: throw unavailableAccount()
        return try {
            UUID.fromString(subject)
        } catch (_: IllegalArgumentException) {
            throw unavailableAccount()
        }
    }

    /** Builds a consistent 401 error when the JWT does not map to a valid account ID. */
    private fun unavailableAccount() = ResponseStatusException(
        HttpStatus.UNAUTHORIZED,
        "The signed-in account is unavailable. Sign in again.",
    )
}