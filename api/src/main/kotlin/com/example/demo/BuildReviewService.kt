package com.example.demo
import org.springframework.data.domain.PageRequest
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException
import java.math.BigDecimal
import java.util.UUID

/** Business logic for listing community builds and creating, viewing, and deleting build reviews. */
@Service
class BuildReviewService(
    private val buildReviewRepository: BuildReviewRepository,
    private val pcBuildRepository: PCBuildRepository,
    private val userRepository: UserRepository,
) {
    /** Returns a paginated list of reviews for an existing PC build. */
    @Transactional(readOnly = true)
    fun listReviews(buildId: UUID, page: Int, size: Int): BuildReviewPageResponse {
        validatePagination(page, size)

        if (!pcBuildRepository.existsById(buildId)) {
            throw ResponseStatusException(HttpStatus.NOT_FOUND, "PC build not found.")
        }

        val result = buildReviewRepository.findAllByBuildIdOrderByCreatedAtDesc(
            buildId,
            PageRequest.of(page, size),
        )
        return BuildReviewPageResponse.from(result)
    }

    /** Validates rating and comment constraints, then persists a new review for the given build. */
    @Transactional
    fun createReview(
        buildId: UUID,
        userId: UUID,
        request: CreateBuildReviewRequest,
    ): BuildReviewResponse {
        if (request.rating !in MIN_RATING..MAX_RATING) {
            throw ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Rating must be between $MIN_RATING and $MAX_RATING.",
            )
        }

        val trimmedComment = request.comment.trim()
        if (trimmedComment.isEmpty() || trimmedComment.length > MAX_COMMENT_LENGTH) {
            throw ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Comment must be nonblank and at most $MAX_COMMENT_LENGTH characters.",
            )
        }

        val user = userRepository.findById(userId).orElseThrow {
            ResponseStatusException(
                HttpStatus.UNAUTHORIZED,
                "The signed-in account is unavailable. Sign in again.",
            )
        }

        val build = pcBuildRepository.findById(buildId).orElseThrow {
            ResponseStatusException(HttpStatus.NOT_FOUND, "PC build not found.")
        }

        val saved = buildReviewRepository.save(
            BuildReview(
                build = build,
                user = user,
                rating = request.rating,
                comment = trimmedComment,
            ),
        )

        return BuildReviewResponse.from(saved)
    }

    /** Deletes a review after verifying it belongs to the specified build and the caller is authorized. */
    @Transactional
    fun deleteReview(buildId: UUID, reviewId: UUID, userId: UUID) {
        val caller = userRepository.findById(userId).orElseThrow {
            ResponseStatusException(
                HttpStatus.UNAUTHORIZED,
                "The signed-in account is unavailable. Sign in again.",
            )
        }

        val review = buildReviewRepository.findById(reviewId).orElseThrow {
            ResponseStatusException(HttpStatus.NOT_FOUND, "Review not found.")
        }

        if (review.build.id != buildId) {
            throw ResponseStatusException(HttpStatus.NOT_FOUND, "Review not found for this build.")
        }

        val isOwner = review.user.id == userId
        val isAdmin = caller.role == UserRole.ADMIN
        if (!isOwner && !isAdmin) {
            throw ResponseStatusException(
                HttpStatus.FORBIDDEN,
                "You do not have permission to delete this review.",
            )
        }

        buildReviewRepository.delete(review)
    }

    /** Lists community builds matching an optional search query, enriched with author names, total prices, and ratings. */
    @Transactional(readOnly = true)
    fun listCommunityBuilds(
        q: String?,
        page: Int,
        size: Int,
    ): CommunityBuildPageResponse {
        validatePagination(page, size)

        val query = q?.trim().orEmpty()
        val result = pcBuildRepository.findCommunityBuilds(query, PageRequest.of(page, size))

        val authorIds = result.content.map { it.userId }.distinct()
        val authorsById = userRepository.findAllById(authorIds).associateBy { it.id }

        val items = result.content.map { build ->
            val totalPrice = build.parts.fold(BigDecimal.ZERO) { acc, part ->
                val unitPrice = part.catalogPart.price ?: BigDecimal.ZERO
                acc.add(unitPrice.multiply(BigDecimal.valueOf(part.quantity.toLong())))
            }.toDouble()

            CommunityBuildResponse(
                buildId = build.id,
                userId = build.userId,
                authorDisplayName = authorsById[build.userId]?.displayName,
                name = build.name,
                budget = build.budget?.toDouble(),
                totalPrice = totalPrice,
                averageRating = buildReviewRepository.findAverageRatingByBuildId(build.id),
                reviewCount = buildReviewRepository.countByBuildId(build.id).toInt(),
                createdAt = build.createdAt,
            )
        }

        return CommunityBuildPageResponse(
            content = items,
            page = result.number,
            size = result.size,
            totalElements = result.totalElements,
            totalPages = result.totalPages,
        )
    }

    /** Ensures page index is non-negative and page size stays within allowed bounds. */
    private fun validatePagination(page: Int, size: Int) {
        if (page < 0 || size !in 1..MAX_PAGE_SIZE) {
            throw ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Page must be >= 0 and size must be between 1 and $MAX_PAGE_SIZE.",
            )
        }
    }

    companion object {
        private const val MIN_RATING = 1
        private const val MAX_RATING = 10
        private const val MAX_COMMENT_LENGTH = 1000
        private const val MAX_PAGE_SIZE = 100
    }
}